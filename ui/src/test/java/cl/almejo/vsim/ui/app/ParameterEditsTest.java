package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** One parameter of a part set from a control: one undo step, and none when the part already has the value. */
class ParameterEditsTest {

    private OpenDocument openDocument;
    private Component sound;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        sound = openDocument.registry().require(StandardComponentTypes.GAME_BOY_SOUND).newComponent(
                openDocument.document().newComponentId(), new GridPoint(0, 0), Rotation.R0, Map.of(), "")
                .withParameters(Map.of());
        openDocument.execute(new AddElementsCommand(List.of(sound)));
        openDocument.history().clear();
    }

    @AfterEach
    void close() {
        openDocument.close();
    }

    @Test
    void settingTheDefaultOfAParameterThePartDoesNotStoreIsNoUndoStep() {
        ParameterEdits.set(openDocument, sound, GameBoySoundTypes.MUTED, false);

        assertThat(openDocument.history().canUndo()).isFalse();
    }

    @Test
    void anotherValueIsOneUndoStep() {
        ParameterEdits.set(openDocument, sound, GameBoySoundTypes.MUTED, true);
        ParameterEdits.set(openDocument, sound, GameBoySoundTypes.MUTED, true);

        assertThat(openDocument.document().component(sound.id()).orElseThrow().parameters())
                .containsEntry(GameBoySoundTypes.MUTED, true);
        openDocument.history().undo();
        assertThat(openDocument.history().canUndo()).isFalse();
    }
}
