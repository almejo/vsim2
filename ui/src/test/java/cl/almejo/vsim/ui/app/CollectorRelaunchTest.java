package cl.almejo.vsim.ui.app;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CollectorRelaunchTest {

    private static final String JAVA = "/opt/java/bin/java";
    private static final String JAR = "/home/someone/vsim2.jar";

    private static CollectorRelaunch.Start plainJar(List<String> jvmOptions) {
        return new CollectorRelaunch.Start(JAVA, jvmOptions, JAR, "", "", List.of("a.vsim", "b c.vsim"));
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
                new CollectorRelaunch.Start(JAVA, List.of(), JAR, "true", "", List.of()))).isEmpty();
    }

    @Test
    void theSwitchTurnsItOff() {
        assertThat(CollectorRelaunch.command(
                new CollectorRelaunch.Start(JAVA, List.of(), JAR, "", "false", List.of()))).isEmpty();
        assertThat(CollectorRelaunch.command(
                new CollectorRelaunch.Start(JAVA, List.of(), JAR, "", "FALSE", List.of()))).isEmpty();
    }

    @Test
    void onlyAStartFromOneJarRelaunches() {
        String classes = "/work/ui/build/classes/java/main" + File.pathSeparator + "/work/libs/flatlaf.jar";
        assertThat(CollectorRelaunch.command(
                new CollectorRelaunch.Start(JAVA, List.of(), classes, "", "", List.of()))).isEmpty();
        assertThat(CollectorRelaunch.command(
                new CollectorRelaunch.Start(JAVA, List.of(), "/work/ui/build/classes/java/main", "", "", List.of())))
                .isEmpty();
    }
}
