package jdk16;

import org.junit.jupiter.api.Test;

import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Record.md 中每一个编号知识点的可执行验证。 */
class RecordCaseStudy {

    interface Named {
        String name();
    }

    record Person(String name, int age) implements Named {
        static int instances;

        static {
            instances = 0;
        }

        Person {
            if (age < 0) {
                throw new IllegalArgumentException("age");
            }
            name = name.strip();
            instances++;
        }

        Person(String name) {
            this(name, 0);
        }

        String description() {
            return name + ":" + age;
        }
    }

    record ExplicitCanonical(String value) {
        ExplicitCanonical(String value) {
            this.value = value.toUpperCase();
        }
    }

    record Team(List<String> members) {
    }

    record SafeTeam(List<String> members) {
        SafeTeam {
            members = List.copyOf(members);
        }
    }

    record Box<T>(T value) {
    }

    record Point(int x, int y) {
    }

    record Line(Point start, Point end) {
    }

    record Bytes(byte[] value) {
    }

    record Tags(String... values) {
    }

    static class Container {
        record Nested(int value) {
        }
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target({ ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER })
    @interface Marker {
    }

    record Annotated(@Marker String value) {
    }

    record SerializableUser(String name) implements Serializable {
        static int constructorCalls;

        SerializableUser {
            constructorCalls++;
        }
    }

    // 组件字段隐式为 private final，访问器与组件同名。默认 equals 和 hashCode 按组件值确定相等性，toString
    // 展示组件名称和值。
    @Test
    void generatedMembersHaveTheSpecifiedShapeAndValueSemantics() throws Exception {
        Person first = new Person(" Alice ", 20);
        Person second = new Person("Alice", 20);

        assertEquals("Alice", first.name());
        assertEquals(20, first.age());
        assertThrows(NoSuchMethodException.class, () -> Person.class.getDeclaredMethod("getName"));
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals("Person[name=Alice, age=20]", first.toString());
        assertTrue(Modifier.isPrivate(Person.class.getDeclaredField("name").getModifiers()));
        assertTrue(Modifier.isFinal(Person.class.getDeclaredField("name").getModifiers()));
    }

    // record 隐式为 final，直接父类固定为 java.lang.Record。生成的访问器可以实现签名匹配的接口方法。
    @Test
    void recordIsFinalExtendsJavaLangRecordAndMayImplementInterfaces() {
        assertTrue(Modifier.isFinal(Person.class.getModifiers()));
        assertSame(Record.class, Person.class.getSuperclass());
        assertTrue(Named.class.isAssignableFrom(Person.class));
        assertEquals("Bob", ((Named) new Person("Bob", 1)).name());
        assertEquals("Bob", new Person("Bob", 1).name());
    }

    // 紧凑构造器可以校验并规范化参数。校验通过后，编译器将处理后的参数赋给组件字段。
    @Test
    void compactConstructorCanValidateAndNormalizeParameters() {
        assertEquals("Carol", new Person(" Carol ", 2).name());
        assertThrows(IllegalArgumentException.class, () -> new Person("Carol", -1));
    }

    // 显式规范构造器可以自行初始化组件字段。重载构造器可以委托给规范构造器，带组件的 record 不会自动获得无参构造器。
    @Test
    void canonicalAndNonCanonicalConstructorsFollowTheirRules() {
        assertEquals("UNKNOWN", new ExplicitCanonical("unknown").value());
        assertEquals(0, new Person("Dave").age());
        assertEquals(2, Person.class.getRecordComponents().length);
        assertDoesNotThrow(() -> Person.class.getDeclaredConstructor(String.class, int.class));
        assertThrows(NoSuchMethodException.class, Person.class::getDeclaredConstructor);
    }

    // record 可以声明静态字段、静态初始化块和额外的实例方法。实例字段来自 record header 中的组件。
    @Test
    void recordMayHaveStaticStateAndAdditionalInstanceMethodsButNoExtraInstanceField() {
        Person person = new Person("Eve", 3);

        assertEquals("Eve:3", person.description());
        assertTrue(Person.instances > 0);
        assertArrayEquals(new String[] { "instances", "name", "age" },
                Arrays.stream(Person.class.getDeclaredFields()).map(f -> f.getName()).toArray());
        assertArrayEquals(new String[] { "name", "age" },
                Arrays.stream(Person.class.getDeclaredFields())
                        .filter(field -> !Modifier.isStatic(field.getModifiers()))
                        .map(field -> field.getName())
                        .toArray(String[]::new));
    }

    // record 是具体类，可以显式实现组件访问器，自定义访问器返回的值。
    @Test
    void recordIsConcreteAndItsAccessorMayBeExplicitlyOverridden() {
        record NonNegative(int value) {
            @Override
            public int value() {
                return Math.max(value, 0);
            }
        }

        assertFalse(Modifier.isAbstract(NonNegative.class.getModifiers()));
        assertEquals(0, new NonNegative(-1).value());
    }

    // 方法内可以声明局部 record，用来把多个值组合成临时数据对象。
    @Test
    void localRecordCanBeUsedAsTemporaryDataCarrier() {
        record Pair(String key, int value) {
        }

        assertEquals(new Pair("answer", 42), new Pair("answer", 42));
    }

    // record 可以声明类型参数，Box<Integer> 的 value() 在调用处返回 Integer。
    @Test
    void genericRecordPreservesItsComponentValue() {
        Box<Integer> box = new Box<>(42);
        assertEquals(42, box.value());
    }

    // Java 21 的 record pattern 按运行时类型匹配并解构组件，支持 when 守卫和嵌套解构。
    @Test
    void recordPatternsCanTestAndDeconstructIncludingNestedRecords() {
        Object point = new Point(2, 2);
        String description = switch (point) {
            case Point(int x, int y) when x == y -> "diagonal";
            case Point(int x, int y) -> x + "," + y;
            default -> "unknown";
        };

        Object line = new Line(new Point(1, 2), new Point(3, 4));
        assertTrue(line instanceof Line(Point(var x1, var y1), Point(var x2, var y2))
                && x1 + y1 + x2 + y2 == 10);
        assertEquals("diagonal", description);
    }

    // 组件引用是 final，但引用的列表仍可变。List.copyOf 可以隔离原列表后续的结构变化，并禁止通过访问器修改返回的列表。
    @Test
    void recordsAreOnlyShallowlyImmutableAndDefensiveCopiesAreSometimesNeeded() {
        List<String> source = new ArrayList<>(List.of("a"));
        Team unsafe = new Team(source);
        SafeTeam safe = new SafeTeam(source);

        source.add("b");

        assertEquals(List.of("a", "b"), unsafe.members());
        assertEquals(List.of("a"), safe.members());
        assertThrows(UnsupportedOperationException.class, () -> safe.members().add("c"));
    }

    // 默认 equals 遵循组件自身的相等规则。数组按引用比较，因此内容相同的两个独立数组仍会使 record 不相等。
    @Test
    void generatedEqualsUsesComponentEqualsSoArraysRemainReferenceBased() {
        byte[] left = { 1, 2 };
        byte[] right = { 1, 2 };

        assertNotEquals(new Bytes(left), new Bytes(right));
        assertEquals(new Bytes(left), new Bytes(left));
        assertArrayEquals(left, right);
    }

    // 最后一个组件可以声明为 varargs，规范构造器支持可变参数调用，访问器返回数组。
    @Test
    void recordComponentMayBeVarargs() {
        assertArrayEquals(new String[] { "java", "record" }, new Tags("java", "record").values());
        assertTrue(Tags.class.getDeclaredConstructors()[0].isVarArgs());
    }

    // 成员 record 隐式为 static，创建它时无需提供外部类实例。
    @Test
    void memberRecordIsImplicitlyStatic() {
        assertTrue(Modifier.isStatic(Container.Nested.class.getModifiers()));
        assertEquals(7, new Container.Nested(7).value());
    }

    // 组件注解可根据 @Target 出现在组件、生成的字段、访问器和规范构造器参数上，运行时可通过反射检查。
    @Test
    void componentAnnotationIsPropagatedToApplicableGeneratedElements() throws Exception {
        assertNotNull(Annotated.class.getRecordComponents()[0].getAnnotation(Marker.class));
        assertNotNull(Annotated.class.getDeclaredField("value").getAnnotation(Marker.class));
        assertNotNull(Annotated.class.getDeclaredMethod("value").getAnnotation(Marker.class));
        assertNotNull(Annotated.class.getDeclaredConstructor(String.class)
                .getParameterAnnotations()[0][0]);
    }

    // 实现 Serializable 的 record 反序列化时会调用规范构造器，通过调用计数验证这一行为。
    @Test
    void deserializationInvokesCanonicalConstructor() throws Exception {
        SerializableUser original = new SerializableUser("Frank");
        byte[] bytes = serialize(original);
        SerializableUser.constructorCalls = 0;

        SerializableUser restored = deserialize(bytes, SerializableUser.class);

        assertEquals(original, restored);
        assertEquals(1, SerializableUser.constructorCalls);
    }

    // 动态编译验证非法声明，包括显式 extends、abstract、额外实例字段、缺少构造器委托、紧凑构造器直接赋值、保留组件名和局部 record
    // 捕获外部实例字段。
    @Test
    void languageRestrictionsProduceCompilationErrors() {
        assertDoesNotCompile("class Base {} record R(int x) extends Base {}");
        assertDoesNotCompile("abstract record R(int x) {}");
        assertDoesNotCompile("record R(int x) { int extra; }");
        assertDoesNotCompile("record R(int x) { R() {} }");
        assertDoesNotCompile("record R(int x) { R { this.x = x; } }");
        assertDoesNotCompile("record R(int hashCode) {}");
        assertDoesNotCompile("class C { int x; void m() { record R(int y) { int sum(){ return x+y; } } } }");
    }

    private static void assertDoesNotCompile(String source) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "该测试需要 JDK，而不是仅包含 JRE 的运行环境");
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///Snippet.java"),
                JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        };

        Boolean success = compiler.getTask(null, null, diagnostics, List.of("-proc:none"), null,
                List.of(file)).call();

        assertFalse(success, () -> "本应编译失败：" + source);
        assertFalse(diagnostics.getDiagnostics().isEmpty());
    }

    private static byte[] serialize(Serializable value) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(value);
        }
        return bytes.toByteArray();
    }

    private static <T> T deserialize(byte[] bytes, Class<T> type)
            throws IOException, ClassNotFoundException {
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return type.cast(input.readObject());
        }
    }
}
