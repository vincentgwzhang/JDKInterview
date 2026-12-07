package jdk27;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.StructuredTaskScope;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** JEP 533：结构化并发（第七次预览）。 */
class StructuredConcurrencyTest {

    /**
     * 学习目标：用 {@code allSuccessfulOrThrow()} 把多个相关子任务作为一个工作单元处理。
     *
     * <p>两个 fork 可以并发执行，{@code join()} 等待它们全部成功后返回结果列表。结果列表按照
     * fork 的先后顺序排列，而不是按照实际完成顺序排列，所以结果稳定为 [user, orders]。</p>
     *
     * <p>容易误解：结构化并发不保证子任务的执行顺序。它保证任务生命周期受 try-with-resources
     * 作用域约束，并统一处理等待、失败和取消。任一任务失败时，该 Joiner 不返回部分成功结果。</p>
     */
    @Test
    void joinerReturnsResultsInForkOrder() throws Exception {
        var joiner = StructuredTaskScope.Joiner.<String>allSuccessfulOrThrow();

        try (var scope = StructuredTaskScope.open(joiner)) {
            scope.fork(() -> "user");
            scope.fork(() -> "orders");

            List<String> results = scope.join();
            assertEquals(List.of("user", "orders"), results);
        }
    }

    /**
     * 学习目标：用 {@code anySuccessfulOrThrow()} 表达“任意一个任务成功即可”的策略。
     *
     * <p>第一个任务失败不会立即使整个作用域失败，因为第二个任务成功返回了 fallback result。
     * join 返回这个成功结果，并可以取消其他已经不再需要的未完成任务。</p>
     *
     * <p>容易误解：any 指“任意成功结果”，不是“任意完成结果”。失败任务不会成为返回值；
     * 只有所有候选任务都失败时，join 才抛出 ExecutionException。</p>
     */
    @Test
    void anySuccessfulReturnsTheFirstSuccessfulResult() throws Exception {
        var joiner = StructuredTaskScope.Joiner.<String>anySuccessfulOrThrow();

        try (var scope = StructuredTaskScope.open(joiner)) {
            scope.fork(() -> { throw new IllegalStateException("one service failed"); });
            scope.fork(() -> "fallback result");

            assertEquals("fallback result", scope.join());
        }
    }
}
