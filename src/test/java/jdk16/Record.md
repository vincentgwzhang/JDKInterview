Java `record` 是面试和认证考试(比如 OCP)中的高频考点,下面整理一些常见的坑和考点:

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
- 一旦创建就不可变
- 不能在 record 内部有 setter,也不能在方法体里给字段重新赋值

```java
public record Point(int x, int y) {
    public void setX(int x) { this.x = x; } // 编译错误!x 是 final
}
```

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

**5. 静态字段和静态方法**
record 可以有静态字段、静态方法,也可以有静态初始化块,但**不能有实例字段**(除了构造器参数对应的那些)。

```java
public record Point(int x, int y) {
    static int count = 0;  // 合法
    static { count = 100; } // 合法
    // int z; // 非法!不能额外声明实例字段
}
```

**6. 可以有额外的实例方法**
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

**7. 不能是 abstract**
record 不能声明为 `abstract`,因为它本身就是设计成"最终具体类"。

**8. 局部 record(Local Records)**
可以在方法体内部定义 record(Java 16+ 支持),常用于临时聚合数据:

```java
void process() {
    record Pair(String key, int value) {}
    Pair p = new Pair("a", 1);
}
```

**9. 泛型 record**
record 支持泛型:

```java
public record Box<T>(T value) {}
```

**10. record 与模式匹配(Record Patterns)**
这是 Java 21 引入的正式特性,和 `switch` 结合非常常考:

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



**11. 序列化相关**
record 实现了 `Serializable` 时,序列化机制会用 canonical constructor 来反序列化,而不是走传统的字段直接赋值方式——这个是相对冷门但偶尔会考的点。

**总结高频排雷点**
| 误区 | 正确认知 |
|---|---|
| record 可以被继承 | 不行,隐式 final |
| accessor 叫 getName() | 不对,叫 name() |
| compact constructor 要写参数列表 | 不需要 |
| record 里能加实例字段 | 不行,只能加静态字段 |
| record 不能实现接口 | 可以实现接口 |

如果你是在准备 OCP 认证考试,这些点(尤其是 accessor 命名、compact constructor、不能继承、隐式 final)几乎每次都会出现在题目里。