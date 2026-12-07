package threading.step3_locks;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 演示死锁成因与固定加锁顺序的避免方式（不在测试中故意挂死 JUnit）。
 */
class DeadlockPreventionTest {

    /**
     * 学习点：多个线程获取多把锁时保持一致的加锁顺序，可以避免循环等待导致的死锁。
     */
    @Test
    void orderedLocksPreventDeadlock() throws Exception {
        Lock lockA = new ReentrantLock();
        Lock lockB = new ReentrantLock();
        var ok = new java.util.concurrent.atomic.AtomicBoolean(false);

        Thread t1 = new Thread(() -> acquireOrdered(lockA, lockB, () -> ok.set(true)));
        Thread t2 = new Thread(() -> acquireOrdered(lockA, lockB, () -> ok.set(true)));
        t1.start();
        t2.start();
        t1.join(2000);
        t2.join(2000);
        assertTrue(ok.get());
    }

    private static void acquireOrdered(Lock first, Lock second, Runnable action) {
        first.lock();
        try {
            second.lock();
            try {
                action.run();
            } finally {
                second.unlock();
            }
        } finally {
            first.unlock();
        }
    }

    static boolean acquireOrderedCorrectly(Lock first, Lock second, Runnable action) throws InterruptedException {
        if (!first.tryLock(100, TimeUnit.MILLISECONDS)) {
            return false;
        }
        try {
            // 程序来到这里代表已经拿到 first lock

            if (!second.tryLock(100, TimeUnit.MILLISECONDS)) {
                return false;
            }

            try {

                // 程序来到这里代表 second lock
                action.run();
                return true;
            } finally {
                second.unlock();
            }
        } finally {
            first.unlock();
        }
    }
}
