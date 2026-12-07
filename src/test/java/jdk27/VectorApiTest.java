package jdk27;

import jdk.incubator.vector.IntVector;
import jdk.incubator.vector.VectorSpecies;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** JEP 537：Vector API（第十二次孵化）。 */
class VectorApiTest {

    private static final VectorSpecies<Integer> SPECIES = IntVector.SPECIES_128;

    /**
     * 学习目标：Vector API 可以一次对多个 lane（通道）执行相同的数值运算。
     *
     * <p>{@code SPECIES_128} 是 128 位向量，一个 int 占 32 位，因此这里有 4 个 lane。
     * 两个数组分别装载成 IntVector，一次 add 对四个对应位置做加法，再把结果写回数组，
     * 最终得到 [11, 22, 33, 44]。</p>
     *
     * <p>容易误解：单元测试只能证明结果正确，不能证明 CPU 一定生成了某条 SIMD 指令，
     * 也不能证明一定比普通循环快；性能需要结合目标硬件、JIT 预热和 JMH 验证。生产代码还要
     * 处理数组长度不是向量长度整数倍时剩余的尾部元素。</p>
     */
    @Test
    void vectorAdditionProcessesSeveralIntegersPerInstruction() {
        int[] left = {1, 2, 3, 4};
        int[] right = {10, 20, 30, 40};
        int[] result = new int[SPECIES.length()];

        IntVector leftVector = IntVector.fromArray(SPECIES, left, 0);
        IntVector rightVector = IntVector.fromArray(SPECIES, right, 0);
        leftVector.add(rightVector).intoArray(result, 0);

        assertArrayEquals(new int[]{11, 22, 33, 44}, result);
    }
}
