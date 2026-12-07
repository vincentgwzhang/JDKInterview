package threading.step6_executors;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CompletableFuture 和 Future 的区别：
 * 1. Future 只能表示一个异步计算结果，主要通过 get() 阻塞等待结果；CompletableFuture 支持回调和链式编排。
 * 2. Future 的结果通常由 Executor 执行任务后产生；CompletableFuture 既可以由异步任务完成，也可以手动 complete()。
 * 3. Future 不方便表达多个异步任务之间的依赖关系；CompletableFuture 提供 thenApply、thenCompose、thenCombine、allOf 等组合方法。
 * 4. Future 的异常一般在 get() 时以 ExecutionException 暴露；CompletableFuture 可以用 exceptionally、handle、whenComplete 统一处理。
 * 5. Future 更像“异步结果句柄”；CompletableFuture 同时是 Future、CompletionStage，更适合构建非阻塞异步流程。
 */
class CompletableFutureTest {

    /**
     * 学习点：thenApply() 对上一步结果做同步转换，并把转换结果传给下一个阶段。
     */
    @Test
    void thenApplyChainsResult() throws Exception {
        CompletableFuture<String> future = CompletableFuture
                .supplyAsync(() -> "hello")
                .thenApply(s -> s + " world");
        assertEquals("hello world", future.get(2, TimeUnit.SECONDS));
    }

    /**
     * 学习点：thenCompose() 用于串联返回 CompletableFuture 的异步步骤，避免嵌套 Future。
     */
    @Test
    void thenComposeFlattensNestedFuture() throws Exception {
        CompletableFuture<Integer> future = CompletableFuture
                .supplyAsync(() -> 2)
                .thenCompose(n -> CompletableFuture.supplyAsync(() -> n * n));
        assertEquals(4, future.get(2, TimeUnit.SECONDS));
    }

    /**
     * 学习点：allOf() 等待多个 CompletableFuture 全部完成，但结果需要从原 Future 中分别获取。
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
     * 学习点：exceptionally() 可以为异步阶段的异常提供兜底结果。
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
     * 学习点：supplyAsync() 可以指定自定义 Executor，控制异步任务运行在哪个线程池。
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
