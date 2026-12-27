package jdk9;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 比较 JDK 9 的 {@code of} 工厂方法与 JDK 10 的 {@code copyOf} 工厂方法。
 *
 * <ul>
 * <li>{@code of} 从直接传入的元素或键值对创建不可修改集合。</li>
 * <li>{@code copyOf} 根据已有集合或映射创建不可修改的浅快照。
 * 源容器后续的修改不会反映到结果里，元素、键和值对象本身仍可共享。</li>
 * <li>两组工厂都拒绝 {@code null} 元素或键值。{@code copyOf} 可能复用合适的
 * 不可修改实例，调用者应按内容比较结果。</li>
 * </ul>
 */
class ImmutableCollectionsTest {

    /**
     * 比较 {@code List.of} 和 {@code List.copyOf} 的输入与结果。
     *
     * <p>两者均保留输入顺序和重复元素。{@code List.copyOf} 按源集合的迭代顺序
     * 建立快照，因此源列表后续替换元素时，快照仍保留原内容。
     */
    @Test
    void listFactoriesPreserveOrderAndDuplicates() {
        List<String> direct = List.of("b", "a", "b");
        List<String> source = new ArrayList<>(Arrays.asList("b", "a", "b"));
        List<String> snapshot = List.copyOf(source);

        source.set(0, "c");

        assertEquals(Arrays.asList("b", "a", "b"), direct);
        assertEquals(direct, snapshot);
        assertThrows(UnsupportedOperationException.class, () -> direct.add("c"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.set(0, "c"));
    }

    /**
     * {@code List.of} 拒绝参数中的 {@code null}，{@code List.copyOf}
     * 拒绝源集合里的 {@code null}。
     */
    @Test
    void listFactoriesRejectNullElements() {
        assertThrows(NullPointerException.class, () -> List.of("a", null));
        assertThrows(NullPointerException.class, () -> List.copyOf(Arrays.asList("a", null)));
    }

    /**
     * 比较 {@code Set.of} 和 {@code Set.copyOf} 对重复元素的处理。
     *
     * <ul>
     * <li>{@code Set.of} 遇到相等的元素时抛出 {@code IllegalArgumentException}。</li>
     * <li>{@code Set.copyOf} 接收任意 {@code Collection}，对相等元素仅保留其中任意一个，
     * 并且源集合后续的变化不会进入快照。</li>
     * <li>两者的迭代顺序均未指定，测试通过集合相等性验证成员。</li>
     * </ul>
     */
    @Test
    void setFactoriesHandleDuplicatesDifferently() {
        assertThrows(IllegalArgumentException.class, () -> Set.of("a", "a"));

        Set<String> direct = Set.of("a", "b");
        List<String> source = new ArrayList<>(List.of("a", "b", "a"));
        Set<String> snapshot = Set.copyOf(source);
        source.add("c");

        assertEquals(direct, snapshot);
        assertEquals(new HashSet<>(Arrays.asList("a", "b")), snapshot);
        assertThrows(UnsupportedOperationException.class, () -> direct.add("c"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove("a"));
    }

    /**
     * 即使源集合允许存放 {@code null}，{@code Set.copyOf} 也会拒绝它，
     * 与直接向 {@code Set.of} 传入 {@code null} 的行为一致。
     */
    @Test
    void setFactoriesRejectNullElements() {
        assertThrows(NullPointerException.class, () -> Set.of("a", null));
        assertThrows(NullPointerException.class, () -> Set.copyOf(Arrays.asList("a", null)));
    }

    /**
     * 比较 {@code Map.of} 和 {@code Map.copyOf} 对键值对的处理。
     *
     * <ul>
     * <li>{@code Map.of} 拒绝重复键，但允许不同键映射到相等的值。</li>
     * <li>{@code Map.copyOf} 接收已有 {@code Map}，每个键只对应一个当前值。
     * 如果源映射曾对同一个键执行多次 {@code put}，快照只会看到复制时的值。</li>
     * <li>两者的迭代顺序均未指定，测试通过映射相等性验证键值对。</li>
     * </ul>
     */
    @Test
    void mapFactoriesCompareDuplicateKeysAndSnapshotValues() {
        assertThrows(IllegalArgumentException.class, () -> Map.of("a", 0, "a", 1));

        Map<String, Integer> direct = Map.of("a", 1, "b", 1);
        Map<String, Integer> source = new HashMap<>();
        source.put("a", 0);
        source.put("a", 1);
        source.put("b", 1);
        Map<String, Integer> snapshot = Map.copyOf(source);

        source.put("a", 2);
        source.remove("b");

        assertEquals(direct, snapshot);
        assertEquals(1, snapshot.get("a"));
        assertEquals(1, snapshot.get("b"));
        assertThrows(UnsupportedOperationException.class, () -> direct.put("c", 3));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.put("a", 2));
    }

    /**
     * {@code Map.of} 和 {@code Map.copyOf} 都拒绝 {@code null} 键和值。
     * {@code HashMap} 可以存放这些条目，因此可作为 {@code Map.copyOf} 的反例输入。
     */
    @Test
    void mapFactoriesRejectNullKeysAndValues() {
        assertThrows(NullPointerException.class, () -> Map.of(null, 1));
        assertThrows(NullPointerException.class, () -> Map.of("a", null));

        Map<String, Integer> nullKey = new HashMap<>();
        nullKey.put(null, 1);
        Map<String, Integer> nullValue = new HashMap<>();
        nullValue.put("a", null);

        assertThrows(NullPointerException.class, () -> Map.copyOf(nullKey));
        assertThrows(NullPointerException.class, () -> Map.copyOf(nullValue));
    }
}
