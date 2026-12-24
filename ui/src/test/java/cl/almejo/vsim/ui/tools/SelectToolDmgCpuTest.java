package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.RotateElementsCommand;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.actions.MirrorRules;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ComponentDrawing;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.awt.geom.Rectangle2D;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** The clicks on the «DMG-CPU»'s face: its rows, the listening controls and the CPU buttons, in every turn. */
class SelectToolDmgCpuTest {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final double CONTENT_WIDTH = 340;
    private static final double CONTENT_HEIGHT = 370;
    private static final List<String> BLOCKS = List.of(DmgCpuTypes.BLOCK_CORE, DmgCpuTypes.BLOCK_VIDEO,
            DmgCpuTypes.BLOCK_SOUND, DmgCpuTypes.BLOCK_SYSTEM);

    private final TestToolContext context = TestToolContext.withNewDocument();
    private final SelectTool tool = new SelectTool();

    @AfterEach
    void close() {
        context.close();
    }

    private Component chip(int quarterTurns) {
        Component part = place(context.openDocument(), StandardComponentTypes.DMG_CPU, 0, 0, Map.of());
        for (int turn = 0; turn < quarterTurns; turn++) {
            context.openDocument().execute(new RotateElementsCommand(
                    List.of(part.id()), true, context.openDocument().registry()));
        }
        context.openDocument().history().clear();
        return context.openDocument().document().component(part.id()).orElseThrow();
    }

    private Map<String, Object> parameters(Component part) {
        return context.openDocument().document().component(part.id()).orElseThrow().parameters();
    }

    /** Clicks the point of the content block, whatever the part's turn: the face reads upright, centred on it. */
    private void clickContent(Component part, double contentX, double contentY) {
        Component latest = context.openDocument().document().component(part.id()).orElseThrow();
        ComponentType type = context.openDocument().registry().typeOf(latest);
        Rectangle2D box = ComponentDrawing.documentBounds(type, latest);
        double x = box.getCenterX() - CONTENT_WIDTH / 2 + contentX;
        double y = box.getCenterY() - CONTENT_HEIGHT / 2 + 3 + contentY;
        context.click(tool, x / UNIT, y / UNIT);
    }

    private void clickRow(Component part, int row) {
        clickContent(part, 100, 48 + row * 22 + 10);
    }

    @ParameterizedTest
    @CsvSource({"0", "1", "2", "3"})
    void aClickOnARowOpensItAsOneUndoStepAndOnTheOpenOneDoesNothing(int quarterTurns) {
        Component part = chip(quarterTurns);

        clickRow(part, 0);
        assertThat(context.openDocument().history().canUndo()).isFalse();
        for (int row = 1; row < BLOCKS.size(); row++) {
            clickRow(part, row);
            assertThat(parameters(part)).containsEntry(DmgCpuTypes.OPEN_BLOCK, BLOCKS.get(row));
        }

        context.openDocument().history().undo();
        assertThat(parameters(part)).containsEntry(DmgCpuTypes.OPEN_BLOCK, DmgCpuTypes.BLOCK_SOUND);
    }

    @ParameterizedTest
    @CsvSource({"0", "1", "2", "3"})
    void theSpeakerAndTheStepsOfTheBarChangeWhatIsHeard(int quarterTurns) {
        Component part = chip(quarterTurns);

        clickContent(part, 225, 29);
        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.MUTED, true);
        clickContent(part, 225, 29);
        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.MUTED, false);
        clickContent(part, 244 + 3 * 11, 29);

        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.VOLUME, 57);
    }

    @ParameterizedTest
    @CsvSource({"0", "1", "2", "3"})
    void theContinuousSwitchIsThereOnlyWithTheSoundBlockOpen(int quarterTurns) {
        Component part = chip(quarterTurns);

        clickContent(part, 100, 357);
        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.CONTINUOUS, true);
        clickRow(part, 2);
        clickContent(part, 100, 357);

        assertThat(parameters(part)).containsEntry(GameBoySoundTypes.CONTINUOUS, false);
    }

    @ParameterizedTest
    @CsvSource({"0", "1", "2", "3"})
    void theFourCpuButtonsArePressed(int quarterTurns) {
        Component part = chip(quarterTurns);
        context.openDocument().pause();
        awaitSimulation(context.openDocument());

        for (int button = 1; button < 4; button++) {
            clickContent(part, button * 44 + 20, 30);
        }

        assertThat(context.cpuPresses).containsExactly(Control.PAUSE, Control.PLAY, Control.NEXT);
        assertThat(context.openDocument().history().canUndo()).isFalse();
    }

    /** A clock on the chip's CLK: the core, with nothing to read, runs RST 38 and its SP goes down. */
    private void giveItAClock() {
        context.openDocument().execute(new AddElementsCommand(List.of(StandardComponentTypes.registry()
                .require(StandardComponentTypes.CLOCK).newComponentWithPinOn(new ElementId("clock"),
                        new GridPoint(0, 4), Orientation.UPRIGHT, Map.of("time-up", 1, "time-down", 1), ""))));
    }

    private int stackPointer(Component part) {
        VisibleState.DmgCpuState state = (VisibleState.DmgCpuState) context.openDocument().latestSnapshot()
                .componentState(part.id().value());
        return state.core().state().registers().sp();
    }

    @Test
    void openingARowOrSilencingNeverRestartsAPausedChip() {
        Component part = chip(0);
        giveItAClock();
        context.openDocument().pause();
        awaitSimulation(context.openDocument());
        context.openDocument().step(400);
        awaitSimulation(context.openDocument());
        int stackPointer = stackPointer(part);
        assertThat(stackPointer).isLessThan(0xFFF0);

        clickRow(part, 1);
        clickContent(part, 225, 29);
        awaitSimulation(context.openDocument());

        assertThat(stackPointer(part)).isEqualTo(stackPointer);
    }

    @Test
    void openingARowOrSilencingNeverRestartsARunningChip() {
        Component part = chip(0);
        giveItAClock();
        context.openDocument().pause();
        awaitSimulation(context.openDocument());
        context.openDocument().step(400);
        awaitSimulation(context.openDocument());
        int stackPointer = stackPointer(part);
        context.openDocument().resume();

        clickRow(part, 3);
        clickContent(part, 225, 29);
        context.openDocument().pause();
        awaitSimulation(context.openDocument());

        assertThat(parameters(part)).containsEntry(DmgCpuTypes.OPEN_BLOCK, DmgCpuTypes.BLOCK_SYSTEM);
        assertThat(stackPointer(part)).isLessThanOrEqualTo(stackPointer);
    }

    @Test
    void theOpenRowIsSavedWithTheCircuitAndReopened(@TempDir Path folder) throws Exception {
        Component part = chip(1);
        clickRow(part, 2);
        Path file = folder.resolve("chip.vsim");
        context.openDocument().save(file);

        try (OpenDocument reopened = OpenDocument.open(file, StandardComponentTypes.registry())) {
            assertThat(reopened.document().component(part.id()).orElseThrow().parameters())
                    .containsEntry(DmgCpuTypes.OPEN_BLOCK, DmgCpuTypes.BLOCK_SOUND);
        }
    }

    @Test
    void theChipCannotBeMirroredAndSaysWhy() {
        Component part = chip(0);

        assertThat(MirrorRules.mirrorable(List.of(part))).isFalse();
        assertThat(MirrorRules.reason(List.of(part))).hasValueSatisfying(
                reason -> assertThat(reason).contains("DMG-CPU"));
    }
}
