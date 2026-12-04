package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

class YosysLogTest {

    @Test
    void anErrorWithFileAndLineGivesBoth() {
        assertThat(YosysLog.errors("con-error.v:5: ERROR: syntax error, unexpected ';'\n")).containsExactly(
                new YosysMessage(Optional.of("con-error.v"), OptionalInt.of(5), "syntax error, unexpected ';'"));
    }

    @Test
    void anErrorWithoutAPlaceHasNeither() {
        assertThat(YosysLog.errors("ERROR: Design elaboration failed; see full log for details")).containsExactly(
                new YosysMessage(Optional.empty(), OptionalInt.empty(), "Design elaboration failed; see full log for details"));
    }

    @Test
    void theFileAfterErrorIsFoundToo() {
        assertThat(YosysLog.errors("ERROR: detector.v:7: Something odd `\\foo'.")).containsExactly(
                new YosysMessage(Optional.of("detector.v"), OptionalInt.of(7), "Something odd `\\foo'."));
    }

    @Test
    void aModuleSlangDoesNotKnowIsAMissingModuleWithItsPlace() {
        String log = "factorial.sv:17: ERROR: unknown module 'serial_multiplier'\n"
                + "ERROR: Design elaboration failed; see full log for details\n";

        assertThat(YosysLog.errors(log)).containsExactly(
                YosysMessage.missingModule(Optional.of("factorial.sv"), OptionalInt.of(17), "serial_multiplier"));
    }

    @Test
    void theClassicReadersWordingIsAMissingModuleToo() {
        String log = "ERROR: Module `\\serial_multiplier' referenced in module `\\factorial' in cell `\\mul' "
                + "is not part of the design.\n";

        assertThat(YosysLog.errors(log)).containsExactly(
                YosysMessage.missingModule(Optional.empty(), OptionalInt.empty(), "serial_multiplier"));
        assertThat(YosysLog.errors("ERROR: detector.v:7: Unknown module `\\foo'.")).containsExactly(
                YosysMessage.missingModule(Optional.of("detector.v"), OptionalInt.of(7), "foo"));
    }

    @Test
    void slangsSummaryLineIsDroppedWhenOtherErrorsExistAndKeptWhenItIsAlone() {
        String summary = "ERROR: Design elaboration failed; see full log for details\n";

        assertThat(YosysLog.errors("a.sv:1: ERROR: expected expression\n" + summary)).hasSize(1);
        assertThat(YosysLog.errors(summary)).hasSize(1);
        assertThat(YosysLog.slangRejected("a.sv:1: ERROR: expected expression\n" + summary)).isTrue();
    }

    @Test
    void aWasmCrashIsRecognisedByItsSignatureAndAnOrdinaryErrorIsNot() {
        String crash = "wasmtime._trap.Trap: error while executing at wasm backtrace:\n"
                + "   14: 0x101d469 - yosys.wasm!slang_frontend::Switch::lower(slang_frontend::NetlistContext&)\n"
                + "note: using the `WASMTIME_BACKTRACE_DETAILS=1` environment variable may show more debugging "
                + "information\n\nCaused by:\n    wasm trap: call stack exhausted\n";

        assertThat(YosysLog.crashed(crash)).isTrue();
        assertThat(YosysLog.crashed("Traceback (most recent call last):\n  File \"x\"\n")).isTrue();
        assertThat(YosysLog.crashed("a.v:5: ERROR: syntax error\n")).isFalse();
        assertThat(YosysLog.crashed("")).isFalse();
    }

    @Test
    void aFileNameWithSpacesAndAccentsKeepsItsWholeName() {
        assertThat(YosysLog.errors("mi módulo.sv:12: ERROR: expected expression")).containsExactly(
                new YosysMessage(Optional.of("mi módulo.sv"), OptionalInt.of(12), "expected expression"));
    }

    @Test
    void aColumnRangeAfterTheLineIsDropped() {
        assertThat(YosysLog.errors("a.v:3.5-3.9: ERROR: oops").get(0).line()).hasValue(3);
    }

    @Test
    void warningsAreReadLikeErrorsAndTheTwoAreNotMixed() {
        String log = "Warning: Replacing memory \\m with list of registers.\n"
                + "a.v:9: Warning: Identifier `\\x' is implicitly declared.\n"
                + "ERROR: nope\n";

        assertThat(YosysLog.warnings(log)).containsExactly(
                new YosysMessage(Optional.empty(), OptionalInt.empty(), "Replacing memory \\m with list of registers."),
                new YosysMessage(Optional.of("a.v"), OptionalInt.of(9), "Identifier `\\x' is implicitly declared."));
        assertThat(YosysLog.errors(log)).hasSize(1);
    }

    @Test
    void textWithoutProblemsGivesNothing() {
        assertThat(YosysLog.errors("Yosys 0.71\n\nall fine\n")).isEmpty();
        assertThat(YosysLog.warnings("")).isEmpty();
        assertThat(YosysLog.errors(List.of("a", "b").toString())).isEmpty();
    }

    @Test
    void slangsRefusalIsRecognisedByItsElaborationLine() {
        String log = "f.sv:14: ERROR: reading net state during design initialization unsupported\n"
                + "ERROR: Design elaboration failed; see full log for details\n";

        assertThat(YosysLog.slangRejected(log)).isTrue();
    }

    @Test
    void otherErrorsAreNotSlangs() {
        assertThat(YosysLog.slangRejected("f.v:5: ERROR: syntax error, unexpected ';'\n")).isFalse();
        assertThat(YosysLog.slangRejected("ERROR: Module `\\top' not found!\n")).isFalse();
        assertThat(YosysLog.slangRejected("")).isFalse();
        assertThat(YosysLog.slangRejected("Design elaboration failed (a comment, not an error line)\n")).isFalse();
    }

    @Test
    void aYosysWithoutTheSlangCommandIsASlangRefusalToo() {
        String unknown = "ERROR: No such command: read_slang (type 'help' for a command overview)\n";

        assertThat(YosysLog.slangRejected(unknown)).isTrue();
        assertThat(YosysLog.slangRejected("ERROR: No such command: read_verilogx (type 'help')\n")).isFalse();
    }
}
