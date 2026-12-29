package cl.almejo.vsim.ui.app;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CollectorRelaunchTest {

    private static final String JAVA = "/opt/java/bin/java";
    private static final String JAR = "/home/someone/vsim2.jar";

    private static CollectorRelaunch.Start plainJar(List<String> jvmOptions) {
        return new CollectorRelaunch.Start(JAVA, jvmOptions, JAR, "", "", "", List.of("a.vsim", "b c.vsim"));
    }

    private static CollectorRelaunch.Start start(String javaCommand, String classPath, String relaunched,
                                                 String switchValue) {
        return new CollectorRelaunch.Start(javaCommand, List.of(), classPath, relaunched, switchValue, "", List.of());
    }

    @Test
    void aPlainJarStartRunsAgainWithTheParallelCollectorItsOptionsAndArguments() {
        assertThat(CollectorRelaunch.command(plainJar(List.of("-Xmx2g", "-Dvsim.language=en"))))
                .contains(List.of(JAVA, "-Xmx2g", "-Dvsim.language=en", "-XX:+UseParallelGC",
                        "-Dvsim.relaunched=true", "-jar", JAR, "a.vsim", "b c.vsim"));
    }

    @Test
    void aCollectorChosenOnPurposeIsKept() {
        assertThat(CollectorRelaunch.command(plainJar(List.of("-XX:+UseParallelGC")))).isEmpty();
        assertThat(CollectorRelaunch.command(plainJar(List.of("-XX:+UseG1GC")))).isEmpty();
        assertThat(CollectorRelaunch.command(plainJar(List.of("-XX:+UseZGC")))).isEmpty();
        assertThat(CollectorRelaunch.command(plainJar(List.of("-XX:-UseG1GC")))).isEmpty();
    }

    @Test
    void aDebuggerOrAgentIsNeverLostToASecondJava() {
        assertThat(CollectorRelaunch.command(plainJar(
                List.of("-agentlib:jdwp=transport=dt_socket,server=y,address=5005")))).isEmpty();
        assertThat(CollectorRelaunch.command(plainJar(List.of("-javaagent:/tmp/agent.jar")))).isEmpty();
        assertThat(CollectorRelaunch.command(plainJar(List.of("-agentpath:/tmp/libagent.so")))).isEmpty();
    }

    @Test
    void theRelaunchedJavaDoesNotRelaunchAgain() {
        assertThat(CollectorRelaunch.command(
                start(JAVA, JAR, "true", ""))).isEmpty();
    }

    @Test
    void theSwitchTurnsItOff() {
        assertThat(CollectorRelaunch.command(
                start(JAVA, JAR, "", "false"))).isEmpty();
        assertThat(CollectorRelaunch.command(
                start(JAVA, JAR, "", "FALSE"))).isEmpty();
    }

    @Test
    void onlyAStartFromOneJarRelaunches() {
        String classes = "/work/ui/build/classes/java/main" + File.pathSeparator + "/work/libs/flatlaf.jar";
        assertThat(CollectorRelaunch.command(
                start(JAVA, classes, "", ""))).isEmpty();
        assertThat(CollectorRelaunch.command(
                start(JAVA, "/work/ui/build/classes/java/main", "", ""))).isEmpty();
    }

    @Test
    void anInstallersLauncherWithoutTheCollectorOptionIsNotRunAsIfItWereJava() {
        assertThat(CollectorRelaunch.command(start("/opt/vsim2/bin/VSim2", JAR, "", ""))).isEmpty();
        assertThat(CollectorRelaunch.command(start("C:\\Program Files\\VSim2\\VSim2.exe", JAR, "", ""))).isEmpty();
        assertThat(CollectorRelaunch.command(start("/opt/vsim2/bin/javascript", JAR, "", ""))).isEmpty();
    }

    @Test
    void aStartFromAnInstallerNeverRelaunchesEvenWithAJavaCommand() {
        assertThat(CollectorRelaunch.command(new CollectorRelaunch.Start(JAVA, List.of(), JAR, "", "",
                "/opt/vsim2/bin/VSim2", List.of()))).isEmpty();
    }

    @Test
    void javaAndJavawRelaunchWithOrWithoutExe() {
        for (String javaCommand : List.of("/usr/bin/java", "/usr/bin/javaw", "C:\\jdk\\bin\\java.exe",
                "C:\\jdk\\bin\\javaw.exe", "C:\\jdk\\bin\\JAVAW.EXE")) {
            assertThat(CollectorRelaunch.command(start(javaCommand, JAR, "", ""))).as(javaCommand).isPresent();
        }
    }

    @Test
    void aStartKeepsItsOwnCopyOfTheOptionsAndArguments() {
        List<String> jvmOptions = new ArrayList<>(List.of("-Xmx2g"));
        List<String> arguments = new ArrayList<>(List.of("a.vsim"));
        CollectorRelaunch.Start start = new CollectorRelaunch.Start(JAVA, jvmOptions, JAR, "", "", "", arguments);
        jvmOptions.add("-XX:+UseG1GC");
        arguments.add("b.vsim");
        assertThat(start.jvmOptions()).containsExactly("-Xmx2g");
        assertThat(start.arguments()).containsExactly("a.vsim");
    }

    @Test
    void theStartReadsTheInstallersPropertySoAnInstallerNeverRelaunches() {
        Map<String, String> properties = Map.of("java.class.path", JAR,
                CollectorRelaunch.APPLICATION_PATH_PROPERTY, "/opt/vsim2/bin/VSim2");
        CollectorRelaunch.Start start = CollectorRelaunch.start(properties::get, JAVA, List.of(), List.of("a.vsim"));
        assertThat(start.applicationPath()).isEqualTo("/opt/vsim2/bin/VSim2");
        assertThat(CollectorRelaunch.command(start)).isEmpty();
    }

    @Test
    void theStartReadsTheOtherPropertiesAndAMissingOneIsEmpty() {
        Map<String, String> properties = Map.of("java.class.path", JAR, CollectorRelaunch.SWITCH_PROPERTY, "false",
                CollectorRelaunch.RELAUNCHED_PROPERTY, "true");
        CollectorRelaunch.Start start = CollectorRelaunch.start(properties::get, JAVA, List.of("-Xmx2g"),
                List.of("a.vsim"));
        assertThat(start).isEqualTo(new CollectorRelaunch.Start(JAVA, List.of("-Xmx2g"), JAR, "true", "false", "",
                List.of("a.vsim")));
    }

    @Test
    void anInterruptedWaitSaysWhyAndEndsWithOne() {
        List<Throwable> warned = new ArrayList<>();
        int exitCode = CollectorRelaunch.exitCodeOf(new InterruptedProcess(),
                (message, exception) -> warned.add(exception));
        boolean interrupted = Thread.interrupted();
        assertThat(exitCode).isEqualTo(1);
        assertThat(warned).singleElement().isInstanceOf(InterruptedException.class);
        assertThat(interrupted).isTrue();
    }

    /** A second Java whose wait is always interrupted. */
    private static final class InterruptedProcess extends Process {

        @Override
        public int waitFor() throws InterruptedException {
            throw new InterruptedException("test");
        }

        @Override
        public OutputStream getOutputStream() {
            return OutputStream.nullOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public int exitValue() {
            return 0;
        }

        @Override
        public void destroy() {
            // Nothing runs.
        }
    }
}
