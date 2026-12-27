package jdk12;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class TeeingCollectorTest {

    record MinMax(int min, int max) {
    }

    @Test
    void teeingCombinesTwoCollectors() {
        List<Integer> nums = List.of(3, 1, 4, 1, 5);
        MinMax mm = nums.stream().collect(Collectors.teeing(
                Collectors.minBy(Integer::compareTo),
                Collectors.maxBy(Integer::compareTo),
                (min, max) -> new MinMax(min.orElseThrow(), max.orElseThrow())));
        assertEquals(1, mm.min());
        assertEquals(5, mm.max());
    }

    record Employee(String name, double salary) {
    }

    record SalaryReport(double average, long count) {
    }

    @Test
    void teeingSeperateEmployeeAndSalaryReport() {
        List<Employee> employees = List.of(
                new Employee("Epm1", 1000),
                new Employee("Epm2", 2000),
                new Employee("Epm3", 3000),
                new Employee("Epm4", 4000));
        SalaryReport report = employees.stream().collect(
                Collectors.teeing(
                        Collectors.averagingDouble(Employee::salary),
                        Collectors.counting(),
                        SalaryReport::new));
        assertEquals(2500, report.average());
        assertEquals(4, report.count());
    }
}
