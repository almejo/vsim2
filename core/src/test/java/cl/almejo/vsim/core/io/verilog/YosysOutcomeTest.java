package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

class YosysOutcomeTest {

    @Test
    void eachWarningIsANoteAtItsPlaceWhenItHasOne() {
        YosysOutcome outcome = new YosysOutcome(Optional.empty(), List.of(), List.of(
                new YosysMessage(Optional.of("a.v"), OptionalInt.of(9), "implicit"),
                new YosysMessage(Optional.empty(), OptionalInt.empty(), "general")), "", new VerilogSources.Read(
                List.of(), List.of()));

        List<ImportNote> notes = outcome.warningNotes("cruce");

        assertThat(notes).hasSize(2);
        assertThat(notes.get(0).where()).contains("a.v:9");
        assertThat(notes.get(0).arguments()).containsExactly("implicit");
        assertThat(notes.get(0).messageKey()).isEqualTo(VerilogNotes.YOSYS_WARNING);
        assertThat(notes.get(0).circuit()).isEqualTo("cruce");
        assertThat(notes.get(1).where()).isEmpty();
    }
}
