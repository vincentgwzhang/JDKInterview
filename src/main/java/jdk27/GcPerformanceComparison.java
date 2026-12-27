package jdk27;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 要记住的知识点：
 * <ol>
 * <li>Xms 或者 Xmx 是说 heap 的内存大小
 * </li>
 * <li>heap = 年轻代 + 年老代 （ young generation + old generation）
 * </li>
 * <li>年轻代 = Eden + From/To
 * </li>
 * <li>JVM 默认是以 2:1(NewRatio = 2), 也就是 Old generation size = heap size / 3 * 2,
 * young generation size = heap size / 3
 * </li>
 * <li>Young generation size 默认是以 8:1:1 分配的(SurvivorRatio = 8)，
 * Eden = Young generation size / 10 * 8,
 * From / To 各占 1/10
 * </li>
 * <li>由于使用的是复制算法，所以要么 From 能用，要么 To 能用，所以
 * committed = Eden + From, or Eden + To,
 * 到最后，committed size = Eden + From(to) + Old generation size,
 * 也就是说损失了 heap size / 3 / 10 那么大的内存
 * </li>
 * </ol>
 */
public final class GcPerformanceComparison {

    private static final long MEBIBYTE = 1024L * 1024L;
    private static volatile long blackHole;

    private GcPerformanceComparison() {
    }

    /**
     * 运行 GC 对比测试。以下命令使用 Serial GC。
     *
     * <pre>{@code
     * java \
     * --enable-preview \
     * -Xms6g \
     * -Xmx6g \
     * -XX:+UseSerialGC \
     * -Xlog:gc*,safepoint:file=serial-gc.log:time,uptime,level,tags \
     * -cp target/classes \
     * jdk27.GcPerformanceComparison \
     * --warmup=10 \
     * --duration=60 \
     * --object-bytes=1024 \
     * --survivor-percent=10 \
     * --live-set-mib=512 \
     * --batch-size=1000
     * }</pre>
     *
     * @param args GC 测试的命令行参数
     */
    public static void main(String[] args) {
        Config config = Config.parse(args);
        // printEnvironment(config);
        gcSnapshots().stream().forEach(System.out::println);

        System.out.printf("%nWarming up for %d s...%n", config.warmupSeconds());

        // 在正式测量之前，先让 JVM、JIT 编译器和 GC 进入相对稳定的运行状态，避免“刚启动时的额外开销”污染正式测试结果。
        runWorkload(Duration.ofSeconds(config.warmupSeconds()), config);

        List<GcSnapshot> before = gcSnapshots();
        MemoryUsage heapBefore = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();

        System.out.printf("Measuring for %d s...%n", config.measureSeconds());
        Result result = runWorkload(Duration.ofSeconds(config.measureSeconds()), config);

        MemoryUsage heapAfter = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        List<GcSnapshot> after = gcSnapshots();
        printResult(result, heapBefore, heapAfter, before, after);
    }

    private static Result runWorkload(Duration duration, Config config) {
        long deadline = System.nanoTime() + duration.toNanos();
        long started = System.nanoTime();
        long allocatedBytes = 0;
        long objects = 0;
        int retainEvery = Math.max(1, 100 / config.survivorPercent());
        int retainedLimit = (int) Math.min(Integer.MAX_VALUE,
                config.liveSetMiB() * MEBIBYTE / config.objectBytes());
        ArrayDeque<byte[]> retained = new ArrayDeque<>(Math.max(1, retainedLimit));
        ThreadLocalRandom random = ThreadLocalRandom.current();

        while (System.nanoTime() < deadline) {
            for (int i = 0; i < config.batchSize(); i++) {
                byte[] value = new byte[config.objectBytes()];
                value[0] = (byte) random.nextInt();
                blackHole += value[0];
                allocatedBytes += value.length;
                objects++;

                if (objects % retainEvery == 0 && retainedLimit > 0) {
                    if (retained.size() == retainedLimit) {
                        retained.removeFirst();
                    }
                    retained.addLast(value);
                }
            }
        }
        long elapsedNanos = System.nanoTime() - started;
        return new Result(allocatedBytes, objects, retained.size(), elapsedNanos);
    }

    private static void printEnvironment(Config config) {
        Runtime runtime = Runtime.getRuntime();
        System.out.println("JDK:       " + Runtime.version());
        System.out.println("VM:        " + System.getProperty("java.vm.name"));
        System.out.println("GC:        " + gcSnapshots().stream().map(GcSnapshot::name).toList());
        System.out.printf("Heap max:  %.1f MiB%n", runtime.maxMemory() / (double) MEBIBYTE);
        System.out.println("CPU count: " + runtime.availableProcessors());
        System.out.println("Workload:  " + config);
    }

    private static void printResult(Result result, MemoryUsage heapBefore, MemoryUsage heapAfter,
            List<GcSnapshot> before, List<GcSnapshot> after) {
        double seconds = result.elapsedNanos() / 1_000_000_000.0;
        double allocatedMiB = result.allocatedBytes() / (double) MEBIBYTE;

        System.out.printf(Locale.ROOT, "%n--- Result ---%n");
        System.out.printf(Locale.ROOT, "Elapsed:               %.3f s%n", seconds);
        System.out.printf(Locale.ROOT, "Allocated:             %.1f MiB%n", allocatedMiB);
        System.out.printf(Locale.ROOT, "Allocation throughput: %.1f MiB/s%n", allocatedMiB / seconds);
        System.out.printf(Locale.ROOT, "Objects created:       %,d%n", result.objects());
        System.out.printf(Locale.ROOT, "Objects retained:      %,d%n", result.retainedObjects());
        System.out.printf(Locale.ROOT, "Heap init before/after:      %,d / %,d bytes (%.1f / %.1f MiB)%n",
                heapBefore.getInit(), heapAfter.getInit(),
                heapBefore.getInit() / (double) MEBIBYTE, heapAfter.getInit() / (double) MEBIBYTE);
        System.out.printf(Locale.ROOT, "Heap used before/after:      %,d / %,d bytes (%.1f / %.1f MiB)%n",
                heapBefore.getUsed(), heapAfter.getUsed(),
                heapBefore.getUsed() / (double) MEBIBYTE, heapAfter.getUsed() / (double) MEBIBYTE);
        System.out.printf(Locale.ROOT, "Heap committed before/after: %,d / %,d bytes (%.1f / %.1f MiB)%n",
                heapBefore.getCommitted(), heapAfter.getCommitted(),
                heapBefore.getCommitted() / (double) MEBIBYTE, heapAfter.getCommitted() / (double) MEBIBYTE);
        System.out.printf(Locale.ROOT, "Heap max before/after:       %,d / %,d bytes (%.1f / %.1f MiB)%n",
                heapBefore.getMax(), heapAfter.getMax(),
                heapBefore.getMax() / (double) MEBIBYTE, heapAfter.getMax() / (double) MEBIBYTE);

        System.out.println("GC during measurement:");
        for (int i = 0; i < after.size(); i++) {
            GcSnapshot end = after.get(i);
            GcSnapshot start = before.stream()
                    .filter(snapshot -> snapshot.name().equals(end.name()))
                    .findFirst()
                    .orElse(new GcSnapshot(end.name(), 0, 0));
            long collections = delta(end.collections(), start.collections());
            long timeMillis = delta(end.timeMillis(), start.timeMillis());
            System.out.printf(Locale.ROOT, "  %-28s %,6d collections, %,8d ms total%n",
                    end.name(), collections, timeMillis);
        }
        System.out.println("blackHole=" + blackHole);
    }

    private static long delta(long end, long start) {
        return end < 0 || start < 0 ? -1 : end - start;
    }

    private static List<GcSnapshot> gcSnapshots() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .map(bean -> new GcSnapshot(bean.getName(), bean.getCollectionCount(), bean.getCollectionTime()))
                .toList();
    }

    private record GcSnapshot(String name, long collections, long timeMillis) {
        @Override
        public String toString() {
            return "GcSnapshot [], name = %s, collections = %d, timeMillis = %d".formatted(name, collections,
                    timeMillis);
        }
    }

    private record Result(long allocatedBytes, long objects, int retainedObjects, long elapsedNanos) {
    }

    private record Config(int warmupSeconds, int measureSeconds, int objectBytes,
            int survivorPercent, int liveSetMiB, int batchSize) {

        private static Config parse(String[] args) {
            int[] values = { 5, 20, 1024, 10, 256, 1_000 };
            for (String arg : args) {
                String[] pair = arg.split("=", 2);
                if (pair.length != 2 || !pair[0].startsWith("--")) {
                    usage("Invalid argument: " + arg);
                }
                int index = switch (pair[0]) {
                    case "--warmup" -> 0;
                    case "--duration" -> 1;
                    case "--object-bytes" -> 2;
                    case "--survivor-percent" -> 3;
                    case "--live-set-mib" -> 4;
                    case "--batch-size" -> 5;
                    default -> {
                        usage("Unknown option: " + pair[0]);
                        yield -1;
                    }
                };
                try {
                    values[index] = Integer.parseInt(pair[1]);
                } catch (NumberFormatException exception) {
                    usage("Not an integer: " + arg);
                }
            }
            if (Arrays.stream(values).anyMatch(value -> value <= 0)) {
                usage("All values must be positive");
            }
            if (values[3] > 100) {
                usage("--survivor-percent must be between 1 and 100");
            }
            return new Config(values[0], values[1], values[2], values[3], values[4], values[5]);
        }

        private static void usage(String message) {
            throw new IllegalArgumentException(message + System.lineSeparator()
                    + "Options: --warmup=5 --duration=20 --object-bytes=1024 "
                    + "--survivor-percent=10 --live-set-mib=256 --batch-size=1000");
        }
    }
}
