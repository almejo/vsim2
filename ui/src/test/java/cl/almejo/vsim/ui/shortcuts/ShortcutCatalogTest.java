package cl.almejo.vsim.ui.shortcuts;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.Test;

import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ShortcutCatalogTest {

    /**
     * Track C's entries in menu order (the menus of 0.9: the problems in Editar, the tools in Herramientas); later
     * tracks may add entries.
     */
    static final List<String> TRACK_C_IDS = List.of("file.new", "file.open", "file.save", "file.saveAs",
            "file.preferences", "file.exit", "edit.undo", "edit.redo", "edit.delete",
            "edit.rotateClockwise", "edit.rotateCounterClockwise", "edit.mirrorHorizontal", "edit.mirrorVertical",
            "edit.configure", "edit.cut", "edit.copy",
            "edit.paste", "edit.duplicate", "edit.selectAll", "view.nextProblem", "view.previousProblem",
            "edit.label", "view.circuitTree", "view.palette",
            "view.properties", "view.problems", "view.notes", "view.memoryMap",
            "view.zoomIn", "view.zoomOut", "view.zoomReset", "view.zoomToFit", "view.zoomToSelection",
            "view.zoomField", "view.centerView", "view.selectTool", "view.panTool", "simulation.start",
            "simulation.pause", "simulation.step", "window.newEmptyTab", "window.newView",
            "window.newWindow", "window.moveGroup", "window.foldGroup", "window.nextTab", "window.previousTab",
            "window.closeTab", "window.closeComponents", "window.reopenClosedTab", "window.closeWindow");

    private static List<String> ids() {
        return ShortcutCatalog.entries().stream().map(ShortcutEntry::id).toList();
    }

    @Test
    void idsAreUniqueAndFollowTheMenus() {
        assertThat(ids()).doesNotHaveDuplicates().containsSubsequence(TRACK_C_IDS);
        List<Integer> groups = ShortcutCatalog.entries().stream().map(entry -> entry.group().ordinal()).toList();
        assertThat(groups).isSorted();
        assertThat(ShortcutCatalog.entries()).filteredOn(entry -> entry.group() == MenuId.HELP)
                .extracting(ShortcutEntry::id).containsExactly("help.findAction");
    }

    @Test
    void noTwoEntriesShareADefaultStrokeAndSeventyThreeHaveOne() {
        List<KeyStroke> defaults = ShortcutCatalog.entries().stream()
                .map(ShortcutEntry::defaultStroke).flatMap(Optional::stream).toList();
        assertThat(defaults).doesNotHaveDuplicates().hasSize(73);
        assertThat(defaults).noneMatch(KeyBindings::isReserved);
        assertThat(ids()).containsSubsequence("edit.copy", "edit.copyCapture", "edit.paste");
    }

    @Test
    void snapIsMenuMayusMUnderVerAndWhatItSnapsToHasNoDefault() {
        assertThat(ShortcutCatalog.find("view.snap")).contains(new ShortcutEntry("view.snap", "action.snap",
                MenuId.VIEW, Scope.WINDOW,
                Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_M,
                ShortcutCatalog.menuMask() | InputEvent.SHIFT_DOWN_MASK))));
        for (String id : List.of("view.snapToParts", "view.snapToGuides", "view.snapToGridLines")) {
            assertThat(ShortcutCatalog.find(id).orElseThrow().defaultStroke()).as(id).isEmpty();
            assertThat(ShortcutCatalog.find(id).orElseThrow().scope()).as(id).isEqualTo(Scope.WINDOW);
        }
        assertThat(ids()).containsSubsequence("view.cycleGrid", "view.snap", "view.snapToParts",
                "view.snapToGuides", "view.snapToGridLines", "view.showGuides");
    }

    @Test
    void verFollowsItsSubmenusAndPresentarHasNoDefaultStrokeButThePresentationModeHasF11() {
        List<String> view = ShortcutCatalog.entries().stream()
                .filter(entry -> entry.group() == MenuId.VIEW).map(ShortcutEntry::id).toList();
        assertThat(view).containsExactly("view.circuitTree", "view.palette", "view.properties", "view.problems",
                "view.notes", "view.memoryMap", "waveforms.toggle", "view.zoomIn", "view.zoomOut", "view.zoomReset",
                "view.zoomToFit", "view.zoomToSelection", "view.zoomField", "view.centerView", "view.cycleGrid",
                "view.snap", "view.snapToParts", "view.snapToGuides", "view.snapToGridLines", "view.showGuides",
                "view.addHorizontalGuide", "view.addVerticalGuide", "view.clearGuides", "view.busValues",
                "view.highlightNet", "view.showSheets", "view.minimap", "view.lens", "view.magnifier",
                "view.presentationMode", "view.aiPresent", "view.showUsedShortcuts");
        assertThat(ShortcutCatalog.find("view.aiPresent")).contains(new ShortcutEntry("view.aiPresent",
                "action.aiPresent", MenuId.VIEW, Scope.WINDOW, Optional.empty()));
        assertThat(ShortcutCatalog.find("view.presentationMode")).contains(new ShortcutEntry("view.presentationMode",
                "action.presentationMode", MenuId.VIEW, Scope.WINDOW,
                Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0))));
    }

    @Test
    void theLensIsToggledWithTheKeyUnderEscInTheCanvasRightBeforeMirarAdentro() {
        assertThat(ShortcutCatalog.find("view.lens")).contains(new ShortcutEntry("view.lens", "action.lens",
                MenuId.VIEW, Scope.CANVAS, Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_QUOTE, 0))));
        assertThat(ids()).containsSubsequence("view.lens", "view.magnifier");
    }

    @Test
    void theArrowsMoveTheSelectionAndMayusMakesItFiveUnits() {
        int[] keys = {KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT, KeyEvent.VK_UP, KeyEvent.VK_DOWN};
        String[] directions = {"Left", "Right", "Up", "Down"};
        for (int index = 0; index < keys.length; index++) {
            ShortcutEntry near = ShortcutCatalog.find("edit.move" + directions[index]).orElseThrow();
            ShortcutEntry far = ShortcutCatalog.find("edit.move" + directions[index] + "Far").orElseThrow();
            assertThat(near.scope()).isEqualTo(Scope.CANVAS);
            assertThat(far.scope()).isEqualTo(Scope.CANVAS);
            assertThat(near.defaultStroke()).contains(KeyStroke.getKeyStroke(keys[index], 0));
            assertThat(far.defaultStroke())
                    .contains(KeyStroke.getKeyStroke(keys[index], InputEvent.SHIFT_DOWN_MASK));
        }
    }

    @Test
    void defaultsUseThePlatformMenuMaskAndCanvasEntriesKeepTheirKeys() {
        int control = InputEvent.CTRL_DOWN_MASK; // the menu mask when headless
        assertThat(ShortcutCatalog.menuMask()).isEqualTo(control);
        assertThat(ShortcutCatalog.find("file.save")).hasValueSatisfying(entry -> {
            assertThat(entry.scope()).isEqualTo(Scope.WINDOW);
            assertThat(entry.defaultStroke()).contains(KeyStroke.getKeyStroke(KeyEvent.VK_S, control));
            assertThat(entry.nameKey()).isEqualTo("action.save");
        });
        assertThat(ShortcutCatalog.find("edit.redo").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_Z, control | InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("edit.delete").orElseThrow())
                .isEqualTo(new ShortcutEntry("edit.delete", "action.delete", MenuId.EDIT, Scope.CANVAS,
                        Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0))));
        assertThat(ShortcutCatalog.find("edit.rotateCounterClockwise").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_R, InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("edit.mirrorHorizontal").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_M, 0));
        assertThat(ShortcutCatalog.find("edit.mirrorVertical").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_M, InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("edit.label").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0));
        assertThat(ShortcutCatalog.find("view.previousProblem").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F8, InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("window.newView")).hasValueSatisfying(entry -> {
            assertThat(entry.scope()).isEqualTo(Scope.WINDOW);
            assertThat(entry.defaultStroke()).isEmpty();
        });
        assertThat(ShortcutCatalog.find("help.about")).isEmpty();
    }

    @Test
    void theLeftColumnPanelsFoldWithAltOneAndAltTwoUnderVer() {
        int alt = InputEvent.ALT_DOWN_MASK;
        assertThat(ShortcutCatalog.find("view.circuitTree")).contains(new ShortcutEntry("view.circuitTree",
                "action.circuitTree", MenuId.VIEW, Scope.WINDOW, Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_1,
                alt))));
        assertThat(ShortcutCatalog.find("view.palette")).contains(new ShortcutEntry("view.palette",
                "action.palette", MenuId.VIEW, Scope.WINDOW, Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_2,
                alt))));
    }

    @Test
    void theRightPanelSectionsOpenWithAltThreeToAltSixUnderVer() {
        int alt = InputEvent.ALT_DOWN_MASK;
        String[] ids = {"view.properties", "view.problems", "view.notes", "view.memoryMap"};
        String[] names = {"inspector.properties", "problems.tab", "stickyNotes.tab", "memory.map.tab"};
        int[] digits = {KeyEvent.VK_3, KeyEvent.VK_4, KeyEvent.VK_5, KeyEvent.VK_6};
        for (int index = 0; index < ids.length; index++) {
            assertThat(ShortcutCatalog.find(ids[index])).contains(new ShortcutEntry(ids[index], names[index],
                    MenuId.VIEW, Scope.WINDOW, Optional.of(KeyStroke.getKeyStroke(digits[index], alt))));
        }
    }

    @Test
    void theTabEntriesHaveTheSpecsDefaultsUnderVentana() {
        int control = InputEvent.CTRL_DOWN_MASK;
        int shift = InputEvent.SHIFT_DOWN_MASK;
        assertThat(ShortcutCatalog.find("file.close")).as("Ctrl+W moved to «Cerrar pestaña»").isEmpty();
        Map<String, Optional<KeyStroke>> expected = new LinkedHashMap<>();
        expected.put("window.newEmptyTab", Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_T, control)));
        expected.put("window.newWindow", Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_N, control | shift)));
        expected.put("window.moveGroup", Optional.empty());
        expected.put("window.foldGroup", Optional.empty());
        expected.put("window.nextTab", Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, control)));
        expected.put("window.previousTab", Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, control | shift)));
        expected.put("window.closeTab", Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_W, control)));
        expected.put("window.closeComponents", Optional.empty());
        expected.put("window.reopenClosedTab", Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_T, control | shift)));
        expected.put("window.closeWindow", Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_W, control | shift)));
        expected.forEach((id, stroke) -> {
            ShortcutEntry entry = ShortcutCatalog.find(id).orElseThrow();
            assertThat(entry.group()).as(id).isEqualTo(MenuId.WINDOW);
            assertThat(entry.scope()).as(id).isEqualTo(Scope.WINDOW);
            assertThat(entry.defaultStroke()).as(id).isEqualTo(stroke);
        });
        assertThat(ids()).containsSubsequence("window.removeSplit", "window.nextPane");
    }

    @Test
    void theSplitViewItemsFollowNewViewUnderVentanaWithoutDefaults() {
        List<String> splitIds = List.of("window.splitHorizontal", "window.splitVertical", "window.removeSplit",
                "window.nextPane");
        assertThat(ids()).containsSubsequence("window.newView", "window.splitHorizontal", "window.splitVertical",
                "window.removeSplit", "window.nextPane");
        for (String id : splitIds) {
            ShortcutEntry entry = ShortcutCatalog.find(id).orElseThrow();
            assertThat(entry.group()).as(id).isEqualTo(MenuId.WINDOW);
            assertThat(entry.scope()).as(id).isEqualTo(Scope.WINDOW);
            assertThat(entry.defaultStroke()).as(id).isEmpty();
        }
        assertThat(Messages.bundle(Messages.SPANISH)
                .getString(ShortcutCatalog.find("window.splitHorizontal").orElseThrow().nameKey()))
                .isEqualTo("Dividir arriba y abajo");
    }

    @Test
    void everyNameKeyIsInBothBundles() {
        for (ShortcutEntry entry : ShortcutCatalog.entries()) {
            assertThat(Messages.bundle(Messages.SPANISH).containsKey(entry.nameKey())).as(entry.id()).isTrue();
            assertThat(Messages.bundle(java.util.Locale.ENGLISH).containsKey(entry.nameKey())).as(entry.id()).isTrue();
        }
    }

    @Test
    void everyDefaultPassesTheAssignmentRules() {
        for (ShortcutEntry entry : ShortcutCatalog.entries()) {
            entry.defaultStroke().ifPresent(stroke -> assertThat(KeyBindings.isAllowedFor(entry, stroke))
                    .as("%s = %s", entry.id(), stroke).isTrue());
        }
    }

    @Test
    void everySimulationEntryIsVisibleAndTheStepsAndRestartHaveTheirDefaults() {
        List<String> simulation = ShortcutCatalog.entries().stream()
                .filter(entry -> entry.group() == MenuId.SIMULATION).map(ShortcutEntry::id).toList();
        assertThat(simulation).containsExactly("simulation.start", "simulation.pause", "simulation.startOrPause",
                "simulation.playBackward", "simulation.restart",
                "simulation.step", "simulation.stepSize", "simulation.advance",
                "simulation.advanceToClockEdge", "simulation.advanceClockCycle", "simulation.advanceToWireChange",
                "simulation.keepHistory", "simulation.rewind", "simulation.rewindToClockEdge",
                "simulation.rewindClockCycle", "simulation.rewindToWireChange", "simulation.keepRunning");
        assertThat(ShortcutCatalog.find("simulation.advanceToWireChange").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F9, 0));
        assertThat(ShortcutCatalog.find("simulation.rewindToWireChange").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F9, InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("simulation.playBackward").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("simulation.keepHistory").orElseThrow().defaultStroke()).isEmpty();
        assertThat(ShortcutCatalog.find("simulation.rewind").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F4, 0));
        assertThat(ShortcutCatalog.find("simulation.rewindToClockEdge").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F4, InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("simulation.rewindClockCycle").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F4,
                ShortcutCatalog.menuMask() | InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("simulation.step").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0));
        assertThat(ShortcutCatalog.find("simulation.step").orElseThrow().nameKey())
                .as("the dialog must not say «10 t» when the step size is another").isEqualTo("shortcut.fixedStep");
        assertThat(ShortcutCatalog.find("simulation.stepSize").orElseThrow().defaultStroke()).isEmpty();
        assertThat(ShortcutCatalog.find("simulation.restart").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.CTRL_DOWN_MASK));
        assertThat(ShortcutCatalog.find("simulation.advance").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F7, 0));
        assertThat(ShortcutCatalog.find("simulation.advanceToClockEdge").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F7, InputEvent.SHIFT_DOWN_MASK));
        assertThat(ShortcutCatalog.find("simulation.advanceClockCycle").orElseThrow().defaultStroke())
                .contains(KeyStroke.getKeyStroke(KeyEvent.VK_F7, ShortcutCatalog.menuMask()));
        assertThat(ShortcutCatalog.find("simulation.truthTable")).contains(new ShortcutEntry("simulation.truthTable",
                "action.truthTable", MenuId.LOGIC, Scope.WINDOW, Optional.empty()));
    }

    @Test
    void theToolsMenuHasTheEditorsToolsKeepingTheirOldIds() {
        List<String> tools = ShortcutCatalog.entries().stream()
                .filter(entry -> entry.group() == MenuId.TOOLS).map(ShortcutEntry::id).toList();
        assertThat(tools).containsExactly("view.selectTool", "view.frameTool", "view.stickyNoteTool",
                "view.textTool", "view.panTool", "view.zoomTool");
        assertThat(ShortcutCatalog.find("view.zoomTool")).contains(new ShortcutEntry("view.zoomTool",
                "action.toolZoom", MenuId.TOOLS, Scope.CANVAS, Optional.of(KeyStroke.getKeyStroke(KeyEvent.VK_Z, 0))));
    }

    @Test
    void theLogicMenuHasTheTruthTableKarnaughAndTheExpressionsWithoutADefaultStroke() {
        List<String> logic = ShortcutCatalog.entries().stream()
                .filter(entry -> entry.group() == MenuId.LOGIC).map(ShortcutEntry::id).toList();
        assertThat(logic).containsExactly("simulation.truthTable", "tools.circuitFromTruthTable",
                "tools.circuitFromExpressions", "tools.karnaughPractice", "tools.testMachine",
                "tools.convertMachine", "tools.inferMachine");
        assertThat(ShortcutCatalog.find("tools.convertMachine")).contains(new ShortcutEntry(
                "tools.convertMachine", "action.convertMachine", MenuId.LOGIC, Scope.WINDOW, Optional.empty()));
        assertThat(ShortcutCatalog.find("tools.inferMachine")).contains(new ShortcutEntry(
                "tools.inferMachine", "action.inferMachine", MenuId.LOGIC, Scope.WINDOW, Optional.empty()));
        assertThat(ShortcutCatalog.find("tools.testMachine")).contains(new ShortcutEntry(
                "tools.testMachine", "action.testMachine", MenuId.LOGIC, Scope.WINDOW, Optional.empty()));
        assertThat(ShortcutCatalog.find("tools.circuitFromTruthTable")).contains(new ShortcutEntry(
                "tools.circuitFromTruthTable", "action.circuitFromTruthTable", MenuId.LOGIC, Scope.WINDOW,
                Optional.empty()));
        assertThat(ShortcutCatalog.find("tools.karnaughPractice")).contains(new ShortcutEntry(
                "tools.karnaughPractice", "action.karnaughPractice", MenuId.LOGIC, Scope.WINDOW,
                Optional.empty()));
        assertThat(ShortcutCatalog.find("tools.circuitFromExpressions")).contains(new ShortcutEntry(
                "tools.circuitFromExpressions", "action.circuitFromExpressions", MenuId.LOGIC, Scope.WINDOW,
                Optional.empty()));
    }

    @Test
    void theAiPanelIsLastInVentanaAndTheProblemKeysAreInEditar() {
        assertThat(ShortcutCatalog.find("tools.aiPanel")).contains(new ShortcutEntry("tools.aiPanel",
                "action.aiPanel", MenuId.WINDOW, Scope.WINDOW, Optional.empty()));
        assertThat(ShortcutCatalog.entries()).filteredOn(entry -> entry.group() == MenuId.WINDOW)
                .last().extracting(ShortcutEntry::id).isEqualTo("tools.aiPanel");
        assertThat(ShortcutCatalog.find("view.nextProblem").orElseThrow().group()).isEqualTo(MenuId.EDIT);
        assertThat(ShortcutCatalog.find("view.previousProblem").orElseThrow().group()).isEqualTo(MenuId.EDIT);
        assertThat(ids()).containsSubsequence("edit.findPrevious", "view.nextProblem", "view.previousProblem");
    }

    @Test
    void exportPdfFollowsExportImageWithNoDefaultStroke() {
        assertThat(ids()).containsSubsequence("file.exportImage", "file.exportPdf");
        assertThat(ids().indexOf("file.exportPdf")).isEqualTo(ids().indexOf("file.exportImage") + 1);
        ShortcutEntry entry = ShortcutCatalog.find("file.exportPdf").orElseThrow();
        assertThat(entry.scope()).isEqualTo(Scope.WINDOW);
        assertThat(entry.group()).isEqualTo(MenuId.FILE);
        assertThat(entry.defaultStroke()).isEmpty();
    }

    @Test
    void printFollowsSaveAsAndIsTheOnlyOneOnCtrlP() {
        assertThat(ids().indexOf("file.print")).isEqualTo(ids().indexOf("file.saveAs") + 1);
        KeyStroke print = KeyStroke.getKeyStroke(KeyEvent.VK_P, ShortcutCatalog.menuMask());
        assertThat(ShortcutCatalog.find("file.print")).contains(new ShortcutEntry("file.print", "action.print",
                MenuId.FILE, Scope.WINDOW, Optional.of(print)));
        assertThat(ShortcutCatalog.entries()).filteredOn(each -> each.defaultStroke().equals(Optional.of(print)))
                .extracting(ShortcutEntry::id).containsExactly("file.print");
    }
}
