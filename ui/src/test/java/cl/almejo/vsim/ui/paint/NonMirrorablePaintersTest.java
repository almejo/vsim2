package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.Orientation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Terminal, Teclado, UART, time diagram, 7 segments, LED matrix and game pad are never mirrored (the mirror action
 * is disabled for them and every route normalizes them to unmirrored), so their texts are checked only in the four
 * unmirrored orientations: a mirrored screen has no meaning and their painters do no mirror work. Painting one
 * mirrored anyway (a hand-edited file that a route missed) must not crash.
 */
class NonMirrorablePaintersTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final List<String> TYPES = List.of(StandardComponentTypes.TERMINAL,
            StandardComponentTypes.KEYBOARD, StandardComponentTypes.UART_16550, StandardComponentTypes.TIME_DIAGRAM,
            StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY_DOUBLE,
            StandardComponentTypes.LED_MATRIX, StandardComponentTypes.PIXEL_SCREEN,
            StandardComponentTypes.GAME_PAD, StandardComponentTypes.GAME_BOY_CORE,
            StandardComponentTypes.GAME_BOY_SYSTEM, StandardComponentTypes.GAME_BOY_SOUND,
            StandardComponentTypes.DMG_CPU, StandardComponentTypes.CPU_6502);

    private static ComponentType standard(String typeId) {
        return StandardComponentTypes.registry().require(typeId);
    }

    private static List<Orientation> unmirrored() {
        return Orientation.all().stream().filter(orientation -> !orientation.mirrored()).toList();
    }

    @Test
    void noTextIsMirroredInTheFourUnmirroredOrientations() {
        for (String typeId : TYPES) {
            assertThat(MirroredPainting.assertTextsReadableIn(PAINTERS, standard(typeId), Map.of(),
                    VisibleState.NONE, unmirrored())).as(typeId).isNotNegative();
        }
    }

    @Test
    void paintingOneMirroredAnywayDoesNotCrash() {
        for (String typeId : TYPES) {
            for (Orientation orientation : Orientation.all()) {
                assertThatCode(() -> MirroredPainting.painted(PAINTERS, standard(typeId), Map.of(),
                        VisibleState.NONE, orientation)).as("%s in %s", typeId, orientation)
                        .doesNotThrowAnyException();
            }
        }
    }
}
