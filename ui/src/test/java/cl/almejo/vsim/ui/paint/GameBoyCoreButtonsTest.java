package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The CPU buttons on the «Núcleo Game Boy (SM83)»: wide, compact, turned and turned compact (spec §4). */
class GameBoyCoreButtonsTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType FULL = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_CORE);
    private static final ComponentType COMPACT = FULL.specializedFor(Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false));
    private static final Map<String, Object> ON = Map.of();
    private static final Map<String, Object> COMPACT_ON = Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false);
    private static final Map<String, Object> OFF = Map.of(CpuButtonsParameter.NAME, false);

    private record Form(String name, ComponentType type, Map<String, Object> parameters) {
    }

    private static final List<Form> FORMS = List.of(new Form("full", FULL, ON),
            new Form("compact", COMPACT, COMPACT_ON));

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static GameBoyCoreState running() {
        return GameBoyCoreSamples.after(12, GameBoyCoreSamples.MOCKUP_PROGRAM);
    }

    /** Every note the panel can carry, and the released bus mark. */
    private static GameBoyCoreState everything() {
        GameBoyCoreState lost = GameBoyCoreSamples.withDmaWarnings(running(), 0xC000);
        return new GameBoyCoreState(lost.state(), lost.changed(), lost.next(), true, true, true, true, true);
    }

    private static List<GlyphRecordingGraphics.GlyphRun> painted(Form form, GameBoyCoreState state,
                                                                 Orientation orientation) {
        return MirroredPainting.painted(PAINTERS, form.type(), form.parameters(), state, orientation).glyphRuns();
    }

    private static CpuButtonsPainter painter() {
        return (CpuButtonsPainter) PAINTERS.painterFor(StandardComponentTypes.GAME_BOY_CORE);
    }

    /** The face as the part is placed: a part that cannot be mirrored stays unmirrored. */
    private static UprightFace faceOf(Form form, Orientation orientation) {
        return UprightFace.of(form.type(), form.type().newComponent(new ElementId("buttons-check"),
                new GridPoint(0, 0), orientation, form.parameters(), "").orientation());
    }

    private static Optional<Rectangle2D> rowOf(Form form, Orientation orientation) {
        UprightFace face = faceOf(form, orientation);
        return painter().buttonsRow(form.type(), form.parameters(), face.width(), face.height());
    }

    /** The row on the image {@link MirroredPainting} paints in. */
    private static Rectangle2D placedRow(Form form, Orientation orientation) {
        Rectangle2D inBody = faceOf(form, orientation).faceToBody()
                .createTransformedShape(rowOf(form, orientation).orElseThrow()).getBounds2D();
        Point2D first = MirroredPainting.placedPoint(form.type(), form.parameters(), orientation, inBody.getX(),
                inBody.getY());
        Point2D last = MirroredPainting.placedPoint(form.type(), form.parameters(), orientation, inBody.getMaxX(),
                inBody.getMaxY());
        Rectangle2D placed = new Rectangle2D.Double();
        placed.setFrameFromDiagonal(first, last);
        return placed;
    }

    private static List<String> problems(Form form, GameBoyCoreState state, Orientation orientation) {
        List<GlyphRecordingGraphics.GlyphRun> runs = painted(form, state, orientation);
        Rectangle2D row = placedRow(form, orientation);
        Rectangle2D body = MirroredPainting.placedBox(form.type(), form.parameters(), orientation);
        List<String> found = new ArrayList<>();
        if (!body.contains(row)) {
            found.add("the buttons %s leave the body %s".formatted(row, body));
        }
        for (int first = 0; first < runs.size(); first++) {
            Rectangle2D box = runs.get(first).screenBounds();
            if (box.intersects(row)) {
                found.add("«%s» %s under the buttons %s".formatted(runs.get(first).text(), box, row));
            }
            if (!body.contains(box)) {
                found.add("«%s» outside the body".formatted(runs.get(first).text()));
            }
            for (int second = first + 1; second < runs.size(); second++) {
                if (box.intersects(runs.get(second).screenBounds())) {
                    found.add("«%s» over «%s»".formatted(runs.get(first).text(), runs.get(second).text()));
                }
            }
        }
        return found;
    }

    @Test
    void nothingOverlapsInAnyFormTurnAndLanguageWithEveryNoteAndTheDmaMark() {
        List<GameBoyCoreState> states = List.of(running(), everything(), GameBoyCoreSamples.stopped(),
                GameBoyCoreSamples.released(running()));
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            for (Form form : FORMS) {
                for (Orientation orientation : Orientation.all()) {
                    for (int state = 0; state < states.size(); state++) {
                        assertThat(problems(form, states.get(state), orientation))
                                .as("%s, state %d, %s, %s", form.name(), state, orientation, locale).isEmpty();
                    }
                }
            }
        }
    }

    @Test
    void theWideRowIsBesideTheTitleAndTheTurnedOneHasItsOwnRow() {
        for (Form form : FORMS) {
            Rectangle2D wide = rowOf(form, Orientation.UPRIGHT).orElseThrow();
            Rectangle2D turned = rowOf(form, new Orientation(Rotation.R90, false)).orElseThrow();

            assertThat(wide.getWidth()).isEqualTo(236);
            assertThat(wide.getHeight()).isEqualTo(20);
            assertThat(wide.getMaxY()).isLessThan(GameBoyCoreFace.INSTRUCTION_TOP + 1);
            assertThat(turned.getHeight()).isEqualTo(18);
        }
    }

    @Test
    void theButtonsAreFoundForTheFourTurns() {
        for (Form form : FORMS) {
            for (Rotation rotation : Rotation.values()) {
                Orientation orientation = new Orientation(rotation, false);
                Rectangle2D row = rowOf(form, orientation).orElseThrow();
                for (Control control : Control.values()) {
                    Rectangle2D box = CpuButtonsFace.boxOf(row, control);
                    Point2D body = faceOf(form, orientation).faceToBody().transform(
                            new Point2D.Double(box.getCenterX(), box.getCenterY()), null);

                    assertThat(painter().controlAt(form.type(), form.parameters(), orientation, body, 1))
                            .as("%s %s %s", form.name(), control, rotation).contains(control);
                }
            }
        }
    }

    @Test
    void theUprightButtonsAreAtTheRightOfTheTitleRow() {
        // the row runs from x = 192 to 428, 3 to 23 down
        assertThat(painter().controlAt(FULL, ON, Orientation.UPRIGHT, new Point2D.Double(200, 13), 1))
                .contains(Control.BACK);
        assertThat(painter().controlAt(FULL, ON, Orientation.UPRIGHT, new Point2D.Double(420, 13), 1))
                .contains(Control.NEXT);
        assertThat(painter().controlAt(FULL, ON, Orientation.UPRIGHT, new Point2D.Double(180, 13), 1)).isEmpty();
    }

    @Test
    void withTheButtonsShownTheReleasedBusMarkMovesToTheInstructionStrip() {
        GameBoyCoreState released = GameBoyCoreSamples.released(running());
        Form full = FORMS.get(0);

        Rectangle2D mark = painted(full, released, Orientation.UPRIGHT).stream()
                .filter(run -> run.text().equals("bus suelto: DMA")).findFirst().orElseThrow().screenBounds();
        Rectangle2D title = painted(full, released, Orientation.UPRIGHT).stream()
                .filter(run -> run.text().equals("INSTRUCCIÓN")).findFirst().orElseThrow().screenBounds();

        assertThat(mark.getCenterY()).isCloseTo(title.getCenterY(), org.assertj.core.api.Assertions.within(2.0));
    }

    @Test
    void withoutMostrarBotonesThereAreNoButtonsAndTheTitleIsCentredAsBefore() {
        Form off = new Form("off", FULL, OFF);

        assertThat(rowOf(off, Orientation.UPRIGHT)).isEmpty();
        assertThat(painter().controlAt(FULL, OFF, Orientation.UPRIGHT, new Point2D.Double(420, 13), 1)).isEmpty();
        Rectangle2D title = painted(off, running(), Orientation.UPRIGHT).stream()
                .filter(run -> run.text().equals("Núcleo Game Boy (SM83)")).findFirst().orElseThrow()
                .screenBounds();
        Rectangle2D body = MirroredPainting.placedBox(FULL, OFF, Orientation.UPRIGHT);
        assertThat(title.getCenterX()).isCloseTo(body.getCenterX(), org.assertj.core.api.Assertions.within(1.0));
        Rectangle2D mark = painted(off, GameBoyCoreSamples.released(running()), Orientation.UPRIGHT).stream()
                .filter(run -> run.text().equals("bus suelto: DMA")).findFirst().orElseThrow().screenBounds();
        assertThat(mark.getCenterY()).isCloseTo(title.getCenterY(), org.assertj.core.api.Assertions.within(2.0));
    }

    @Test
    void onlyAStoppedCoreSaysItIsStopped() {
        assertThat(painter().stopped(GameBoyCoreSamples.stopped())).isTrue();
        assertThat(painter().stopped(running())).isFalse();
        assertThat(painter().stopped(everything())).as("warnings do not stop it").isFalse();
    }
}
