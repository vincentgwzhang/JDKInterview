package threading.step2_memory;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MemoryVisibilityTest {

    static class Counter {
        private int count;
        private volatile boolean shutdown;

        synchronized void increment() {
            count++;
        }

        int getCount() {
            return count;
        }

        void shutdown() {
            shutdown = true;
        }

        boolean isShutdown() {
            return shutdown;
        }
    }

    /**
     * 学习点：synchronized 同时提供互斥和可见性，能保证复合操作 count++ 的原子性。
     */
    @Test
    void synchronizedMakesIncrementAtomic() throws Exception {
        Counter counter = new Counter();
        int threads = 8;
        int perThread = 1000;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);

        for (int i = 0; i < threads; i++) {
            new Thread(() -> {
                try {
                    start.await();
                    for (int j = 0; j < perThread; j++) {
                        counter.increment();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            }).start();
        }
        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals(threads * perThread, counter.getCount());
    }

    /**
     * 学习点：volatile 保证变量写入对其他线程可见，适合做简单的停止标志。
     */
    @Test
    void volatilePublishesFlag() throws Exception {
        Counter counter = new Counter();
        CountDownLatch seen = new CountDownLatch(1);
        Thread reader = new Thread(() -> {
            while (!counter.isShutdown()) {
                Thread.onSpinWait();
            }
            seen.countDown();
        });
        reader.start();
        Thread.sleep(20);
        counter.shutdown();
        assertTrue(seen.await(2, TimeUnit.SECONDS));
        reader.join(1000);
    }

    /**
     * 学习点：volatile 写之前的普通写，对随后观察到该 volatile 值的线程可见。
     */
    @Test
    void volatilePublishesEarlierWrites() throws Exception {
        class PublishedState {
            int value;
            volatile boolean ready;
        }
        PublishedState state = new PublishedState();
        CountDownLatch observed = new CountDownLatch(1);
        Thread reader = new Thread(() -> {
            while (!state.ready) {
                Thread.onSpinWait();
            }
            assertEquals(42, state.value);
            observed.countDown();
        });

        reader.start();
        state.value = 42;
        state.ready = true;
        assertTrue(observed.await(2, TimeUnit.SECONDS));
        reader.join(1000);
    }
}
