Java `record` 是面试和认证考试(比如 OCP)中的高频考点。它在 JDK 14、15 中是预览特性，从 **JDK 16** 起正式可用。record 适合表达“透明的数据载体”，但它并不是 JavaBean 的简写。

**1. 隐式生成的成员**

record 会自动生成:
- 每个字段的 **accessor 方法**(注意不是 `getXxx()`,而是和字段同名,比如 `name()` 不是 `getName()`)
- **canonical constructor**(规范构造器)
- `equals()`、`hashCode()`、`toString()`

```java
public record Person(String name, int age) {}

Person p = new Person("Tom", 20);
p.name();  // 不是 p.getName()
```

**2. 隐式 final 和不能继承**
- record 本身是 `final` 的,不能被继承
- record 不能 extends 其他类(隐式继承 `java.lang.Record`),但**可以 implements 接口**
- 上一轮我们讨论过的这个考点很常考

**3. 字段隐式是 final 的**
record 的所有字段都是 `private final`,意味着:
- component 引用一旦赋值就不能再指向别处
- 可以声明一个名字像 setter 的普通方法，但它不能给 component 字段重新赋值，因此不具备传统 setter 的语义

```java
public record Point(int x, int y) {
    public void setX(int x) { this.x = x; } // 编译错误!x 是 final
}
```

这里保证的是**浅不可变**，不是深不可变。如果 component 是 `List`、数组等可变对象，其内部内容仍可能被修改。需要真正隔离可变状态时，应在构造器中做防御性拷贝（例如 `List.copyOf`），必要时 accessor 返回副本。

**4. Compact Constructor(紧凑构造器)**
这是一个高频考点——可以省略参数列表,直接在构造器里做校验或修改参数:

```java
public record Range(int min, int max) {
    public Range {  // 注意没有括号参数列表
        if (min > max) throw new IllegalArgumentException("min > max");
        // 可以对参数重新赋值(这里赋的是隐式参数,不是 this.min)
        min = Math.max(min, 0);
    }
}
```
考点细节:紧凑构造器里**不能**显式给 `this.min = min` 这种赋值(编译器会在紧凑构造器最后自动补上字段赋值),但可以对参数变量本身重新赋值。

**5. Canonical Constructor(规范构造器)**

Canonical Constructor 的参数由 Record Header 决定,不一定是参数最多的构造器。

```java
record Student(int id, String name) {

    public Student(int id) {
        this(id, "Unknown");
    }

    public Student(int id, String firstName, String lastName) {
        this(id, firstName + " " + lastName);
    }
}
```

这里存在三个构造器:

| Constructor | 参数数量 | 类型 |
|---|---:|---|
| `Student(int, String)` | 2 | Canonical Constructor |
| `Student(int)` | 1 | Non-canonical Constructor |
| `Student(int, String, String)` | 3 | Non-canonical Constructor |

虽然第三个构造器的参数更多,但 Canonical Constructor 仍然是由 Record Header `Student(int id, String name)` 确定的 `Student(int, String)`。

所有 Non-canonical Constructors 都必须直接或间接委托给 Canonical Constructor。例如:

```java
record Student(int id, String name) {

    public Student(int id) {
        this(id, "Unknown");
    }

    public Student() {
        this(0);
    }
}
```

这里的委托链为:

```text
Student()
    -> Student(int id)
        -> Student(int id, String name)  // Canonical Constructor
```

建议记住三个规则:

- **唯一性:** 每个 record 有且只有一个 Canonical Constructor。
- **签名约束:** 它的参数类型、数量及顺序由 Record Header 决定。
- **委托约束:** 所有 Non-canonical Constructors 必须直接或间接委托给它。
- **可见性约束:** 显式声明的 Canonical Constructor 不能比 record 本身具有更严格的访问权限。
- **参数约束:** 普通形式的 Canonical Constructor 的参数名称、类型和顺序必须与 Record Header 对应；它不能显式调用其他构造器。

严格来说,不应该把 Canonical Constructor 称为 Default Constructor。Default Constructor 是 Java 中的专有术语,指普通类没有声明任何构造器时,由编译器隐式提供的无参构造器。

**6. 静态字段和静态方法**
record 可以有静态字段、静态方法,也可以有静态初始化块,但**不能有实例字段**(除了构造器参数对应的那些)。

```java
public record Point(int x, int y) {
    static int count = 0;  // 合法
    static { count = 100; } // 合法
    // int z; // 非法!不能额外声明实例字段
}
```

**7. 可以有额外的实例方法**
record 内部可以自定义方法,也可以重写 `equals()`、`hashCode()`、`toString()`、accessor 方法。

```java
public record Circle(double radius) {
    public double area() {  // 自定义方法,合法
        return Math.PI * radius * radius;
    }
    
    public double radius() {  // 重写 accessor,合法
        return Math.max(radius, 0);
    }
}
```

**8. 不能是 abstract**
record 不能声明为 `abstract`,因为它本身就是设计成"最终具体类"。

**9. 局部 record(Local Records)**
可以在方法体内部定义 record(Java 16+ 支持),常用于临时聚合数据:

```java
void process() {
    record Pair(String key, int value) {}
    Pair p = new Pair("a", 1);
}
```

**10. 泛型 record**
record 支持泛型:

```java
public record Box<T>(T value) {}
```

**11. record 与模式匹配(Record Patterns)**
这是 **Java 21** 引入的正式特性（不是 JDK 16 record 本身的一部分）,和 `switch` 结合非常常考:

```java
record Point(int x, int y) {}

static String describe(Object obj) {
    return switch (obj) {
        case Point(int x, int y) when x == y -> "对角线上的点";
        case Point(int x, int y) -> "普通点: " + x + "," + y;
        default -> "未知";
    };
}
```

虽然 `describe` 的形参类型是 `Object`,但传入对象的运行时类型仍然可以是 `Point`,因为继承关系是:

```text
java.lang.Object
    -> java.lang.Record
        -> Point
```

每个具体的 record 类都会隐式继承 `java.lang.Record`,而 `java.lang.Record` 又继承 `Object`。因此可以用 `Object` 类型的变量引用一个 `Point` 对象:

```java
Object obj = new Point(1, 2);
```

`case Point(int x, int y)` 是一个 Record Pattern。它不是在判断 `obj` 的声明类型,而是在检查它的**运行时类型**是否为 `Point`;匹配成功后,还会调用组件访问器 `x()` 和 `y()` 将值解构到局部变量中。

它大致可以理解为:

```java
if (obj instanceof Point point) {
    int x = point.x();
    int y = point.y();
    // 执行对应分支
}
```

所以前面的 `switch` 大致等价于:

```java
static String describe(Object obj) {
    if (obj instanceof Point point) {
        int x = point.x();
        int y = point.y();

        if (x == y) {
            return "对角线上的点";
        }

        return "普通点: " + x + "," + y;
    }

    return "未知";
}
```

其中 `when x == y` 是 guard(守卫条件):只有对象是 `Point`,完成解构,并且 `x == y` 时,第一个 `case` 才会匹配。其余 `Point` 会进入第二个 `case`。

这里还要区分两个概念:

- `java.lang.Record` 是所有 record 类的抽象直接父类。
- `Point` 是一个具体 record 类,它不是自己的父类;它的直接父类是 `java.lang.Record`。

还支持**嵌套解构**:

```java
// Example 1:
record Line(Point start, Point end) {}

if (obj instanceof Line(Point(var x1, var y1), Point(var x2, var y2))) {
    // 直接拿到四个坐标值
}

// Example 2:
record Point(int x, int y) {}

static void test(Object obj) {
    if (obj instanceof Point(int x, int y)) {
        System.out.println("这是一个点,坐标是: " + x + ", " + y);
    }
}
```



**12. 序列化相关**
record 实现了 `Serializable` 时,序列化机制会用 canonical constructor 来反序列化,而不是走传统的字段直接赋值方式——这个是相对冷门但偶尔会考的点。

**13. record 只是浅不可变**

`private final` 只固定 component 字段保存的值；如果保存的是可变对象引用，对象本身仍可变：

```java
record Team(List<String> members) {}

List<String> source = new ArrayList<>();
Team team = new Team(source);
source.add("Alice");            // team.members() 也能看到 Alice
```

常见修复方式是在 compact constructor 中写 `members = List.copyOf(members)`。数组则通常需要在构造和读取时分别复制，才能避免两端泄漏内部状态。

**14. 自动生成的 equals 对数组不是深比较**

自动生成的 `equals()` 会逐个比较 component，引用类型遵循该类型自身的 `equals()`。数组没有按内容重写 `equals()`，所以两个内容相同但实例不同的数组，放进 record 后仍不相等。若业务要求按数组内容相等，需要防御性复制并自行重写 `equals()`/`hashCode()`，使用 `Arrays.equals`/`Arrays.hashCode`。

**15. 嵌套 record 与捕获限制**

- 成员 record（声明在类内部）隐式是 `static`，即使外部类不是 static。
- 局部 record 也属于静态上下文，不能捕获外围方法的局部变量或外部实例字段。
- 因而 record 不会像普通非 static 内部类那样偷偷保存外部类实例。

**16. Record Component 上的注解会按 Target 传播**

Record Component 是一种独立的声明位置，可使用 `ElementType.RECORD_COMPONENT`。如果一个注解的 `@Target` 同时允许 `FIELD`、`METHOD` 或 `PARAMETER`，编译器还会把它传播到对应的隐式字段、accessor 或 Canonical Constructor 参数。反射时可通过 `Class.getRecordComponents()` 读取 component 元数据。

**17. 可变参数与泛型限制**

最后一个 component 可以是 varargs：

```java
record Tags(String... values) {}
```

它本质仍是数组，因此同时具有“浅不可变”和“数组按引用相等”的陷阱。record 可以声明类型参数，但不能让 Canonical Constructor 自己再声明独立的类型参数。

**18. 只能用编译失败验证的声明限制**

以下代码都不合法，不能直接写进正常测试源码中；`RecordCaseStudy` 使用 Java Compiler API 动态编译片段来验证它们：

- record 不能显式 `extends` 其他类，也不能声明为 `abstract`。
- 除 Record Header 对应字段外，不能再声明实例字段。
- Non-canonical Constructor 的第一条语句必须通过 `this(...)` 最终委托给 Canonical Constructor。
- compact constructor 不能显式给 component 字段赋值。
- component 名不能与 `Object` 中某些不可覆盖方法冲突，例如 `getClass`、`hashCode`、`toString`、`wait`、`notify`。

**测试索引**

对应的可执行示例位于 `RecordCaseStudy.java`。每个 `@Test` 名称直接描述它验证的规则；正常行为使用断言和反射验证，非法语法使用 Java Compiler API 验证“必须编译失败”。

**总结高频排雷点**
| 误区 | 正确认知 |
|---|---|
| record 可以被继承 | 不行,隐式 final |
| accessor 叫 getName() | 不对,叫 name() |
| compact constructor 要写参数列表 | 不需要 |
| Canonical Constructor 一定是参数最多的构造器 | 不对,它的签名由 Record Header 决定 |
| `Object` 形参不能匹配具体 record | 可以,Record Pattern 检查对象的运行时类型并解构组件 |
| record 里能加实例字段 | 不行,只能加静态字段 |
| record 不能实现接口 | 可以实现接口 |
| record 一定深度不可变 | 不对，只是浅不可变；可变 component 需要防御性拷贝 |
| 两个内容相同的数组 component 会使 record 相等 | 不一定，数组默认按引用比较 |
| 成员 record 会捕获外部类实例 | 不会，成员 record 隐式为 static |
| Record Pattern 从 JDK 16 就可用 | 不对，Record Pattern 在 JDK 21 正式发布 |

如果你是在准备 OCP 认证考试,这些点(尤其是 accessor 命名、compact constructor、不能继承、隐式 final)几乎每次都会出现在题目里。
