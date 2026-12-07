package threading.step1_basics;

import org.junit.jupiter.api.Test;

import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class VirtualThreadTest {

    /**
     * 学习点：Thread.startVirtualThread() 创建的是虚拟线程，可通过 isVirtual() 识别。
     */
    @Test
    void virtualThreadIsVirtual() {
        Thread t = Thread.startVirtualThread(() -> {});
        assertTrue(t.isVirtual());
    }

    /**
     * 学习点：newVirtualThreadPerTaskExecutor() 为每个任务创建虚拟线程，适合大量阻塞型任务。
     */
    @Test
    void virtualThreadExecutorScalesForManyTasks() throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            AtomicInteger count = new AtomicInteger();
            for (int i = 0; i < 5000; i++) {
                executor.submit(count::incrementAndGet);
            }
            executor.shutdown();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            assertEquals(5000, count.get());
        }
    }
}
