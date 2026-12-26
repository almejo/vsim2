package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.command.RotateElementsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.paint.ComponentDrawing;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** The clicks on the «DMG-CPU»'s faces «Completa» and «Compacta», in every turn, paused and running. */
class SelectToolDmgCpuFacesTest {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final List<String> BLOCKS = List.of(DmgCpuTypes.BLOCK_CORE, DmgCpuTypes.BLOCK_VIDEO,
            DmgCpuTypes.BLOCK_SOUND, DmgCpuTypes.BLOCK_SYSTEM);

    private final TestToolContext context = TestToolContext.withNewDocument();
    private final SelectTool tool = new SelectTool();

    /** A face's content block: its size and how far under the body's middle it sits. */
    private record Block(String form, double width, double height, double down) {
    }

    private static final Block FULL = new Block(DmgCpuTypes.FORM_FULL, 534, 532, 3);
    private static final Block COMPACT = new Block(DmgCpuTypes.FORM_COMPACT, 214, 184, 6);

    @AfterEach
    void close() {
        context.close();
    }

    private Component chip(Block block, int quarterTurns) {
        Component part = place(context.openDocument(), StandardComponentTypes.DMG_CPU, 0, 0,
                Map.of(DmgCpuTypes.FORM, block.form()));
        for (int turn = 0; turn < quarterTurns; turn++) {
            context.openDocument().execute(new RotateElementsCommand(
                    List.of(part.id()), true, context.openDocument().registry()));
        }
        context.openDocument().history().clear();
        return latest(part);
    }

    private Component latest(Component part) {
        return context.openDocument().document().component(part.id()).orElseThrow();
    }

    private void clickContent(Component part, Block block, double contentX, double contentY) {
        ComponentType type = context.openDocument().registry().typeOf(latest(part));
        Rectangle2D box = ComponentDrawing.documentBounds(type, latest(part));
        double x = box.getCenterX() - block.width() / 2 + contentX;
        double y = box.getCenterY() - block.height() / 2 + block.down() + contentY;
        context.click(tool, x / UNIT, y / UNIT);
    }

    private void cpuButtons(Component part, Block block, double buttonWidth, double row, boolean running) {
        context.openDocument().pause();
        if (running) {
            context.openDocument().resume();
        }
        awaitSimulation(context.openDocument());
        for (int button = 1; button < 4; button += 2) {
            clickContent(part, block, button * buttonWidth + buttonWidth / 2, row);
        }
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,true", "2,false", "3,true"})
    void theCpuButtonsOfTheTwoFacesArePressed(int quarterTurns, boolean running) {
        cpuButtons(chip(FULL, quarterTurns), FULL, 44, 30, running);

        assertThat(context.cpuPresses).hasSize(2).startsWith(Control.PAUSE);
        assertThat(context.openDocument().history().canUndo()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,true", "2,false", "3,true"})
    void theCpuButtonsOfTheCompactFaceArePressed(int quarterTurns, boolean running) {
        cpuButtons(chip(COMPACT, quarterTurns), COMPACT, 53.5, 28, running);

        assertThat(context.cpuPresses).hasSize(2).startsWith(Control.PAUSE);
    }

    @ParameterizedTest
    @CsvSource({"0", "1", "2", "3"})
    void theSpeakerTheVolumeAndTheSwitchOfTheFullFaceWork(int quarterTurns) {
        Component part = chip(FULL, quarterTurns);

        clickContent(part, FULL, 419, 29);
        assertThat(latest(part).parameters()).containsEntry(GameBoySoundTypes.MUTED, true);
        clickContent(part, FULL, 234 + 204 + 3 * 11, 29);
        clickContent(part, FULL, 419, 29); // sounding again: the switch is greyed while the chip is silent
        clickContent(part, FULL, 100, 519);

        assertThat(latest(part).parameters()).containsEntry(GameBoySoundTypes.VOLUME, 57)
                .containsEntry(GameBoySoundTypes.MUTED, false).containsEntry(GameBoySoundTypes.CONTINUOUS, false);
        assertThat(context.shownSections).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"0", "1", "2", "3"})
    void theSpeakerAndTheVolumeOfTheCompactFaceWork(int quarterTurns) {
        Component part = chip(COMPACT, quarterTurns);

        clickContent(part, COMPACT, 54, 51);
        assertThat(latest(part).parameters()).containsEntry(GameBoySoundTypes.MUTED, true);
        clickContent(part, COMPACT, 45 + 28 + 3 * 11, 51);

        assertThat(latest(part).parameters()).containsEntry(GameBoySoundTypes.VOLUME, 57);
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,true", "2,false", "3,true"})
    void aClickOnASummarySelectsTheChipAndShowsItsBlockWithoutChangingTheCircuit(int quarterTurns,
                                                                                boolean running) {
        Component part = chip(COMPACT, quarterTurns);
        if (running) {
            context.openDocument().resume();
        }
        Map<String, Object> before = latest(part).parameters();

        for (int row = 0; row < BLOCKS.size(); row++) {
            context.selection.clear();
            clickContent(part, COMPACT, 100, 68 + row * 29 + 13);
            assertThat(context.selection.ids()).containsExactly(part.id());
        }

        assertThat(context.shownSections).containsExactlyElementsOf(BLOCKS);
        assertThat(context.openDocument().history().canUndo()).isFalse();
        assertThat(latest(part).parameters()).isEqualTo(before);
    }

    @ParameterizedTest
    @CsvSource({"0", "1"})
    void theFullFaceHasNoSummaryToClick(int quarterTurns) {
        Component part = chip(FULL, quarterTurns);

        clickContent(part, FULL, 100, 100);

        assertThat(context.shownSections).isEmpty();
        assertThat(context.openDocument().history().canUndo()).isFalse();
    }
}
