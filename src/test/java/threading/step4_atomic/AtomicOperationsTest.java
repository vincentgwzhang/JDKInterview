package threading.step4_atomic;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicStampedReference;

import static org.junit.jupiter.api.Assertions.*;

class AtomicOperationsTest {

    /**
     * 学习点：AtomicInteger 基于 CAS 实现无锁线程安全递增，适合高并发计数。
     */
    @Test
    void atomicIncrementUnderContention() throws Exception {
        AtomicInteger counter = new AtomicInteger();
        int threads = 10;
        int perThread = 1000;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);

        for (int i = 0; i < threads; i++) {
            new Thread(() -> {
                try {
                    start.await();
                    for (int j = 0; j < perThread; j++) {
                        counter.incrementAndGet();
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
        assertEquals(threads * perThread, counter.get());
    }

    /**
     * 学习点：compareAndSet() 只有在当前值等于期望值时才更新，是 CAS 的核心语义。
     */
    @Test
    void compareAndSet() {
        AtomicInteger ai = new AtomicInteger(10);
        assertTrue(ai.compareAndSet(10, 20));
        assertFalse(ai.compareAndSet(10, 30));
        assertEquals(20, ai.get());
    }

    /**
     * 学习点：AtomicStampedReference 通过版本戳识别值从 A 到 B 再回到 A 的 ABA 问题。
     */
    @Test
    void stampedReferenceDetectsAba() {
        AtomicStampedReference<String> ref = new AtomicStampedReference<>("A", 0);
        int[] stamp = new int[1];
        String val = ref.get(stamp);
        assertEquals("A", val);
        assertTrue(ref.compareAndSet("A", "B", stamp[0], stamp[0] + 1));
        assertFalse(ref.compareAndSet("A", "C", 0, 1));
    }
}
