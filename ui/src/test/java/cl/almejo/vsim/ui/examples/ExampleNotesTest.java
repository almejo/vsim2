package cl.almejo.vsim.ui.examples;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** The notes on the diagram of a state machine example come in the language of the interface. */
class ExampleNotesTest {

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static CircuitDocument opened(String exampleId) throws Exception {
        return BundledExamples.open(exampleId, StandardComponentTypes.registry());
    }

    private static List<MachineNote> notesOf(CircuitDocument document) {
        List<MachineNote> notes = new ArrayList<>();
        for (ComponentDefinition definition : document.definitions()) {
            definition.machine().ifPresent(machine -> notes.addAll(machine.notes()));
        }
        return notes;
    }

    @Test
    void inEnglishTheNotesTakeTheEnglishText() throws Exception {
        Messages.initialize(Locale.ENGLISH);
        CircuitDocument document = opened("detector-de-secuencia");
        List<String> spanish = notesOf(document).stream().map(MachineNote::text).toList();

        ExampleNotes.localize(document, "detector-de-secuencia");

        List<String> english = notesOf(document).stream().map(MachineNote::text).toList();
        assertThat(english).hasSameSizeAs(spanish).doesNotContainAnyElementsOf(spanish);
        assertThat(english).allSatisfy(text -> assertThat(text).startsWith("S0: nothing useful yet"));
    }

    @Test
    void inSpanishTheNotesStayAsTheFileHasThem() throws Exception {
        CircuitDocument document = opened("semaforo");
        List<String> before = notesOf(document).stream().map(MachineNote::text).toList();

        ExampleNotes.localize(document, "semaforo");

        assertThat(notesOf(document).stream().map(MachineNote::text).toList()).isEqualTo(before);
    }

    @Test
    void everyNoteOfEveryStateMachineExampleHasItsTextInBothBundles() throws Exception {
        for (String exampleId : BundledExamples.stateMachineIds()) {
            for (ComponentDefinition definition : opened(exampleId).definitions()) {
                for (MachineNote note : definition.machine().map(machine -> machine.notes()).orElse(List.of())) {
                    String key = ExampleNotes.key(exampleId, definition.id(), note.id());
                    assertThat(Messages.bundle(Messages.SPANISH).containsKey(key)).as("es %s", key).isTrue();
                    assertThat(Messages.bundle(Locale.ENGLISH).containsKey(key)).as("en %s", key).isTrue();
                    assertThat(Messages.bundle(Messages.SPANISH).getString(key)).as(key).isEqualTo(note.text());
                }
            }
        }
    }
}
