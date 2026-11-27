package cl.almejo.vsim.ui.examples;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Optional;

/**
 * The notes on the diagram of a state machine example in the language of the interface. The example files are
 * written in Spanish; the text of each note also lives in the bundles, under
 * {@code example.<example>.<definition>.note.<note>}, and a note that has its key reads from it (a test checks that
 * every note of every state machine example has it in both bundles). Like the example's name, this is not a user
 * edit: it is done to the fresh document before a window shows it.
 */
final class ExampleNotes {

    private ExampleNotes() {
    }

    /** The bundle key of the text of note {@code noteId} of the machine {@code definitionId} of {@code exampleId}. */
    static String key(String exampleId, String definitionId, String noteId) {
        return "example." + exampleId + "." + definitionId + ".note." + noteId;
    }

    /** Puts the interface language's text on every note of {@code document}'s machines that has one. */
    static void localize(CircuitDocument document, String exampleId) {
        for (ComponentDefinition definition : document.definitions()) {
            Optional<StateMachine> machine = definition.machine();
            if (machine.isPresent()) {
                StateMachine localized = machine.get().withNotes(machine.get().notes().stream()
                        .map(note -> localized(note, exampleId, definition.id())).toList());
                document.putDefinition(definition.withMachine(localized));
            }
        }
    }

    private static MachineNote localized(MachineNote note, String exampleId, String definitionId) {
        return Messages.find(key(exampleId, definitionId, note.id())).map(note::withText).orElse(note);
    }
}
