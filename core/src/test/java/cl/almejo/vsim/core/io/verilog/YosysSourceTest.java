package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class YosysSourceTest {

    @Test
    void aPlaceIsFileAndLine() {
        assertThat(YosysSource.line("buses.v:10.19-10.30")).isEqualTo("buses.v:10");
        assertThat(YosysSource.line("a.v:3.1-4.2|b.v:7.1-7.9")).isEqualTo("a.v:3");
        assertThat(YosysSource.line("sin-lugar")).isEqualTo("sin-lugar");
        assertThat(YosysSource.line("detector-101.v:12")).isEqualTo("detector-101.v:12");
    }

    @Test
    void everyPlaceNamesItsFile() {
        assertThat(YosysSource.files("a.v:3.1-4.2|b.v:7.1-7.9|a.v:9.1-9.2")).containsExactly("a.v", "b.v", "a.v");
        assertThat(YosysSource.files("un módulo.v:1.1-1.2")).containsExactly("un módulo.v");
        assertThat(YosysSource.files("sin-lugar")).containsExactly("sin-lugar");
        assertThat(YosysSource.files(":3.1-3.2")).isEmpty();
    }

    @Test
    void theAttributeIsTheSrcOneAndBlankIsNone() {
        assertThat(YosysSource.of(Map.of("src", "a.v:1.1-1.2"))).contains("a.v:1.1-1.2");
        assertThat(YosysSource.of(Map.of("src", " "))).isEmpty();
        assertThat(YosysSource.of(Map.of("keep", "1"))).isEmpty();
    }
}
