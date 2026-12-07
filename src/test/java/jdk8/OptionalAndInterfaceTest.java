package jdk8;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class OptionalAndInterfaceTest {

    interface Greeter {
        default String greet(String name) {
            return "Hello, " + name;
        }

        static String version() {
            return "JDK8";
        }
    }

    static class EnglishGreeter implements Greeter {
        @Override
        public String greet(String name) {
            return Greeter.super.greet(name) + " (en)";
        }
    }

    // 继承是可以的
    static class FranceGreeter extends EnglishGreeter {
        @Override
        public String greet(String name) {
            return super.greet(name);
        }
    }

    /**
     * 学习目标：理解 {@link Optional#orElse(Object)} 与
     * {@link Optional#orElseGet(java.util.function.Supplier)} 的求值时机不同。
     *
     * <p>{@code orElse} 接收的是一个已经计算好的值，而不是 Supplier。Java 在调用方法前
     * 必须先计算所有实参，所以即使 Optional 已经有值，写在 orElse 参数中的
     * {@code createDefaultValue(calls)} 仍然会执行。最终虽然返回 existing，但计数已经加 1。</p>
     *
     * <p>{@code orElseGet} 接收 Supplier，具有延迟求值语义：Optional 有值时不执行 Supplier；
     * 只有 Optional 为空时才执行它。因此昂贵计算、数据库查询或带副作用的备用逻辑应优先放在
     * orElseGet 中；普通常量默认值使用 orElse 更简洁。</p>
     *
     * <p>容易误解：不是 orElse 主动调用了 Supplier，而是类似
     * {@code optional.orElse(supplier.get())} 的代码会先执行 {@code supplier.get()}，
     * 得到参数值以后，Java 才真正调用 orElse。</p>
     */
    @Test
    void optionalOrElseVsOrElseGet() {
        AtomicInteger calls = new AtomicInteger();

        Optional<String> present = Optional.of("existing");
        assertEquals("existing", present.orElse(createDefaultValue(calls)));
        assertEquals(1, calls.get(), "orElse 的参数在方法调用前已经被计算");

        assertEquals("existing", present.orElseGet(() -> createDefaultValue(calls)));
        assertEquals(1, calls.get(), "Optional 有值时，orElseGet 不执行 Supplier");

        Optional<String> empty = Optional.empty();
        assertEquals("lazy", empty.orElseGet(() -> {
            calls.incrementAndGet();
            return "lazy";
        }));
        assertEquals(2, calls.get(), "Optional 为空时，orElseGet 才执行 Supplier");
    }

    private static String createDefaultValue(AtomicInteger calls) {
        calls.incrementAndGet();
        return "default";
    }

    @Test
    void defaultAndStaticOnInterface() {
        assertEquals("Hello, Java (en)", new EnglishGreeter().greet("Java"));
        assertEquals("JDK8", Greeter.version());
    }

    @Test
    void javaTimeApi() {
        LocalDate d = LocalDate.of(2014, 3, 18);
        assertEquals(2014, d.getYear());
        assertTrue(d.isBefore(LocalDate.now()));
    }
}
