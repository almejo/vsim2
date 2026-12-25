package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.CpuButtonsFace;
import cl.almejo.vsim.ui.paint.CpuButtonsPainter;
import cl.almejo.vsim.ui.paint.GameBoySoundFace;
import cl.almejo.vsim.ui.paint.SoundControlsPainter;
import cl.almejo.vsim.ui.paint.TestCpuPart;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A part that no code names, with the CPU buttons and the listening controls on one face, works both by its painter
 * alone (a whole console's chip is such a part).
 */
class SelectToolSoundingCpuTest {

    private static final String TYPE = "test-sounding-cpu";
    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    /** Where its painter says the speaker is, under the buttons of {@link TestCpuPart#ROW}. */
    private static final Rectangle2D SPEAKER = new Rectangle2D.Double(20, 50, 20, 10);

    private final TestToolContext context = new TestToolContext(OpenDocument.createEmpty(types()));
    private final SelectTool tool = new SelectTool();

    SelectToolSoundingCpuTest() {
        context.painters.register(TYPE, new Painter());
    }

    @AfterEach
    void close() {
        context.close();
    }

    private static ComponentTypeRegistry types() {
        ComponentTypeRegistry types = StandardComponentTypes.registry();
        types.register(new ComponentType(TYPE, ComponentCategory.DEBUG, new GridSize(18, 8),
                List.of(PinSpec.input("clk", 0, 6)),
                List.of(CpuButtonsParameter.SHOW_BUTTONS, ParameterSpec.bool(GameBoySoundTypes.MUTED, false)),
                parameters -> new Silent()));
        return types;
    }

    private Object muted(Component part) {
        return context.openDocument().document().component(part.id()).orElseThrow().parameters()
                .get(GameBoySoundTypes.MUTED);
    }

    @Test
    void itsSpeakerSilencesItAsOneUndoStep() {
        Component part = place(context.openDocument(), TYPE, 0, 0, Map.of());

        context.click(tool, SPEAKER.getCenterX() / UNIT, SPEAKER.getCenterY() / UNIT);
        assertThat(muted(part)).isEqualTo(true);
        context.openDocument().history().undo();

        assertThat(muted(part)).isNotEqualTo(true);
    }

    @Test
    void itsButtonsStillWork() {
        Component part = place(context.openDocument(), TYPE, 0, 0, Map.of());

        context.click(tool, TestCpuPart.centreX(CpuButtonsFace.Control.PAUSE) / UNIT,
                TestCpuPart.ROW.getCenterY() / UNIT);

        assertThat(context.cpuPresses).containsExactly(CpuButtonsFace.Control.PAUSE);
        assertThat(muted(part)).isNotEqualTo(true);
    }

    /** Says where the buttons and the speaker are; draws nothing. */
    private static final class Painter implements CpuButtonsPainter, SoundControlsPainter {

        @Override
        public Optional<Rectangle2D> buttonsRow(ComponentType type, Map<String, Object> parameters, double faceWidth,
                                                double faceHeight) {
            return Optional.of(TestCpuPart.ROW);
        }

        @Override
        public boolean stopped(VisibleState state) {
            return false;
        }

        @Override
        public Optional<GameBoySoundFace.Control> soundControlAt(ComponentType type, Map<String, Object> parameters,
                                                                 Orientation orientation, Point2D bodyPixels) {
            return SPEAKER.contains(bodyPixels) ? Optional.of(GameBoySoundFace.Control.SPEAKER) : Optional.empty();
        }

        @Override
        public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters,
                          VisibleState state, ColorScheme scheme, CpuButtonsFace.Look look) {
            // the drawing is not what these tests look at
        }
    }

    private static final class Silent implements Behavior {

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
            // it only has to be there
        }
    }
}
