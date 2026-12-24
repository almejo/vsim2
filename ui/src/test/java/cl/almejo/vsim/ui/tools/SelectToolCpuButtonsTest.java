package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import cl.almejo.vsim.ui.paint.TestCpuPart;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The buttons on a CPU part's face under the pointer: found by the painter, so a test part that is no SM83 gets them.
 */
class SelectToolCpuButtonsTest {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final double ROW_Y = TestCpuPart.ROW.getCenterY() / UNIT;

    private final TestToolContext context =
            new TestToolContext(OpenDocument.createEmpty(TestCpuPart.types()));
    private final SelectTool tool = new SelectTool();
    private Component part;

    @BeforeEach
    void placeTheCpu() {
        part = place(context.openDocument(), TestCpuPart.TYPE, 0, 0, Map.of());
        context.openDocument().pause();
        awaitSimulation(context.openDocument());
        context.openDocument().history().clear();
    }

    @AfterEach
    void close() {
        context.close();
    }

    private static double buttonX(Control control) {
        return TestCpuPart.centreX(control) / UNIT;
    }

    private void click(Control control) {
        context.click(tool, buttonX(control), ROW_Y);
    }

    private Component now() {
        return context.openDocument().document().component(part.id()).orElseThrow();
    }

    @Test
    void aClickOnAButtonPressesItAndMakesNoEdit() {
        long revision = context.openDocument().document().revision();

        click(Control.PAUSE);
        click(Control.PLAY);
        click(Control.NEXT);

        assertThat(context.cpuPresses).containsExactly(Control.PAUSE, Control.PLAY, Control.NEXT);
        assertThat(context.openDocument().document().revision()).isEqualTo(revision);
        assertThat(context.openDocument().history().canUndo()).isFalse();
    }

    @Test
    void aQuickSecondClickIsAnotherClickAndNeverOpensTheDialog() {
        double x = buttonX(Control.NEXT);
        context.click(tool, x, ROW_Y);
        tool.mousePressed(context, TestToolContext.event(x, ROW_Y, CanvasMouseEvent.PRIMARY, 2, false));
        tool.mouseReleased(context, TestToolContext.event(x, ROW_Y, CanvasMouseEvent.PRIMARY, 2, false));

        assertThat(context.cpuPresses).containsExactly(Control.NEXT, Control.NEXT);
        assertThat(context.configured).isNull();
    }

    @Test
    void shiftAndControlSelectThePartAndPressNothing() {
        context.clickWith(tool, buttonX(Control.PLAY), ROW_Y, true, false);
        assertThat(context.selection.ids()).containsExactly(part.id());
        context.clickWith(tool, buttonX(Control.PLAY), ROW_Y, false, true);

        assertThat(context.cpuPresses).isEmpty();
        assertThat(context.selection.ids()).isEmpty();
    }

    @Test
    void aDragFromAButtonMovesThePart() {
        double x = buttonX(Control.PLAY);

        context.drag(tool, x, ROW_Y, x + 5, ROW_Y + 3);

        assertThat(now().position()).isEqualTo(new GridPoint(5, 3));
        assertThat(context.cpuPresses).isEmpty();
    }

    @Test
    void anOffButtonDoesNothing() {
        click(Control.BACK); // the history is off

        assertThat(context.cpuPresses).isEmpty();
        assertThat(context.configured).isNull();
    }

    @Test
    void backWorksOnceTheHistoryKeepsSomethingEarlier() {
        context.openDocument().setHistory(true, HistoryLimits.of(16 * HistoryLimits.BYTES_PER_MEGABYTE));
        place(context.openDocument(), StandardComponentTypes.CLOCK, 40, 0, Map.of("time-up", 3, "time-down", 2));
        context.openDocument().step(20);
        awaitSimulation(context.openDocument());

        click(Control.BACK);

        assertThat(context.cpuPresses).containsExactly(Control.BACK);
    }

    @Test
    void tooSmallOnScreenTheButtonsSelectThePart() {
        context.viewport.zoomAt(0, 0, 0.3);

        click(Control.PLAY);

        assertThat(context.cpuPresses).isEmpty();
        assertThat(context.selection.ids()).containsExactly(part.id());
    }

    @Test
    void theCursorIsAHandOverAButtonThatWorks() {
        tool.mouseMoved(context, TestToolContext.at(buttonX(Control.PLAY), ROW_Y));
        assertThat(context.lastCursor()).isEqualTo(CanvasCursor.HAND);

        tool.mouseMoved(context, TestToolContext.at(buttonX(Control.BACK), ROW_Y));

        assertThat(context.lastCursor()).isNotEqualTo(CanvasCursor.HAND);
    }

    @Test
    void withTheButtonsHiddenAClickIsOnlyAClickOnThePart() {
        Map<String, Object> parameters = new HashMap<>(part.parameters());
        parameters.put(CpuButtonsParameter.NAME, false);
        context.openDocument().execute(new ChangeParametersCommand(part.id(),
                context.openDocument().registry().typeOf(part), parameters));

        click(Control.PLAY);
        assertThat(context.cpuPresses).isEmpty();
        context.openDocument().history().undo(); // «Mostrar botones» is one undo step

        click(Control.PLAY);
        assertThat(context.cpuPresses).containsExactly(Control.PLAY);
    }
}
