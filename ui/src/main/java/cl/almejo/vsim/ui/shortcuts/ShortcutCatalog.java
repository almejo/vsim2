package cl.almejo.vsim.ui.shortcuts;

import cl.almejo.vsim.ui.window.MenuId;

import javax.swing.KeyStroke;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Every action whose keyboard shortcut the user can change (spec §5.2), ordered by menu and then menu order. Ids are
 * {@code <group>.<action>}; the name is the action's own menu text. The defaults are the editor's accelerators
 * (F5 for «Iniciar o pausar», F6 for «Avanzar N t», Ctrl+F, F3 and Mayús+F3 for «Buscar»), its canvas keys (the eight
 * arrows that move the selection, Z for the zoom tool, Mayús+1 and Mayús+2 for «Ver todo el circuito» and «Zoom a la
 * selección» included), F7 and Mayús+F7 for M6.1-B's two advances, Alt+1 and Alt+2 for the left column's «Árbol del
 * circuito» and «Paleta»; the others start without a shortcut. Defaults use
 * the platform menu modifier (⌘ on macOS).
 */
public final class ShortcutCatalog {

    private static final List<ShortcutEntry> ENTRIES = List.copyOf(build(menuMask()));

    private ShortcutCatalog() {
    }

    public static List<ShortcutEntry> entries() {
        return ENTRIES;
    }

    public static Optional<ShortcutEntry> find(String id) {
        return ENTRIES.stream().filter(entry -> entry.id().equals(id)).findFirst();
    }

    /**
     * The key {@code id} has by default, for the places that name an action before the user's changes are read.
     *
     * @throws IllegalArgumentException when there is no such id or it starts without a key
     */
    public static KeyStroke defaultStroke(String id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("no shortcut with the id " + id))
                .defaultStroke().orElseThrow(() -> new IllegalArgumentException("the shortcut " + id + " has no key"));
    }

    /** The platform menu modifier (Ctrl, or ⌘ on macOS); Ctrl when headless. The one place that decides it. */
    public static int menuMask() {
        // Toolkit.getMenuShortcutKeyMaskEx() throws HeadlessException in headless tests.
        return GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK
                : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    }

    // One flat list of the default shortcuts, one line per key, in the order of the menus: in pieces it reads worse.
    @SuppressWarnings("PMD.MethodBodyAtMostFiftyLines")
    private static List<ShortcutEntry> build(int menu) {
        int shift = InputEvent.SHIFT_DOWN_MASK;
        List<ShortcutEntry> entries = new ArrayList<>();
        window(entries, "file.new", "action.new", MenuId.FILE, stroke(KeyEvent.VK_N, menu));
        window(entries, "file.open", "action.open", MenuId.FILE, stroke(KeyEvent.VK_O, menu));
        window(entries, "file.save", "action.save", MenuId.FILE, stroke(KeyEvent.VK_S, menu));
        window(entries, "file.saveAs", "action.saveAs", MenuId.FILE, stroke(KeyEvent.VK_S, menu | shift));
        // right after «Guardar como…», as in the menu
        window(entries, "file.print", "action.print", MenuId.FILE, stroke(KeyEvent.VK_P, menu));
        window(entries, "file.exportImage", "action.exportImage", MenuId.FILE, null);
        // no default: Ctrl/⌘+P is «Imprimir…»
        window(entries, "file.exportPdf", "action.exportPdf", MenuId.FILE, null);
        window(entries, "file.exportLogisim", "action.exportLogisim", MenuId.FILE, null);
        window(entries, "file.exportWindowImage", "action.exportWindowImage", MenuId.FILE, null);
        window(entries, "file.importTruthTable", "action.importTruthTable", MenuId.FILE, null);
        window(entries, "file.preferences", "action.preferences", MenuId.FILE, null);
        window(entries, "file.exit", "action.exit", MenuId.FILE, stroke(KeyEvent.VK_Q, menu));
        window(entries, "edit.undo", "action.undo", MenuId.EDIT, stroke(KeyEvent.VK_Z, menu));
        window(entries, "edit.redo", "action.redo", MenuId.EDIT, stroke(KeyEvent.VK_Z, menu | shift));
        canvas(entries, "edit.delete", "action.delete", stroke(KeyEvent.VK_DELETE, 0));
        canvas(entries, "edit.rotateClockwise", "action.rotateClockwise", stroke(KeyEvent.VK_R, 0));
        canvas(entries, "edit.rotateCounterClockwise", "action.rotateCounterClockwise", stroke(KeyEvent.VK_R, shift));
        canvas(entries, "edit.mirrorHorizontal", "action.mirrorHorizontal", stroke(KeyEvent.VK_M, 0));
        canvas(entries, "edit.mirrorVertical", "action.mirrorVertical", stroke(KeyEvent.VK_M, shift));
        window(entries, "edit.configure", "action.configure", MenuId.EDIT, null);
        window(entries, "edit.cut", "action.cut", MenuId.EDIT, stroke(KeyEvent.VK_X, menu));
        window(entries, "edit.copy", "action.copy", MenuId.EDIT, stroke(KeyEvent.VK_C, menu));
        window(entries, "edit.copyCapture", "action.copyCapture", MenuId.EDIT, stroke(KeyEvent.VK_C, menu | shift));
        window(entries, "edit.paste", "action.paste", MenuId.EDIT, stroke(KeyEvent.VK_V, menu));
        window(entries, "edit.duplicate", "action.duplicate", MenuId.EDIT, stroke(KeyEvent.VK_D, menu));
        window(entries, "edit.selectAll", "action.selectAll", MenuId.EDIT, stroke(KeyEvent.VK_A, menu));
        window(entries, "edit.find", "action.find", MenuId.EDIT, stroke(KeyEvent.VK_F, menu));
        window(entries, "edit.findNext", "action.findNext", MenuId.EDIT, stroke(KeyEvent.VK_F3, 0));
        window(entries, "edit.findPrevious", "action.findPrevious", MenuId.EDIT, stroke(KeyEvent.VK_F3, shift));
        // Editar, after the find items (in Ver until 0.8; the ids stay)
        canvas(entries, "view.nextProblem", "action.nextProblem", stroke(KeyEvent.VK_F8, 0));
        canvas(entries, "view.previousProblem", "action.previousProblem", stroke(KeyEvent.VK_F8, shift));
        window(entries, "edit.frameSelection", "action.frameSelection", MenuId.EDIT, stroke(KeyEvent.VK_G, menu));
        window(entries, "edit.tidyWires", "action.tidyWires", MenuId.EDIT,
                stroke(KeyEvent.VK_L, menu | InputEvent.ALT_DOWN_MASK));
        window(entries, "edit.tidyWiresOptions", "action.tidyWiresOptions", MenuId.EDIT,
                stroke(KeyEvent.VK_L, menu | InputEvent.ALT_DOWN_MASK | shift));
        window(entries, "edit.wiresFollow", "action.wiresFollow", MenuId.EDIT, stroke(KeyEvent.VK_E, menu));
        // the two items of Editar ▸ «Dibujar cables», right after «Los cables siguen al mover»: no key
        window(entries, "edit.wireModeContinuous", "action.wireModeContinuous", MenuId.EDIT, null);
        window(entries, "edit.wireModePieces", "action.wireModePieces", MenuId.EDIT, null);
        canvas(entries, "edit.label", "action.label", stroke(KeyEvent.VK_F2, 0));
        canvas(entries, "edit.quickInsert", "action.quickInsert", stroke(KeyEvent.VK_INSERT, 0));
        moveKeys(entries, "edit.moveLeft", "action.moveLeft", "action.moveLeftFar", KeyEvent.VK_LEFT);
        moveKeys(entries, "edit.moveRight", "action.moveRight", "action.moveRightFar", KeyEvent.VK_RIGHT);
        moveKeys(entries, "edit.moveUp", "action.moveUp", "action.moveUpFar", KeyEvent.VK_UP);
        moveKeys(entries, "edit.moveDown", "action.moveDown", "action.moveDownFar", KeyEvent.VK_DOWN);
        // Ver ▸ Paneles: the left column's accordion (spec §5.3): Alt+digit, free of the canvas keys and of the menus'
        // mnemonics; the right panel's sections: Alt+3 … Alt+6, the same keys as the strip's tooltips show
        window(entries, "view.circuitTree", "action.circuitTree", MenuId.VIEW,
                stroke(KeyEvent.VK_1, InputEvent.ALT_DOWN_MASK));
        window(entries, "view.palette", "action.palette", MenuId.VIEW, stroke(KeyEvent.VK_2, InputEvent.ALT_DOWN_MASK));
        window(entries, "view.properties", "inspector.properties", MenuId.VIEW,
                stroke(KeyEvent.VK_3, InputEvent.ALT_DOWN_MASK));
        window(entries, "view.problems", "problems.tab", MenuId.VIEW,
                stroke(KeyEvent.VK_4, InputEvent.ALT_DOWN_MASK));
        window(entries, "view.notes", "stickyNotes.tab", MenuId.VIEW, stroke(KeyEvent.VK_5, InputEvent.ALT_DOWN_MASK));
        window(entries, "view.memoryMap", "memory.map.tab", MenuId.VIEW,
                stroke(KeyEvent.VK_6, InputEvent.ALT_DOWN_MASK));
        window(entries, "waveforms.toggle", "menu.view.waveforms", MenuId.VIEW, null);
        // Ver ▸ Zoom
        window(entries, "view.zoomIn", "action.zoomIn", MenuId.VIEW, stroke(KeyEvent.VK_EQUALS, menu));
        window(entries, "view.zoomOut", "action.zoomOut", MenuId.VIEW, stroke(KeyEvent.VK_MINUS, menu));
        window(entries, "view.zoomReset", "action.zoomReset", MenuId.VIEW, stroke(KeyEvent.VK_0, menu));
        // Figma's keys; canvas keys, because a menu accelerator without Ctrl would fire while typing (zoom spec §5.1)
        canvasView(entries, "view.zoomToFit", "action.zoomToFit", stroke(KeyEvent.VK_1, shift));
        canvasView(entries, "view.zoomToSelection", "action.zoomToSelection", stroke(KeyEvent.VK_2, shift));
        window(entries, "view.zoomField", "action.zoomField", MenuId.VIEW, null);
        window(entries, "view.centerView", "action.centerView", MenuId.VIEW, null);
        // Ver ▸ Cuadrícula y guías
        window(entries, "view.cycleGrid", "action.cycleGrid", MenuId.VIEW, null);
        window(entries, "view.snap", "action.snap", MenuId.VIEW, stroke(KeyEvent.VK_M, menu | shift));
        window(entries, "view.snapToParts", "shortcut.snapToParts", MenuId.VIEW, null);
        window(entries, "view.snapToGuides", "shortcut.snapToGuides", MenuId.VIEW, null);
        window(entries, "view.snapToGridLines", "shortcut.snapToGridLines", MenuId.VIEW, null);
        window(entries, "view.showGuides", "action.showGuides", MenuId.VIEW, null);
        window(entries, "view.addHorizontalGuide", "action.addHorizontalGuide", MenuId.VIEW, null);
        window(entries, "view.addVerticalGuide", "action.addVerticalGuide", MenuId.VIEW, null);
        window(entries, "view.clearGuides", "action.clearGuides", MenuId.VIEW, null);
        // Ver ▸ Mostrar
        window(entries, "view.busValues", "action.busValues", MenuId.VIEW, null);
        window(entries, "view.highlightNet", "action.highlightNet", MenuId.VIEW, null);
        window(entries, "view.showSheets", "action.showSheets", MenuId.VIEW, null);
        window(entries, "view.minimap", "action.minimap", MenuId.VIEW, null);
        // a toggle: each press of the key under Esc turns the lens on or off (LensFeatures hooks the key);
        // canvas scope: a bare key that only acts with the focus in a canvas pane
        canvasView(entries, "view.lens", "action.lens", stroke(KeyEvent.VK_BACK_QUOTE, 0));
        window(entries, "view.magnifier", "action.magnifier", MenuId.VIEW, null);
        // «Modo presentación (pantalla completa)»; F11 is the usual full-screen key
        window(entries, "view.presentationMode", "action.presentationMode", MenuId.VIEW,
                stroke(KeyEvent.VK_F11, 0));
        // Ver ▸ Presentar
        window(entries, "view.aiPresent", "action.aiPresent", MenuId.VIEW, null);
        window(entries, "view.showUsedShortcuts", "action.showUsedShortcuts", MenuId.VIEW, null);
        // Herramientas: the editor's tools (their ids keep the «view.» prefix of 0.8, so saved key bindings still
        // apply)
        window(entries, "view.selectTool", "action.toolSelect", MenuId.TOOLS, null);
        window(entries, "view.frameTool", "action.toolFrame", MenuId.TOOLS, null);
        window(entries, "view.stickyNoteTool", "action.toolStickyNote", MenuId.TOOLS, null);
        window(entries, "view.textTool", "action.toolText", MenuId.TOOLS, null);
        window(entries, "view.panTool", "action.toolPan", MenuId.TOOLS, null);
        // a plain letter: a canvas key, so typing «z» in a text field never picks the tool (zoom spec §5.1)
        canvasKey(entries, "view.zoomTool", "action.toolZoom", MenuId.TOOLS, stroke(KeyEvent.VK_Z, 0));
        window(entries, "simulation.start", "action.start", MenuId.SIMULATION, null);
        window(entries, "simulation.pause", "action.pause", MenuId.SIMULATION, null);
        window(entries, "simulation.startOrPause", "action.startOrPause", MenuId.SIMULATION,
                stroke(KeyEvent.VK_F5, 0));
        // «Play hacia atrás»: Mayús+F5 mirrors F5 (the toolbar's ◀ ⏸ ▶)
        window(entries, "simulation.playBackward", "action.playBackward", MenuId.SIMULATION,
                stroke(KeyEvent.VK_F5, shift));
        window(entries, "simulation.restart", "action.restart", MenuId.SIMULATION, stroke(KeyEvent.VK_F5, menu));
        window(entries, "simulation.step", "shortcut.fixedStep", MenuId.SIMULATION, stroke(KeyEvent.VK_F6, 0));
        window(entries, "simulation.stepSize", "action.stepSize", MenuId.SIMULATION, null);
        window(entries, "simulation.advance", "action.advance", MenuId.SIMULATION, stroke(KeyEvent.VK_F7, 0));
        window(entries, "simulation.advanceToClockEdge", "action.advanceToClockEdge", MenuId.SIMULATION,
                stroke(KeyEvent.VK_F7, shift));
        window(entries, "simulation.advanceClockCycle", "action.advanceClockCycle", MenuId.SIMULATION,
                stroke(KeyEvent.VK_F7, menu));
        // «Hasta que cambie un cable»: F9 forward, Mayús+F9 back; its steps sit at the outer ends of the others
        window(entries, "simulation.advanceToWireChange", "action.advanceToWireChange", MenuId.SIMULATION,
                stroke(KeyEvent.VK_F9, 0));
        // «Volver atrás»: F4 mirrors F7 (never Ctrl+F4 nor Alt+F4, which close the document and the window on Windows)
        window(entries, "simulation.keepHistory", "action.keepHistory", MenuId.SIMULATION, null);
        window(entries, "simulation.rewind", "action.rewind", MenuId.SIMULATION, stroke(KeyEvent.VK_F4, 0));
        window(entries, "simulation.rewindToClockEdge", "action.rewindToClockEdge", MenuId.SIMULATION,
                stroke(KeyEvent.VK_F4, shift));
        window(entries, "simulation.rewindClockCycle", "action.rewindClockCycle", MenuId.SIMULATION,
                stroke(KeyEvent.VK_F4, menu | shift));
        window(entries, "simulation.rewindToWireChange", "action.rewindToWireChange", MenuId.SIMULATION,
                stroke(KeyEvent.VK_F9, shift));
        window(entries, "simulation.keepRunning", "action.keepRunning", MenuId.SIMULATION, null);
        // Lógica (since 0.9): the old «simulation.» and «tools.» ids stay, so saved key bindings still apply
        window(entries, "simulation.truthTable", "action.truthTable", MenuId.LOGIC, null);
        window(entries, "tools.circuitFromTruthTable", "action.circuitFromTruthTable", MenuId.LOGIC, null);
        window(entries, "tools.circuitFromExpressions", "action.circuitFromExpressions", MenuId.LOGIC, null);
        window(entries, "tools.karnaughPractice", "action.karnaughPractice", MenuId.LOGIC, null);
        window(entries, "tools.testMachine", "action.testMachine", MenuId.LOGIC, null);
        window(entries, "tools.convertMachine", "action.convertMachine", MenuId.LOGIC, null);
        window(entries, "tools.inferMachine", "action.inferMachine", MenuId.LOGIC, null);
        // «Nueva pestaña vacía» (since 0.9): an empty circuit right after the active group; the strip's «+» runs it
        window(entries, "window.newEmptyTab", "action.newEmptyTab", MenuId.WINDOW, stroke(KeyEvent.VK_T, menu));
        window(entries, "window.newView", "action.newWindow.catalog", MenuId.WINDOW, null);
        // Pestañas y editar por dentro (spec §4.8): «Cerrar pestaña» took Ctrl+W from «Cerrar ventana», which is
        // Ctrl+Mayús+W now; both are also in Archivo.
        window(entries, "window.newWindow", "action.newWindowWithCircuit.catalog", MenuId.WINDOW,
                stroke(KeyEvent.VK_N, menu | shift));
        window(entries, "window.moveGroup", "action.moveGroup", MenuId.WINDOW, null);
        window(entries, "window.foldGroup", "action.foldGroup", MenuId.WINDOW, null);
        // Ctrl, not the menu modifier: ⌘+Tab is the system's application switcher on macOS
        int control = InputEvent.CTRL_DOWN_MASK;
        window(entries, "window.nextTab", "action.nextTab", MenuId.WINDOW, stroke(KeyEvent.VK_TAB, control));
        window(entries, "window.previousTab", "action.previousTab", MenuId.WINDOW,
                stroke(KeyEvent.VK_TAB, control | shift));
        window(entries, "window.closeTab", "action.closeTab", MenuId.WINDOW, stroke(KeyEvent.VK_W, menu));
        window(entries, "window.closeComponents", "action.closeComponents", MenuId.WINDOW, null);
        // «Reabrir pestaña cerrada» (since 0.9): the newest closed tab, group or window comes back
        window(entries, "window.reopenClosedTab", "action.reopenClosedTab", MenuId.WINDOW,
                stroke(KeyEvent.VK_T, menu | shift));
        window(entries, "window.closeWindow", "action.closeWindow", MenuId.WINDOW, stroke(KeyEvent.VK_W, menu | shift));
        // no defaults: F6 belongs to «Avanzar N t» (and to Swing's split-pane focus)
        window(entries, "window.splitHorizontal", "shortcut.splitHorizontal", MenuId.WINDOW, null);
        window(entries, "window.splitVertical", "shortcut.splitVertical", MenuId.WINDOW, null);
        window(entries, "window.removeSplit", "action.removeSplit", MenuId.WINDOW, null);
        window(entries, "window.nextPane", "action.nextPane", MenuId.WINDOW, null);
        // Ventana, last (in Herramientas until 0.8; the id stays)
        window(entries, "tools.aiPanel", "action.aiPanel", MenuId.WINDOW, null);
        // the command palette on «Acciones» (Ayuda ▸ «Buscar una acción…»): ⌘K on macOS
        window(entries, "help.findAction", "action.findAction", MenuId.HELP, stroke(KeyEvent.VK_K, menu));
        return List.copyOf(entries);
    }

    private static void window(List<ShortcutEntry> entries, String id, String nameKey, MenuId group,
                               KeyStroke defaultStroke) {
        entries.add(new ShortcutEntry(id, nameKey, group, Scope.WINDOW, Optional.ofNullable(defaultStroke)));
    }

    /** Canvas keys of the Editar menu (Supr, R, Mayús+R, F2, the arrows, F8 and Mayús+F8). */
    private static void canvas(List<ShortcutEntry> entries, String id, String nameKey, KeyStroke defaultStroke) {
        entries.add(new ShortcutEntry(id, nameKey, MenuId.EDIT, Scope.CANVAS, Optional.of(defaultStroke)));
    }

    /**
     * Canvas keys of the Ver menu (Mayús+1, Mayús+2, the lens): shown on the menu items, never bound (the lens's check
     * item shows none yet).
     */
    private static void canvasView(List<ShortcutEntry> entries, String id, String nameKey, KeyStroke defaultStroke) {
        canvasKey(entries, id, nameKey, MenuId.VIEW, defaultStroke);
    }

    /** A canvas key listed under {@code group} (Z under Herramientas): its menu item shows the key, never binds it. */
    private static void canvasKey(List<ShortcutEntry> entries, String id, String nameKey, MenuId group,
                                  KeyStroke defaultStroke) {
        entries.add(new ShortcutEntry(id, nameKey, group, Scope.CANVAS, Optional.of(defaultStroke)));
    }

    /** An arrow that moves the selection one grid unit; with Mayús five (the id of that one ends in «Far»). */
    private static void moveKeys(List<ShortcutEntry> entries, String id, String nameKey, String farNameKey,
                                 int arrowKey) {
        canvas(entries, id, nameKey, stroke(arrowKey, 0));
        canvas(entries, id + "Far", farNameKey, stroke(arrowKey, InputEvent.SHIFT_DOWN_MASK));
    }

    private static KeyStroke stroke(int keyCode, int modifiers) {
        return KeyStroke.getKeyStroke(keyCode, modifiers);
    }
}
