package threading.step6_executors;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CompletableFuture 和 Future 的区别：
 * <ol>
 * <li>Future 只能表示一个异步计算结果，主要通过 get() 阻塞等待结果；CompletableFuture 支持回调和链式编排。
 * </li>
 * <li>Future 的结果通常由 Executor 执行任务后产生；CompletableFuture 既可以由异步任务完成，也可以手动
 * complete()。
 * </li>
 * <li>Future 不方便表达多个异步任务之间的依赖关系；CompletableFuture 提供
 * thenApply、thenCompose、thenCombine、allOf 等组合方法。
 * </li>
 * <li>Future 的异常一般在 get() 时以 ExecutionException 暴露；CompletableFuture 可以用
 * exceptionally、handle、whenComplete 统一处理。
 * </li>
 * <li>Future 更像“异步结果句柄”；CompletableFuture 同时是
 * Future、CompletionStage，更适合构建非阻塞异步流程。
 * </li>
 * </ol>
 */
class CompletableFutureTest {

    /**
     * 知识点：链式转换异步计算的结果。
     * <p>supplyAsync() 异步执行 Supplier 并产生初始结果；thenApply() 在上游正常完成后，
     * 把结果交给转换函数，返回保存转换结果的新 CompletableFuture。
     * get(2, TimeUnit.SECONDS) 最多阻塞等待 2 秒，超时会抛出 TimeoutException。
     */
    @Test
    void thenApplyChainsResult() throws Exception {
        CompletableFuture<String> future = CompletableFuture
                .supplyAsync(() -> "hello")
                .thenApply(s -> s + " world");
        assertEquals("hello world", future.get(2, TimeUnit.SECONDS));
    }

    /**
     * 知识点：把依赖上游结果的第二个异步任务接入同一条链。
     * <p>supplyAsync() 启动异步计算；thenCompose() 接收一个返回 CompletionStage 的函数，
     * 将第二阶段的结果展平为 {@code CompletableFuture<Integer>}，避免嵌套两层 Future。
     * <p>get(timeout, unit) 限时等待最终结果。
     */
    @Test
    void thenComposeFlattensNestedFuture() throws Exception {
        CompletableFuture<Integer> future = CompletableFuture
                .supplyAsync(() -> 2)
                .thenCompose(n -> CompletableFuture.supplyAsync(() -> n * n));
        assertEquals(4, future.get(2, TimeUnit.SECONDS));
    }

    /**
     * 知识点：等待多个独立的异步任务全部完成，再读取各自的结果。
     * <p>supplyAsync() 分别提交两个任务；allOf() 返回 {@code CompletableFuture<Void>}，
     * 在所有任务完成后才完成，其中任何一个任务异常都会使组合结果异常完成。
     * 先用限时 get() 等待组合结果，再分别用 get() 读取 A 和 B。
     */
    @Test
    void allOfWaitsForAll() throws Exception {
        CompletableFuture<String> a = CompletableFuture.supplyAsync(() -> "A");
        CompletableFuture<String> b = CompletableFuture.supplyAsync(() -> "B");
        CompletableFuture<Void> all = CompletableFuture.allOf(a, b);
        all.get(2, TimeUnit.SECONDS);
        assertEquals("AB", a.get() + b.get());
    }

    /**
     * 知识点：用兜底值把异步失败恢复成正常结果。
     * <p>supplyAsync() 中抛出的异常会让上游 Future 异常完成；exceptionally() 只在上游
     * 异常完成时调用回调，本例返回 -1 作为下游结果，join() 和 get() 都会得到 -1。
     * <p>如果 Future 异常完成，join() 通常抛出非受检的 CompletionException，
     * get() 抛出受检的 ExecutionException。
     * <p>等待时，get() 响应线程中断并抛出 InterruptedException，join() 会继续等待并保留中断状态。
     * <p>get(timeout, unit) 支持限时等待，超时抛出 TimeoutException；join() 没有超时重载。
     */
    @Test
    void exceptionallyHandlesFailure() {
        CompletableFuture<Integer> future = CompletableFuture
                .<Integer>supplyAsync(() -> {
                    throw new IllegalStateException("boom");
                })
                .exceptionally(ex -> -1);
        assertEquals(-1, future.join());
    }

    /**
     * 知识点：为异步任务显式指定执行器。
     * <p>newFixedThreadPool(1) 创建只有一个工作线程的固定线程池；supplyAsync(supplier, pool)
     * 将任务提交到指定线程池。限时 get() 取得线程名，断言检查默认线程名的 pool 前缀。
     * <p>try-with-resources 在退出代码块时关闭线程池。
     */
    @Test
    void customExecutor() throws Exception {
        try (var pool = Executors.newFixedThreadPool(1)) {
            String name = CompletableFuture
                    .supplyAsync(() -> Thread.currentThread().getName(), pool)
                    .get(2, TimeUnit.SECONDS);
            assertTrue(name.startsWith("pool"));
        }
    }
}
