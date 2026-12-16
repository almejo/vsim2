package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YosysScriptsTest {

    @Test
    void blocksScriptKeepsMachinesAndWordLevelCells() {
        assertThat(YosysScripts.circuit(VerilogLevel.BLOCKS, List.of("a.v"), "top")).isEqualTo(
                "read_verilog -sv \"a.v\"; hierarchy -check -top top; proc; flatten; "
                        + "opt -nosdff -nodffe; fsm -expand -norecode -nomap; opt -nosdff -nodffe; pmuxtree; "
                        + "wreduce; opt_clean; write_json out.json");
    }

    @Test
    void basicGatesScriptSynthesisesToAndOrXor() {
        assertThat(YosysScripts.circuit(VerilogLevel.BASIC_GATES, List.of("a.v"), "top")).isEqualTo(
                "read_verilog -sv \"a.v\"; hierarchy -check -top top; proc; flatten; "
                        + "synth -flatten -top top; abc -g AND,OR,XOR; "
                        + "dfflegalize -cell $_DFF_P_ 01 -cell $_DFF_PP0_ 01 -cell $_DLATCH_P_ 01; "
                        + "abc -g AND,OR,XOR; opt_clean; "
                        + "write_json out.json");
    }

    @Test
    void systemVerilogFilesGoThroughSlangWithOneThread() {
        assertThat(YosysScripts.modules(List.of("a.sv"))).isEqualTo(
                "read_slang --threads 1 a.sv; proc; write_json out.json; hierarchy -auto-top; write_json top.json");
        assertThat(YosysScripts.circuit(VerilogLevel.BLOCKS, List.of("B.SV", "c.v"), "top"))
                .startsWith("read_verilog -sv \"c.v\"; read_slang --threads 1 B.SV; hierarchy -check -top top;");
    }

    @Test
    void slangCannotTakeASpaceInAName() {
        assertThatThrownBy(() -> YosysScripts.modules(List.of("mi archivo.sv")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mi archivo.sv");
        assertThat(YosysScripts.modules(List.of("diseño.sv"))).contains("read_slang --threads 1 diseño.sv;");
    }

    @Test
    void fileNamesAreQuotedAndSeparatedBySpaces() {
        assertThat(YosysScripts.modules(List.of("mi archivo.v", "otro.v"))).isEqualTo(
                "read_verilog -sv \"mi archivo.v\" \"otro.v\"; proc; write_json out.json; hierarchy -auto-top; "
                + "write_json top.json");
    }

    @Test
    void theNameASourceIsCopiedUnderFollowsTheRuleOfItsFrontend() {
        assertThat(YosysScripts.safeName("mi \"archivo\"; x.sv")).isEqualTo("mi__archivo___x.sv");
        assertThat(YosysScripts.safeName("MI ARCHIVO.SV")).isEqualTo("MI_ARCHIVO.SV");
        assertThat(YosysScripts.safeName("mi archivo ñ.v")).isEqualTo("mi archivo ñ.v");
        assertThat(YosysScripts.safeName("a\"b.v")).isEqualTo("a_b.v");
    }

    @Test
    void everySafeNameIsAcceptedByTheScript() {
        List.of("a b.sv", "a'b.sv", "a;b.sv", "a\"b.sv", "tab\t.sv").forEach(name ->
                assertThat(YosysScripts.modules(List.of(YosysScripts.safeName(name)))).contains("read_slang"));
    }

    @Test
    void theClassicReaderTakesTheSystemVerilogFilesToo() {
        assertThat(YosysScripts.modules(List.of("a.sv"), YosysScripts.Reader.CLASSIC)).isEqualTo(
                "read_verilog -sv \"a.sv\"; proc; write_json out.json; hierarchy -auto-top; write_json top.json");
        assertThat(YosysScripts.circuit(VerilogLevel.BLOCKS, List.of("B.SV", "c.v"), "top",
                YosysScripts.Reader.CLASSIC))
                .startsWith("read_verilog -sv \"B.SV\" \"c.v\"; hierarchy -check -top top;");
    }

    @Test
    void theDefaultReaderIsSlang() {
        assertThat(YosysScripts.modules(List.of("a.sv"))).isEqualTo(
                YosysScripts.modules(List.of("a.sv"), YosysScripts.Reader.SLANG));
        assertThat(YosysScripts.circuit(VerilogLevel.BASIC_GATES, List.of("a.sv"), "t")).isEqualTo(
                YosysScripts.circuit(VerilogLevel.BASIC_GATES, List.of("a.sv"), "t", YosysScripts.Reader.SLANG));
    }

    @Test
    void onlySystemVerilogFilesCanBeReadAgain() {
        assertThat(YosysScripts.hasSystemVerilog(List.of("a.v", "b.SV"))).isTrue();
        assertThat(YosysScripts.hasSystemVerilog(List.of("a.v", "b.vh"))).isFalse();
    }

    @Test
    void theClassicReaderAcceptsANameSlangCannotRead() {
        assertThat(YosysScripts.modules(List.of("mi archivo.sv"), YosysScripts.Reader.CLASSIC))
                .startsWith("read_verilog -sv \"mi archivo.sv\"; proc;");
    }
}
