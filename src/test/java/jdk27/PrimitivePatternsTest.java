package jdk27;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** JEP 532：原始类型模式匹配（第五次预览）。 */
class PrimitivePatternsTest {

    /**
     * 学习目标：原始类型模式判断的是“当前数值能否精确、安全地转换”，而不只是变量的声明类型。
     *
     * <p>{@code small} 和 {@code large} 都声明为 {@code int}，但 byte 的范围只有 -128～127。
     * 因此 100 可以匹配 {@code byte b}，并得到值为 100 的模式变量 b；1000 则无法匹配。</p>
     *
     * <p>容易误解：这不等价于 {@code (byte) value}。强制转换 1000 会截断数据，模式匹配
     * 会拒绝这种有损转换，所以它也可以代替一部分手写的数值范围检查。</p>
     */
    @Test
    void instanceofCanCheckWhetherANumberFitsExactly() {
        int small = 100;
        int large = 1_000;

        assertTrue(small instanceof byte b && b == 100);
        assertFalse(large instanceof byte);
    }

    /**
     * 学习目标：浮点模式匹配判断的是 double 的当前值能否被 float 精确表示，而不只是
     * float 的数值范围是否足够大。
     *
     * <p>1.5 的二进制表示是精确的，因此从 double 转为 float 不会损失信息，匹配成功。
     * 0.1 无法用有限位二进制小数精确表示，并且 double 和 float 保存的近似值不同；
     * 从 double 缩小为 float 会丢失精度，所以匹配失败。</p>
     *
     * <p>容易误解：0.1 明显位于 float 的数值范围内，但“没有溢出”不等于“精确转换”。
     * 原始类型模式要求转换后再转回原类型仍能保持原来的数值。</p>
     */
    @Test
    void doubleMatchesFloatOnlyWhenValueCanBeRepresentedExactly() {
        double exactlyRepresentable = 1.5;
        double losesPrecision = 0.1;

        assertTrue(exactlyRepresentable instanceof float f && f == 1.5F);
        assertFalse(losesPrecision instanceof float);
    }

    /**
     * 学习目标：{@code switch} 可以按照原始值能否精确适配某种类型来选择分支。
     *
     * <p>case 按书写顺序匹配：42 能表示为 byte；1000 超出 byte 范围但能表示为 short；
     * 100000 两者都不满足，进入 default。</p>
     *
     * <p>容易误解：JVM 并不是脱离 case 顺序自动寻找“最合适的类型”。分支顺序仍然重要；
     * 如果宽范围、无条件匹配的模式放在窄模式前面，后面的 case 可能不可达。</p>
     */
    @Test
    void switchCanSelectPrimitivePatterns() {
        assertEquals("byte: 42", describe(42));
        assertEquals("short: 1000", describe(1_000));
        assertEquals("int: 100000", describe(100_000));
    }

    private static String describe(int value) {
        return switch (value) {
            case byte b -> "byte: " + b;
            case short s -> "short: " + s;
            default -> "int: " + value;
        };
    }
}
