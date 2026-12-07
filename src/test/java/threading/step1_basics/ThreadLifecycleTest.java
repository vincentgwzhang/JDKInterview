package threading.step1_basics;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ThreadLifecycleTest {

    /**
     * 学习点：Thread.start() 会创建新线程执行任务，线程状态会从 NEW 走到 TERMINATED。
     */
    @Test
    void startCreatesNewThread() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        Thread t = new Thread(() -> started.countDown());
        assertEquals(Thread.State.NEW, t.getState());
        t.start();
        assertTrue(started.await(2, TimeUnit.SECONDS));
        t.join(2000);
        assertFalse(t.isAlive());
        assertEquals(Thread.State.TERMINATED, t.getState());
    }

    /**
     * 学习点：interrupt() 可以打断 sleep/join/wait 等阻塞方法，并通过 InterruptedException 传递中断信号。
     */
    @Test
    void interruptStopsBlockingSleep() throws Exception {
        AtomicBoolean interrupted = new AtomicBoolean();
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(60_000);
            } catch (InterruptedException e) {
                interrupted.set(true);
                Thread.currentThread().interrupt();
            }
        });
        t.start();
        Thread.sleep(50);
        t.interrupt();
        t.join(2000);
        assertTrue(interrupted.get());
        assertTrue(t.isInterrupted());
    }

    /**
     * 学习点：FutureTask 可以把 Callable 包装成 Runnable，让 Thread 执行并通过 get() 取得返回值。
     */
    @Test
    void callableViaFutureTask() throws Exception {
        var task = new java.util.concurrent.FutureTask<>(() -> 42);
        Thread t = new Thread(task);
        t.start();
        assertEquals(42, task.get(2, TimeUnit.SECONDS));
    }
}
