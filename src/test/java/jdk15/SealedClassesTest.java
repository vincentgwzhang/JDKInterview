package jdk15;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SealedClassesTest {

    sealed interface Shape permits Circle, Rectangle, BBB {
    }

    record Circle(double radius) implements Shape {
    }

    record Rectangle(double w, double h) implements Shape {
    }

    non-sealed class BBB implements Shape {

    }

    class CCC extends BBB {

    }

    static double area(Shape shape) {
        return switch (shape) {
            case Circle c -> Math.PI * c.radius() * c.radius();
            case Rectangle r -> r.w() * r.h();
            case BBB b -> switch (b) {
                case CCC c -> 12;
                case BBB x -> 123;
            };
        };
    }

    @Test
    void sealedEnablesExhaustiveSwitch() {
        assertEquals(Math.PI, area(new Circle(1)), 1e-9);
        assertEquals(6, area(new Rectangle(2, 3)));
    }
}
