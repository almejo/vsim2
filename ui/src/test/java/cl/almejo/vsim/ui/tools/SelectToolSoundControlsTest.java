package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A click on the «Sonido Game Boy»'s speaker or a step of its volume bar changes only what is heard, as one edit
 * (so one undo step); a click on the rest of the face selects, as on any part.
 */
class SelectToolSoundControlsTest {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    /** The face's content block is 300 by 232 centred in the 400 by 256 body: its corner. */
    private static final double LEFT = 50;
    private static final double TOP = 12;

    private final TestToolContext context = TestToolContext.withNewDocument();
    private final SelectTool tool = new SelectTool();

    @AfterEach
    void close() {
        context.close();
    }

    private Map<String, Object> parameters(Component part) {
        return context.openDocument().document().component(part.id()).orElseThrow().parameters();
    }

    private void clickFace(double faceX, double faceY) {
        context.click(tool, (LEFT + faceX) / UNIT, (TOP + faceY) / UNIT);
    }

    @Test
    void theSpeakerSilencesThePartAndAnotherClickLetsItSoundAgain() {
        Component part = place(context.openDocument(), StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());

        clickFace(185, 28);
        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.MUTED, true);
        clickFace(185, 28);

        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.MUTED, false);
    }

    @Test
    void aStepOfTheBarSetsTheVolumeAndUndoGivesItBack() {
        Component part = place(context.openDocument(), StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());

        clickFace(200 + 3 * 11 + 4, 28);

        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.VOLUME, 57);
        context.openDocument().history().undo();
        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.VOLUME, 100);
    }

    @Test
    void aClickOnTheRestOfTheFaceChangesNothing() {
        Component part = place(context.openDocument(), StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());

        clickFace(60, 100);

        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.MUTED, false)
                .containsEntry(GameBoySoundTypes.VOLUME, 100);
    }

    @Test
    void theSwitchUnderTheScopesTurnsContinuousSoundOffAsOneUndoStep() {
        Component part = place(context.openDocument(), StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());

        clickFace(240, 219);
        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.CONTINUOUS, false);
        context.openDocument().history().undo();

        assertThat(parameters(part)).doesNotContainEntry(GameBoySoundTypes.CONTINUOUS, false);
    }
}
