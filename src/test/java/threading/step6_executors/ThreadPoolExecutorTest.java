package threading.step6_executors;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ThreadPoolExecutorTest {

    /**
     * 学习点：ThreadPoolExecutor 通过核心线程、工作队列和拒绝策略管理任务执行。
     */
    @Test
    void threadPoolExecutorRunsTasks() throws Exception {
        AtomicInteger counter = new AtomicInteger();
        try (ThreadPoolExecutor pool = new ThreadPoolExecutor(
                2, 2,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(10),
                new ThreadPoolExecutor.CallerRunsPolicy())) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                futures.add(pool.submit(counter::incrementAndGet));
            }
            for (Future<?> f : futures) {
                f.get(2, TimeUnit.SECONDS);
            }
            assertEquals(5, counter.get());
        }
    }

    /**
     * 学习点：当线程池和队列都无法接收新任务时，会触发 RejectedExecutionHandler。
     */
    @Test
    void rejectedExecutionWhenQueueFull() throws Exception {
        CountDownLatch workerStarted = new CountDownLatch(1);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        try (ThreadPoolExecutor pool = new ThreadPoolExecutor(
                1, 1,
                0L, TimeUnit.MILLISECONDS,
                new SynchronousQueue<>())) {
            try {
                pool.execute(() -> {
                    workerStarted.countDown();
                    awaitQuietly(releaseWorker);
                });
                assertTrue(workerStarted.await(2, TimeUnit.SECONDS));
                assertThrows(RejectedExecutionException.class,
                        () -> pool.execute(() -> {
                        }));
            } finally {
                // AutoCloseable.close() 会等待任务结束，所以必须先释放工作线程。
                releaseWorker.countDown();
            }
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
