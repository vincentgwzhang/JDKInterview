package jdk27;

import org.junit.jupiter.api.Test;

import java.lang.LazyConstant;
import java.util.NoSuchElementException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** JEP 531：Lazy Constants（第三次预览）。 */
class LazyConstantTest {

    /**
     * 学习目标：区分“调用 get() 的次数”和“执行初始化 Supplier 的次数”。
     *
     * <p>
     * 调用 {@link LazyConstant#of(java.util.function.Supplier)} 时只保存初始化逻辑，
     * 并不执行 Supplier，因此初始计数为 0。第一次 {@code get()} 才执行 Supplier，计数变为 1，
     * 并把返回值固定下来。后续多次 {@code get()} 都直接读取已经初始化的常量，计数仍为 1。
     * </p>
     *
     * <p>
     * 容易误解：LazyConstant 虽然实现了 Supplier，但不同于每次 get 都重新计算的普通 Supplier；
     * 它表达的是“延迟到首次访问时初始化，并且只初始化一次的常量”。
     * </p>
     */
    @Test
    void initializesOnlyOnceDespiteMultipleGetCalls() {
        AtomicInteger initializationCount = new AtomicInteger();
        LazyConstant<String> configuration = LazyConstant.of(() -> {
            IO.println("I begin now");
            sleep(5);
            initializationCount.incrementAndGet();
            IO.println("I finish now");
            return "expensive configuration";
        });

        assertEquals(0, initializationCount.get());

        // get() 会阻塞，直到 Supplier 执行完成。
        assertEquals("expensive configuration", configuration.get());
        assertEquals(1, initializationCount.get());

        // 后续 get() 直接返回缓存结果，不再等待 5 秒。
        assertEquals("expensive configuration", configuration.get());
        assertEquals(1, initializationCount.get());
    }

    private void sleep(int val) {
        try {
            TimeUnit.SECONDS.sleep(val);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }

    // 该函数证明 LazyConstant 使用的是同一个线程, 这里没有新的线程创建
    @Test
    void supplierRunsInTheCallingThread() {
        Thread callingThread = Thread.currentThread();
        AtomicReference<Thread> supplierThread = new AtomicReference<>();

        LazyConstant<String> configuration = LazyConstant.of(() -> {
            supplierThread.set(Thread.currentThread());
            return "expensive configuration";
        });

        assertNull(supplierThread.get());

        configuration.get();

        assertSame(callingThread, supplierThread.get());
    }

    /**
     * 学习目标：LazyConstant 初始化失败也是永久状态，后续访问不会重试初始化。
     *
     * <p>
     * 第一次 {@code get()} 执行初始化器。初始化器抛出的 IllegalStateException 被包装为
     * NoSuchElementException 的 cause。第二次 {@code get()} 仍抛 NoSuchElementException，
     * 但初始化器不会再次执行，所以 attempts 最终仍为 1；第二次异常也不再携带原始 cause。
     * </p>
     *
     * <p>
     * 容易误解：示例中的 {@code return 27} 实际永远不会执行，因为 LazyConstant 不负责重试。
     * 它适合常量初始化，不适合需要反复尝试的远程调用；重试逻辑应放进初始化器内部或使用其他抽象。
     * </p>
     */
    @Test
    void initializationFailureIsPermanentAndPreservesItsCause() {
        AtomicInteger attempts = new AtomicInteger();
        LazyConstant<Integer> value = LazyConstant.of(() -> {
            if (attempts.incrementAndGet() == 1) {
                throw new IllegalStateException("temporary failure");
            }
            return 27;
        });

        NoSuchElementException first = assertThrows(NoSuchElementException.class, value::get);
        NoSuchElementException second = assertThrows(NoSuchElementException.class, value::get);

        assertInstanceOf(IllegalStateException.class, first.getCause());
        assertNull(second.getCause());
        assertEquals(1, attempts.get());
    }
}
