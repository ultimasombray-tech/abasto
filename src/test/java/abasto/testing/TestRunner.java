package abasto.testing;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Finds every compiled class named *Test under a directory, runs each method
 * annotated with {@link Test} on a fresh instance, and exits non-zero on failure.
 */
public final class TestRunner {

    private TestRunner() {
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args.length > 0 ? args[0] : "out-test");
        int passed = 0;
        int failed = 0;
        long t0 = System.nanoTime();
        for (String className : testClasses(root)) {
            Class<?> type = Class.forName(className);
            List<Method> tests = Stream.of(type.getDeclaredMethods())
                    .filter(m -> m.isAnnotationPresent(Test.class))
                    .sorted(Comparator.comparing(Method::getName))
                    .toList();
            for (Method m : tests) {
                String name = type.getSimpleName() + "." + m.getName();
                try {
                    var constructor = type.getDeclaredConstructor();
                    constructor.setAccessible(true);
                    m.setAccessible(true);
                    m.invoke(constructor.newInstance());
                    passed++;
                    System.out.println("  ok    " + name);
                } catch (InvocationTargetException e) {
                    failed++;
                    System.out.println("  FAIL  " + name + "\n        " + e.getCause());
                }
            }
        }
        System.out.printf("%n%d passed, %d failed (%.0f ms)%n", passed, failed, (System.nanoTime() - t0) / 1e6);
        System.exit(failed == 0 && passed > 0 ? 0 : 1);
    }

    private static List<String> testClasses(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.map(p -> root.relativize(p).toString().replace('\\', '/'))
                    .filter(p -> p.endsWith("Test.class") && !p.contains("$"))
                    .map(p -> p.substring(0, p.length() - ".class".length()).replace('/', '.'))
                    .sorted()
                    .toList();
        }
    }
}
