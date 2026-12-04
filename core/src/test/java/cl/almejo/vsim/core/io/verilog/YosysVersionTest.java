package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class YosysVersionTest {

    @Test
    void theVersionIsReadFromTheFirstLineOfDashV() {
        assertThat(YosysVersion.parse("Yosys 0.71 (git sha1 b4c586fd3, Release, Clang 22.1.0)"))
                .contains(new YosysVersion(0, 71));
        assertThat(YosysVersion.parse("Yosys 0.38+92 (git sha1 abc, gcc 12)")).contains(new YosysVersion(0, 38));
        assertThat(YosysVersion.parse("Yosys 1.2")).contains(new YosysVersion(1, 2));
    }

    @Test
    void aLineThatIsNotAVersionGivesNothing() {
        assertThat(YosysVersion.parse("")).isEmpty();
        assertThat(YosysVersion.parse("docker: Error response from daemon")).isEmpty();
        assertThat(YosysVersion.parse("Yosys dev (git sha1 abc)")).isEmpty();
    }

    @Test
    void versionsAreComparedByMajorThenMinorNotAsText() {
        assertThat(new YosysVersion(0, 9).isOlderThan(new YosysVersion(0, 67))).isTrue();
        assertThat(new YosysVersion(0, 66).isOlderThan(new YosysVersion(0, 67))).isTrue();
        assertThat(new YosysVersion(0, 67).isOlderThan(new YosysVersion(0, 67))).isFalse();
        assertThat(new YosysVersion(0, 100).isOlderThan(new YosysVersion(0, 67))).isFalse();
        assertThat(new YosysVersion(1, 0).isOlderThan(new YosysVersion(0, 67))).isFalse();
    }

    @Test
    void theMinimumIsTheFirstReleaseThatHasReadSlangAndTheYosysWeTestedPasses() {
        assertThat(YosysVersion.MINIMUM).isEqualTo(new YosysVersion(0, 67));
        assertThat(YosysVersion.MINIMUM).hasToString("0.67");
        assertThat(new YosysVersion(0, 71).isOlderThan(YosysVersion.MINIMUM)).isFalse();
    }
}
