package cl.almejo.vsim.ui.app;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Runs VSim with the parallel garbage collector also when it is opened with a plain {@code java -jar vsim2.jar}.
 * The installers and {@code ./gradlew :ui:run} already pass {@code -XX:+UseParallelGC}; a jar's manifest cannot, so
 * VSim starts a second Java with the same options, the collector and the same arguments, waits for it and ends with
 * its exit code.
 *
 * <p>It only relaunches a plain jar start: never when the classpath is not one jar (an IDE, Gradle), when the start
 * chose a collector itself, when a debugger or agent is attached, when it is already the relaunched Java, or with
 * {@code -Dvsim.relaunch=false}. If the second Java cannot start, VSim goes on in this one.
 */
final class CollectorRelaunch {

    static final String COLLECTOR_OPTION = "-XX:+UseParallelGC";
    static final String RELAUNCHED_PROPERTY = "vsim.relaunched";
    static final String SWITCH_PROPERTY = "vsim.relaunch";

    private static final Logger LOGGER = LoggerFactory.getLogger(CollectorRelaunch.class);

    private CollectorRelaunch() {
    }

    /**
     * What this Java was started with.
     *
     * @param javaCommand  the java executable of this runtime
     * @param jvmOptions   the options before the jar ({@code -D…}, {@code -X…}), as the runtime reports them
     * @param classPath    {@code java.class.path}
     * @param relaunched   {@code vsim.relaunched}, or empty
     * @param switchValue  {@code vsim.relaunch}, or empty
     * @param arguments    the program's own arguments
     */
    record Start(String javaCommand, List<String> jvmOptions, String classPath, String relaunched,
                 String switchValue, List<String> arguments) {
    }

    /** The command of the second Java, or empty when this start must go on as it is. */
    static Optional<List<String>> command(Start start) {
        if (!wantsRelaunch(start)) {
            return Optional.empty();
        }
        List<String> command = new ArrayList<>();
        command.add(start.javaCommand());
        command.addAll(start.jvmOptions());
        command.add(COLLECTOR_OPTION);
        command.add("-D" + RELAUNCHED_PROPERTY + "=true");
        command.add("-jar");
        command.add(start.classPath());
        command.addAll(start.arguments());
        return Optional.of(command);
    }

    private static boolean wantsRelaunch(Start start) {
        return !"true".equals(start.relaunched())
                && !"false".equalsIgnoreCase(start.switchValue())
                && isOneJar(start.classPath())
                && start.jvmOptions().stream().noneMatch(CollectorRelaunch::blocksRelaunch);
    }

    private static boolean isOneJar(String classPath) {
        return classPath.endsWith(".jar") && !classPath.contains(File.pathSeparator);
    }

    /** A collector chosen on purpose, or a debugger or agent that a second Java would lose. */
    private static boolean blocksRelaunch(String option) {
        boolean collector = (option.startsWith("-XX:+Use") || option.startsWith("-XX:-Use")) && option.endsWith("GC");
        return collector || option.startsWith("-agentlib:") || option.startsWith("-agentpath:")
                || option.startsWith("-javaagent:") || option.startsWith("-Xrunjdwp");
    }

    /** This process's own executable (javaw on Windows keeps a double click without a console), else java.home's. */
    private static String javaCommand() {
        return ProcessHandle.current().info().command()
                .orElseGet(() -> Path.of(System.getProperty("java.home"), "bin", "java").toString());
    }

    /**
     * At the very start of {@code main}: when this start needs it, runs the second Java and ends this one with its exit
     * code; otherwise returns and VSim starts here.
     */
    static void relaunchIfNeeded(String[] arguments) {
        Start start = new Start(javaCommand(),
                ManagementFactory.getRuntimeMXBean().getInputArguments(), System.getProperty("java.class.path", ""),
                System.getProperty(RELAUNCHED_PROPERTY, ""), System.getProperty(SWITCH_PROPERTY, ""),
                List.of(arguments));
        Optional<List<String>> command = command(start);
        if (command.isEmpty()) {
            return;
        }
        try {
            Process process = new ProcessBuilder(command.get()).inheritIO().start();
            System.exit(process.waitFor());
        } catch (IOException exception) {
            LOGGER.warn("Cannot start VSim again with the parallel collector; going on with the default one",
                    exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            System.exit(1);
        }
    }
}
