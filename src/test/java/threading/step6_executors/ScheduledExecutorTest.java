package threading.step6_executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class ScheduledExecutorTest {

    /**
     * 单线程 scheduler 中，到期只代表任务具备执行资格；前一个任务未结束时，后一个任务仍需排队。
     */
    @Test
    void level1SchedulesOneTaskAfterDelay() throws Exception {
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondRan = new CountDownLatch(1);
        try {
            scheduler.execute(() -> {
                firstStarted.countDown();
                awaitIgnoringInterrupt(releaseFirst);
            });
            assertTrue(firstStarted.await(1, TimeUnit.SECONDS));
            scheduler.schedule(secondRan::countDown, 10, TimeUnit.MILLISECONDS);
            assertTrue(secondRan.getCount() == 1, "第一项任务占用唯一工作线程");
            releaseFirst.countDown();
            assertTrue(secondRan.await(1, TimeUnit.SECONDS));
        } finally {
            releaseFirst.countDown();
            scheduler.shutdownNow();
        }
    }

    /**
     * Level 2 —— 固定频率调度：理解 scheduleAtFixedRate 按“计划开始时间”计算周期，
     * 适合心跳、采样等希望维持频率的任务；同一个周期任务不会并发执行自身。
     */
    @Test
    void level2RunsPeriodicTaskAtFixedRate() throws Exception {
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        AtomicInteger executions = new AtomicInteger();
        CountDownLatch threeExecutions = new CountDownLatch(3);
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(() -> {
            Integer value = executions.incrementAndGet();
            threeExecutions.countDown();
        }, 0, 20, TimeUnit.MILLISECONDS);

        try {
            assertTrue(threeExecutions.await(1, TimeUnit.SECONDS));
            future.cancel(false);
            assertTrue(executions.get() >= 3);
        } finally {
            future.cancel(false);
            scheduler.shutdownNow();
        }
    }

    /**
     * Level 3 —— 固定延迟调度：理解 scheduleWithFixedDelay 会在“上一次执行完成后”
     * 再等待指定延迟，适合轮询、清理等不希望任务追赶进度的场景。
     */
    @Test
    void level3WaitsAfterCompletionBeforeNextRun() throws Exception {
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        List<Long> startTimes = new CopyOnWriteArrayList<>();
        CountDownLatch threeExecutions = new CountDownLatch(3);
        ScheduledFuture<?> future = scheduler.scheduleWithFixedDelay(() -> {
            startTimes.add(System.nanoTime());
            sleepIgnoringInterrupt(30);
            threeExecutions.countDown();
        }, 0, 30, TimeUnit.MILLISECONDS);

        try {
            assertTrue(threeExecutions.await(2, TimeUnit.SECONDS));
            future.cancel(false);
            long firstGap = TimeUnit.NANOSECONDS.toMillis(startTimes.get(1) - startTimes.get(0));
            long secondGap = TimeUnit.NANOSECONDS.toMillis(startTimes.get(2) - startTimes.get(1));
            assertTrue(firstGap >= 50, "间隔应包含任务耗时和固定延迟");
            assertTrue(secondGap >= 50, "间隔应包含任务耗时和固定延迟");
        } finally {
            future.cancel(true);
            scheduler.shutdownNow();
        }
    }

    /**
     * Level 4 —— 任务控制与生命周期：学会用 ScheduledFuture 取消尚未执行的任务，
     * 理解 cancel(false) 不会中断已经开始的任务，并使用 awaitTermination 完成优雅关闭。
     */
    @Test
    void level4CancelsTaskAndShutsDownGracefully() throws Exception {
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        AtomicInteger executions = new AtomicInteger();
        ScheduledFuture<?> future = scheduler.schedule(
                executions::incrementAndGet, 1, TimeUnit.DAYS);

        assertTrue(future.cancel(false));
        assertTrue(future.isCancelled());
        scheduler.shutdown();
        assertTrue(scheduler.awaitTermination(1, TimeUnit.SECONDS));
        assertTrue(scheduler.isTerminated());
        assertEquals(0, executions.get());
    }

    /**
     * Level 5 —— 异常陷阱：理解周期任务只要有一次抛出未捕获异常，后续执行就会被静默抑制；
     * 应通过日志、监控或任务内部的异常边界保证故障可见，并按业务需要决定是否继续调度。
     */
    @Test
    void level5PeriodicTaskStopsAfterUnhandledException() throws Exception {
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        AtomicInteger attempts = new AtomicInteger();
        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(() -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("simulated failure");
        }, 0, 10, TimeUnit.MILLISECONDS);

        try {
            ExecutionException error = assertThrows(
                    ExecutionException.class, () -> future.get(1, TimeUnit.SECONDS));
            assertTrue(error.getCause() instanceof IllegalStateException);
            Thread.sleep(50);
            assertEquals(1, attempts.get(), "异常之后不应再执行该周期任务");
        } finally {
            scheduler.shutdownNow();
        }
    }

    /**
     * Level 6 —— Senior 级生产设计：调度线程只负责准时触发，把耗时业务提交到独立工作池，
     * 避免慢任务饿死其他定时任务；同时了解 ScheduledThreadPoolExecutor 的取消任务清理策略。
     */
    @Test
    void level6SeparatesSchedulingFromLongRunningWork() throws Exception {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);
        ExecutorService workers = Executors.newFixedThreadPool(1);
        CountDownLatch slowWorkStarted = new CountDownLatch(1);
        CountDownLatch releaseSlowWork = new CountDownLatch(1);
        CountDownLatch nextTriggerRan = new CountDownLatch(1);

        try {
            scheduler.execute(() -> workers.execute(() -> {
                slowWorkStarted.countDown();
                awaitIgnoringInterrupt(releaseSlowWork);
            }));
            assertTrue(slowWorkStarted.await(1, TimeUnit.SECONDS));
            scheduler.execute(nextTriggerRan::countDown);
            assertTrue(nextTriggerRan.await(1, TimeUnit.SECONDS),
                    "业务工作在独立线程池执行时，调度线程仍能继续触发任务");
        } finally {
            scheduler.close();
            releaseSlowWork.countDown();
            scheduler.shutdownNow();
            workers.shutdownNow();
        }
    }

    /**
     * 学习点：cancel() 与 setRemoveOnCancelPolicy 的职责不同。
     *
     * cancel() 会立即将任务标记为已取消，使其不再执行；被取消的长延迟任务
     * 不会阻塞更早到期的新任务。setRemoveOnCancelPolicy(true) 则进一步确保
     * 被取消的任务对象立即从调度队列中移除，避免大量无效任务滞留导致队列
     * 膨胀和额外内存占用。
     *
     * 简单来说：cancel() 解决“是否执行”的正确性问题，
     * removeOnCancelPolicy 解决“是否立即清理”的资源管理问题。
     */
    @Test
    void removeOnCancelPolicyRemovesTaskFromQueue() {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);
        scheduler.setRemoveOnCancelPolicy(true);
        try {
            ScheduledFuture<?> future = scheduler.schedule(() -> {}, 1, TimeUnit.DAYS);
            assertEquals(1, scheduler.getQueue().size());
            assertTrue(future.cancel(false));
            assertEquals(0, scheduler.getQueue().size());
        } finally {
            scheduler.shutdownNow();
        }
    }

    private static void sleepIgnoringInterrupt(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void awaitIgnoringInterrupt(CountDownLatch latch) {
        try {
            latch.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
