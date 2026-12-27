package jdk19;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.StructuredTaskScope.Joiner;
import java.util.concurrent.StructuredTaskScope.Subtask;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.concurrent.StructuredTaskScope.Subtask.State.FAILED;
import static java.util.concurrent.StructuredTaskScope.Subtask.State.SUCCESS;
import static org.junit.jupiter.api.Assertions.*;

/**
 * <b>StructuredTaskScope 面试核心</b>
 *
 * <p>
 * 1. JDK19 引入结构化并发的预览/孵化方向；后续 JDK 的 API 多次演进。
 * 这个测试使用的是当前项目 JDK 配置下的 StructuredTaskScope API。
 *
 * <p>
 * 2. 结构化并发解决的问题不是“让计算更快”，而是“管理一组相关子任务”：
 * <br>
 * 子任务属于同一个 scope。
 * <br>
 * 父任务 join 时统一等待。
 * <br>
 * 子任务失败时由 scope 统一感知和传播。
 * <br>
 * 离开 scope 时不留下孤儿任务。
 *
 * <p>
 * 3. 可以把它理解成并发版 try-with-resources：
 * try 代码块定义了子任务的生命周期边界。
 *
 * <p>
 * 4. 当前 API 里的 4 个常见 Joiner 策略：
 *
 * <br>
 * allSuccessfulOrThrow()
 * 所有子任务都成功才算成功；join() 返回 {@code List<T>}。
 * 适合“我要所有成功结果”的场景。
 *
 * <br>
 * anySuccessfulOrThrow()
 * 任意一个子任务成功就算成功；join() 返回一个 T。
 * 适合“多个候选源，谁先成功用谁”的场景。
 *
 * <br>
 * awaitAllSuccessfulOrThrow()
 * 所有子任务都成功才算成功；join() 返回 null。
 * 结果必须靠你提前保存的 {@code Subtask<T>}，然后调用 subtask.get() 取。
 * 适合“我要按 user/order/coupon 这种业务字段分别取结果”的场景。
 *
 * <br>
 * allUntil(predicate)
 * 每个子任务完成时都交给 predicate 判断，满足条件就停止等待；join() 返回 {@code List<Subtask<T>>}。
 * 因为它可能在部分成功、部分失败、部分未完成时停止，所以返回的是 Subtask 列表，
 * 需要你自己检查 state/get/exception。
 *
 * <p>
 * 5. 返回值记忆：
 *
 * <br>
 * join() 返回 {@code List<T>}：allSuccessfulOrThrow()
 * <br>
 * join() 返回 T：anySuccessfulOrThrow()
 * <br>
 * join() 返回 null，靠保存的 Subtask 取值：awaitAllSuccessfulOrThrow()
 * <br>
 * join() 返回 {@code List<Subtask<T>>}：allUntil(predicate)
 */
class StructuredTaskScopeConceptTest {

    /**
     * Joiner.allSuccessfulOrThrow() 知识点：
     * <ol>
     * <li>适合“多个子任务都必须成功，并且我想直接拿到所有结果”的场景。
     * </li>
     * <li>所有子任务都成功：scope.join() 返回 {@code List<T>}。
     * </li>
     * <li>任一子任务失败：scope.join() 抛 ExecutionException。
     * </li>
     * <li>返回的 List 表示所有成功结果，但面试时不要依赖它表达业务字段含义；
     * 如果要区分 user/order/coupon，更清楚的方式是保存各自的 Subtask 引用。
     * </li>
     * </ol>
     */
    @Test
    void allSuccessfulJoinerReturnsAllResults() throws Exception {
        try (StructuredTaskScope<String, List<String>, ExecutionException> scope = StructuredTaskScope
                .open(Joiner.<String>allSuccessfulOrThrow())) {
            Subtask<String> t1 = scope.fork(() -> loadUser());
            Subtask<String> t2 = scope.fork(() -> loadOrder());
            Subtask<String> t3 = scope.fork(() -> loadCoupon());

            List<String> results = scope.join();

            assertEquals(3, results.size());
            assertEquals(Set.of("user", "order", "coupon"), Set.copyOf(results));
        }
    }

    /**
     * Joiner.anySuccessfulOrThrow() 知识点：
     * <ol>
     * <li>适合“多个候选任务里，任意一个成功就够了”的场景。
     * 例如请求多个镜像服务、多个缓存源、多个副本，谁先成功用谁。
     * </li>
     * <li>至少一个子任务成功：scope.join() 返回某一个成功结果。
     * </li>
     * <li>所有子任务都失败：scope.join() 才抛 ExecutionException。
     * </li>
     * <li>这个策略表达的是“竞速成功”，不是“收集所有成功结果”。
     * </li>
     * </ol>
     */
    @Test
    void anySuccessfulJoinerReturnsOneSuccessfulResult() throws Exception {
        try (var scope = StructuredTaskScope.open(Joiner.<String>anySuccessfulOrThrow())) {
            scope.fork(() -> loadOrderWithFailure());
            scope.fork(() -> loadUser());

            String result = scope.join();

            assertEquals("user", result);
        }
    }

    /**
     * Joiner.awaitAllSuccessfulOrThrow() 知识点：
     * <ol>
     * <li>适合“所有子任务都必须成功，但结果我要自己按业务字段取”的场景。
     * </li>
     * <li>和 allSuccessfulOrThrow() 的区别：
     * <ul>
     * <li>allSuccessfulOrThrow()：join() 返回 {@code List<T>}。
     * </li>
     * <li>awaitAllSuccessfulOrThrow()：join() 返回 null，结果从 Subtask.get() 取。
     * </li>
     * </ul>
     * </li>
     * <li>任一子任务失败时，join() 抛 ExecutionException。
     * </li>
     * </ol>
     */
    @Test
    void awaitAllSuccessfulJoinerWaitsAndResultsComeFromSubtasks() throws Exception {
        try (var scope = StructuredTaskScope.open(Joiner.<String>awaitAllSuccessfulOrThrow())) {
            Subtask<String> user = scope.fork(() -> loadUser());
            Subtask<String> order = scope.fork(() -> loadOrder());
            Subtask<String> coupon = scope.fork(() -> loadCoupon());

            // 不直接通过 join() 返回聚合结果
            assertNull(scope.join());

            assertEquals("user-order-coupon", user.get() + "-" + order.get() + "-" + coupon.get());
            IO.println(user.state() + "-" + order.state() + "-" + coupon.state());
        }
    }

    /**
     * 用 Joiner.allUntil(task -> false) 表达“等待全部”：
     * <ol>
     * <li>适合“无论成功失败，我都要等所有已经 fork 的子任务结束，然后自己检查状态”的场景。
     * </li>
     * <li>predicate 永远返回 false，不会提前取消；子任务失败时 join() 也不会自动抛异常。
     * </li>
     * <li>join() 后通过 subtask.state()/get()/exception() 自己判断 SUCCESS 或 FAILED。
     * </li>
     * <li>这适合部分成功、错误汇总、降级返回等场景。
     * </li>
     * </ol>
     */
    @Test
    void awaitAllJoinerLetsCallerInspectSuccessAndFailure() throws Exception {
        var awaitAll = Joiner.<String>allUntil(task -> false);
        try (var scope = StructuredTaskScope.open(awaitAll)) {
            Subtask<String> user = scope.fork(() -> loadUser());
            Subtask<String> order = scope.fork(() -> loadOrderWithFailure());

            List<Subtask<String>> completed = scope.join();

            assertEquals(2, completed.size());
            assertEquals(SUCCESS, user.state());
            assertEquals("user", user.get());
            assertEquals(FAILED, order.state());
            assertInstanceOf(IllegalStateException.class, order.exception());
        }
    }

    /**
     * Joiner.allUntil(predicate) 知识点：
     * <ol>
     * <li>适合自定义“什么时候够了，就停止等待”的规则。
     * </li>
     * <li>每个子任务完成时，Joiner 都会把这个 Subtask 交给 predicate 判断。
     * </li>
     * <li>predicate 返回 true，表示条件达成，可以结束等待，并取消还没完成的兄弟任务。
     * </li>
     * <li>join() 返回 {@code List<Subtask<T>>}，不是 {@code List<T>}，因为这些 subtask
     * 里可能既有成功也有失败。
     * </li>
     * </ol>
     * <p>
     * 下面的例子表达“失败达到 2 个就停”。
     */
    @Test
    void allUntilJoinerStopsWhenCustomPredicateIsSatisfied() throws Exception {
        AtomicInteger failures = new AtomicInteger();
        var stopAfterTwoFailures = Joiner.<String>allUntil(task -> {
            if (task.state() != FAILED) {
                return false;
            }
            return failures.incrementAndGet() >= 2;
        });

        try (var scope = StructuredTaskScope.open(stopAfterTwoFailures)) {
            scope.fork(() -> loadUser());
            scope.fork(() -> loadOrderWithFailure());
            scope.fork(() -> loadCouponWithFailure());

            List<Subtask<String>> completed = scope.join();

            assertTrue(failures.get() >= 2);
            assertTrue(completed.stream().filter(task -> task.state() == FAILED).count() >= 2);
        }
    }

    /**
     * 子任务失败场景：
     * <p>
     * 如果 loadOrder() 抛异常，这个异常不会“悄悄丢在子线程里”。
     * scope.join() 会通过 ExecutionException 把失败统一传播给父任务。
     * <p>
     * 这就是结构化并发比手写 Future 更清晰的地方：
     * 父作用域知道哪一组子任务属于自己，也知道它们是否整体成功。
     */
    @Test
    void failedSubtaskIsReportedByScopeJoin() {
        try (var scope = StructuredTaskScope.open(Joiner.<String>awaitAllSuccessfulOrThrow())) {
            scope.fork(() -> loadUser());
            Subtask<String> order = scope.fork(() -> loadOrderWithFailure());
            scope.fork(() -> loadCoupon());

            ExecutionException failed = assertThrows(ExecutionException.class, scope::join);

            assertEquals(FAILED, order.state());
            assertInstanceOf(IllegalStateException.class, order.exception());
            assertInstanceOf(IllegalStateException.class, failed.getCause());
        }
    }

    /**
     * 两个子任务都可能失败时，{@code awaitAllSuccessfulOrThrow()} 会记录先观察到的失败。
     *
     * <p>
     * {@code join()} 用 {@link ExecutionException} 包装该失败。测试根据异常类型
     * 找到对应的子任务，并验证包装的是同一个异常对象。另一个任务可能已被取消。
     */
    @Test
    void joinReportsOneOfTwoCompetingFailures() {
        try (var scope = StructuredTaskScope.open(Joiner.<String>awaitAllSuccessfulOrThrow())) {
            scope.fork(() -> throwException1Method());
            scope.fork(() -> throwException2Method());

            ExecutionException failed = assertThrows(ExecutionException.class, scope::join);

            Throwable cause = failed.getCause();
            assertTrue(cause instanceof Excetion1 || cause instanceof Excetion2);
        }
    }

    /**
     * 演示调用 {@code scope.join()} 的线程收到中断时，{@code join()} 直接抛出
     * {@link InterruptedException}。
     *
     * <p>
     * 子任务在闩锁上等待，保证作用域中有尚未完成的任务。测试在调用
     * {@code join()} 前设置当前线程的中断标记，稳定触发中断路径。
     */
    @Test
    void throwInterruptedException() {
        CountDownLatch releaseSubtask = new CountDownLatch(1);
        try (var scope = StructuredTaskScope.open(Joiner.<String>awaitAllSuccessfulOrThrow())) {
            scope.fork(() -> {
                releaseSubtask.await();
                return "done";
            });

            Thread.currentThread().interrupt();
            try {
                assertThrowsExactly(InterruptedException.class, scope::join);
            } finally {
                Thread.interrupted();
                releaseSubtask.countDown();
            }
        }
    }

    private static void sleep(long duration) {
        try {
            IO.println(String.format("Thread name = %s begin to sleep", Thread.currentThread().threadId()));
            TimeUnit.MILLISECONDS.sleep(duration);
            IO.println(String.format("Thread name = %s end to sleep", Thread.currentThread().threadId()));
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }

    private static String loadUser() {
        sleep(300);
        IO.println("loadUser function was triggered");
        return "user";
    }

    private static String loadOrder() {
        sleep(450);
        IO.println("loadOrder function was triggered");
        return "order";
    }

    private static String loadCoupon() {
        sleep(250);
        IO.println("loadCoupon function was triggered");
        return "coupon";
    }

    private static String loadOrderWithFailure() {
        IO.println("loadOrderWithFailure function was triggered");
        throw new IllegalStateException("order service down");
    }

    private static String loadCouponWithFailure() {
        IO.println("loadCouponWithFailure function was triggered");
        throw new IllegalStateException("coupon service down");
    }

    private static String throwException1Method() {
        throw new Excetion1();
    }

    private static String throwException2Method() {
        throw new Excetion2();
    }

    static class Excetion1 extends RuntimeException {
    }

    static class Excetion2 extends RuntimeException {
    }
}
