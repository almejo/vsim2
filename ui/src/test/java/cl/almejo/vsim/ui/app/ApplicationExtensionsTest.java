package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.stepping.CpuButtonsExtension;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.icons.ActionIcons;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.groups.GroupsExtension;
import cl.almejo.vsim.ui.memory.MemoryEditorExtension;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.library.SwingLibraryDialogs;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.shortcuts.Scope;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;
import cl.almejo.vsim.ui.stepping.StepIcons;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.ImportMenu;
import cl.almejo.vsim.ui.window.InspectorPanel;
import cl.almejo.vsim.ui.window.ExportMenu;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.MenuSlots;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static org.assertj.core.api.Assertions.assertThat;

/** The production extensions (Application.editorExtensions) installed together on two views of one document. */
class ApplicationExtensionsTest {

    @TempDir
    Path directory;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final AppPreferences preferences = AppPreferences.inMemory();
    private final ComponentLibrary library = new ComponentLibrary();
    private final Appearance appearance = new Appearance(ColorScheme.LIGHT);
    private LibraryService service;
    private EditorServices services;
    private OpenDocument openDocument;

    /** Listener counts on every shared object an extension registers with, in a fixed order. */
    private record Counts(int library, int libraryProblems, int preferences, int appearance, int document) {
        Counts plus(Counts other, int times) {
            return new Counts(library + times * other.library, libraryProblems + times * other.libraryProblems,
                    preferences + times * other.preferences, appearance + times * other.appearance,
                    document + times * other.document);
        }

        Counts minus(Counts other) {
            return plus(other, -1);
        }
    }

    @BeforeEach
    void create() {
        preferences.setLibraryDirectory(Optional.of(directory.resolve("library")));
        service = new LibraryService(preferences, library, registry, Runnable::run);
        services = new EditorServices(PainterRegistry.standard(), appearance, preferences, library,
                Application.editorExtensions(service, SwingLibraryDialogs.INSTANCE));
        openDocument = OpenDocument.createEmpty(registry);
    }

    @AfterEach
    void close() {
        openDocument.close();
        service.close();
    }

    private Counts counts() {
        return new Counts(library.listenerCount(), service.problemsListenerCount(), preferences.listenerCount(),
                appearance.listenerCount(), openDocument.changeListenerCount());
    }

    @Test
    void theBusGroupsRowsAreAmongTheExtensions() {
        assertThat(Application.editorExtensions(service, SwingLibraryDialogs.INSTANCE))
                .hasAtLeastOneElementOfType(GroupsExtension.class);
    }

    @Test
    void theCpuPartsButtonsAreAmongTheExtensions() {
        assertThat(Application.editorExtensions(service, SwingLibraryDialogs.INSTANCE))
                .hasAtLeastOneElementOfType(CpuButtonsExtension.class);
    }

    @Test
    void theMemoryContentEditorIsAmongTheExtensionsBeforeTheIcons() {
        List<EditorExtension> extensions = Application.editorExtensions(service, SwingLibraryDialogs.INSTANCE);
        int editor = -1;
        int icons = -1;
        for (int index = 0; index < extensions.size(); index++) {
            if (extensions.get(index) instanceof MemoryEditorExtension) {
                editor = index;
            }
            if (extensions.get(index) instanceof ActionIcons) {
                icons = index;
            }
        }
        assertThat(editor).isNotNegative().isLessThan(icons);
    }

    @Test
    void theHelpMenuListsTheTutorialRightAfterTheKeyboardShortcutsThenWhatsNew() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            List<String> help = texts(view.menu(MenuId.HELP));
            int sheet = help.indexOf(Messages.text("action.shortcutSheet"));
            assertThat(sheet).isNotNegative();
            assertThat(help.get(sheet + 1)).isEqualTo(Messages.text("action.tutorial"));
            assertThat(help.get(sheet + 2)).isEqualTo(Messages.text("action.whatsNew"));
        } finally {
            view.dispose();
        }
    }

    @Test
    void theFileMenuHasEveryExtensionsEntryInPlace() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            assertThat(texts(view.menu(MenuId.FILE))).containsExactly("Nuevo", "Abrir…", "Recientes", "Ejemplos",
                    "Guardar", "Guardar como…", "Imprimir…", "---", "Importar", "Exportar", "---",
                    "Preferencias…", "---",
                    "Cerrar pestaña", "Cerrar ventana", "Salir");
            assertThat(texts(ExportMenu.find(view.menu(MenuId.FILE)).orElseThrow())).containsExactly("Imagen…",
                    "Imagen de la ventana…",
                    "PDF…", "Circuito de Logisim (.circ) (beta)…");
            JMenu importMenu = ImportMenu.find(view.menu(MenuId.FILE)).orElseThrow();
            assertThat(texts(importMenu)).containsExactly("Componente…", "Tabla de verdad desde Excel/CSV…",
                    "Memoria desde archivo…", "Circuito de Logisim (.circ) (beta)…", "Verilog (beta)…");
            assertThat(view.shortcutActions().get("file.importTruthTable"))
                    .isSameAs(importMenu.getItem(1).getAction());
            assertThat(texts(view.menu(MenuId.EDIT)))
                    .containsSubsequence("Deshacer", "Rehacer", "Cortar", "Copiar", "Pegar",
                    "Copiar captura", "Crear componente desde selección…", "Actualizar componente…");
        } finally {
            view.dispose();
        }
    }

    @Test
    void theEditMenuOffersTheFindItemsWithCtrlFAndF3() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            assertThat(texts(view.menu(MenuId.EDIT))).containsSubsequence("Seleccionar todo", "---", "Buscar…",
                    "Buscar siguiente", "Buscar anterior");
            assertThat(view.shortcutActions().get("edit.find").getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F, ShortcutCatalog.menuMask()));
            assertThat(view.shortcutActions().get("edit.findNext").getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0));
            assertThat(view.shortcutActions().get("edit.findPrevious").getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F3, InputEvent.SHIFT_DOWN_MASK));
            assertThat(view.shortcutActions().get("edit.find").getValue(Action.SMALL_ICON)).isNotNull();
        } finally {
            view.dispose();
        }
    }

    @Test
    void theViewMenuIsShortWithItsSubmenusInPlace() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            JMenu viewMenu = view.menu(MenuId.VIEW);
            assertThat(texts(viewMenu)).containsExactly("Paneles", "---", "Zoom", "Cuadrícula y guías", "Mostrar",
                    "---", "Lupa", "Mirar adentro", "---", "Modo presentación (pantalla completa)", "Presentar");
            assertThat(texts(submenu(viewMenu, MenuSlot.PANELS))).containsExactly("Árbol del circuito", "Paleta",
                    "Propiedades", "Problemas", "Notas", "Mapa de memoria", "---", "Formas de onda");
            assertThat(texts(submenu(viewMenu, MenuSlot.ZOOM))).containsExactly("Acercar", "Alejar", "Zoom 100 %",
                    "Ver todo el circuito", "Zoom a la selección", "---", "Escribir el zoom…", "Centrar circuito");
            assertThat(texts(submenu(viewMenu, MenuSlot.GRID_AND_GUIDES))).containsExactly("Cuadrícula", "Ajustar",
                    "Ajustar a", "---", "Mostrar guías", "Agregar guía horizontal", "Agregar guía vertical",
                    "Borrar guías");
            assertThat(texts(submenu(viewMenu, MenuSlot.SHOW))).containsExactly("Valores de los buses",
                    "Resaltar la red al pasar", "Hojas de impresión", "Minimapa");
            assertThat(texts(submenu(viewMenu, MenuSlot.PRESENT))).containsExactly("Presentar lo que hace la IA",
                    "Ritmo de Presentar", "---", "Mostrar los atajos al usarlos");
            assertThat(view.shortcutActions()).containsKeys("view.cycleGrid", "view.snap", "view.snapToParts",
                    "view.snapToGuides", "view.snapToGridLines", "view.showGuides", "view.addHorizontalGuide",
                    "view.addVerticalGuide", "view.clearGuides", "view.showSheets", "view.busValues",
                    "view.highlightNet", "view.minimap", "view.magnifier", "view.lens", "view.aiPresent",
                    "view.presentationMode", "view.showUsedShortcuts");
            assertThat(view.shortcutActions().get("view.snap").getValue(Action.ACCELERATOR_KEY)).isEqualTo(
                    KeyStroke.getKeyStroke(KeyEvent.VK_M, ShortcutCatalog.menuMask() | InputEvent.SHIFT_DOWN_MASK));
            assertThat(view.bottomDock().content()).isPresent();
            assertThat(view.canvas().edgeHandles()).hasSize(8); // rulers, corner, grab; two split grips; arrows; map
        } finally {
            view.dispose();
        }
    }

    @Test
    void theToolsMenuHoldsTheEditorsTools() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            assertThat(texts(view.menu(MenuId.TOOLS))).containsExactly("Selección", "Marco", "Nota adhesiva", "Texto",
                    "Mover vista", "Zoom");
            assertThat(view.shortcutActions()).containsKeys("view.frameTool", "view.stickyNoteTool",
                    "view.textTool");
        } finally {
            view.dispose();
        }
    }

    @Test
    void theEditMenuHasTheProblemItemsRightAfterTheFindItems() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            List<String> edit = texts(view.menu(MenuId.EDIT));
            int find = edit.indexOf("Buscar…");
            assertThat(find).isNotNegative();
            assertThat(edit.subList(find, find + 7)).containsExactly("Buscar…", "Buscar siguiente",
                    "Buscar anterior", "---", "Siguiente problema", "Problema anterior", "---");
        } finally {
            view.dispose();
        }
    }

    @Test
    void theSimulationMenuHasRestartTheFixedStepAndTheStepByStepItemsInOrder() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            assertThat(texts(view.menu(MenuId.SIMULATION)))
                    .containsExactly("Iniciar", "Pausar", "Iniciar o pausar", "Reproducir hacia atrás", "Reiniciar",
                    "Avanzar 10 t", "Tamaño del avance…", "Avanzar al próximo evento",
                    "Avanzar al próximo flanco de reloj", "Avanzar un ciclo de reloj",
                    "Avanzar hasta que cambie", "Guardar historia para volver atrás",
                    "Retroceder al evento anterior", "Retroceder al flanco anterior", "Retroceder un ciclo de reloj",
                    "Retroceder hasta que cambie", "---", "Pausar al detectar cortocircuito", "---",
                    "Seguir simulando en segundo plano");
            assertThat(view.shortcutActions().get("simulation.advance").getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F7, 0));
            assertThat(view.shortcutActions().get("simulation.advanceToClockEdge").getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F7, InputEvent.SHIFT_DOWN_MASK));
            assertThat(view.shortcutActions().get("simulation.advanceClockCycle").getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F7, ShortcutCatalog.menuMask()));
            assertThat(view.shortcutActions().get("simulation.advanceToWireChange").getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F9, 0));
            assertThat(view.shortcutActions().get("simulation.rewindToWireChange").getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F9, InputEvent.SHIFT_DOWN_MASK));
        } finally {
            view.dispose();
        }
    }

    @Test
    void theLogicMenuGathersTheTruthTableTheTwoCircuitsAndKarnaugh() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            assertThat(texts(view.menu(MenuId.LOGIC))).containsExactly("Tabla de verdad…", "---",
                    "Circuito desde tabla de verdad…", "Circuito desde expresiones…", "---", "Practicar Karnaugh…",
                    "---", "Probar la máquina…", "Convertir a circuito…",
                    "¿Qué máquina es?");
            assertThat(view.shortcutActions()).containsKeys("simulation.truthTable", "tools.circuitFromTruthTable",
                    "tools.karnaughPractice", "tools.circuitFromExpressions", "tools.testMachine",
                    "tools.convertMachine", "tools.inferMachine");
        } finally {
            view.dispose();
        }
    }

    @Test
    void installingAndUninstallingEveryExtensionLeavesTheMenusAsTheyWere() {
        EditorView view = new EditorView(openDocument, services.withExtensions(List.of()), NO_WINDOW);
        try {
            List<String> before = menuTree(view);
            List<Runnable> disposers = new java.util.ArrayList<>();
            for (EditorExtension extension : services.extensions()) {
                disposers.add(extension.install(view));
            }
            assertThat(menuTree(view)).isNotEqualTo(before);
            java.util.Collections.reverse(disposers);
            disposers.forEach(Runnable::run);
            assertThat(menuTree(view)).isEqualTo(before);
        } finally {
            view.dispose();
        }
    }

    /** Every menu of the bar with its submenus, one line per entry, indented by depth. */
    private static List<String> menuTree(EditorView view) {
        List<String> lines = new java.util.ArrayList<>();
        for (MenuId id : MenuId.values()) {
            addTree(view.menu(id), "", lines);
        }
        return lines;
    }

    private static void addTree(JMenu menu, String indent, List<String> lines) {
        lines.add(indent + menu.getText());
        for (java.awt.Component child : menu.getMenuComponents()) {
            if (child instanceof JMenu submenu) {
                addTree(submenu, indent + "  ", lines);
            } else {
                lines.add(indent + "  " + (child instanceof javax.swing.JMenuItem item ? item.getText() : "---"));
            }
        }
    }

    @Test
    void theEditMenuKeepsItsGroupsTogether() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            assertThat(texts(view.menu(MenuId.EDIT))).containsExactly("Deshacer", "Rehacer", "---",
                    "Configurar…", "Etiqueta…", "Rotar y espejar", "Borrar", "---",
                    "Cortar", "Copiar", "Pegar", "Duplicar", "Copiar captura", "---",
                    "Seleccionar todo", "---",
                    "Buscar…", "Buscar siguiente", "Buscar anterior", "---",
                    "Siguiente problema", "Problema anterior", "---",
                    "Enmarcar selección", "---",
                    "Crear componente desde selección…", "Actualizar componente…", "Duplicar como otra máquina",
                    "---", "Ordenar circuito", "Ordenar circuito con opciones…", "Los cables siguen al mover",
                    "Dibujar cables");
        } finally {
            view.dispose();
        }
    }

    @Test
    void thePanelItemsAreChecksThatFollowTheirPanelWhateverOpensOrClosesIt() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            JMenu panels = submenu(view.menu(MenuId.VIEW), MenuSlot.PANELS);
            List<JMenuItem> items = Arrays.stream(panels.getMenuComponents())
                    .filter(JMenuItem.class::isInstance).map(JMenuItem.class::cast).toList();
            assertThat(items).hasSize(7).allMatch(JCheckBoxMenuItem.class::isInstance);
            JMenuItem properties = itemNamed(panels, "Propiedades");
            JMenuItem problems = itemNamed(panels, "Problemas");

            view.inspector().showTab(InspectorPanel.PROBLEMS);
            assertThat(problems.isSelected()).isTrue();
            assertThat(properties.isSelected()).isFalse();

            view.inspector().showTab(InspectorPanel.PROPERTIES);
            assertThat(properties.isSelected()).isTrue();
            assertThat(problems.isSelected()).isFalse();

            view.inspector().close(); // the panel's own ✕
            assertThat(properties.isSelected()).isFalse();
            assertThat(problems.isSelected()).isFalse();
        } finally {
            view.dispose();
        }
    }

    @Test
    void theToolsAreRadioItemsThatFollowTheActiveToolChosenAnyWay() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            JMenu tools = view.menu(MenuId.TOOLS);
            assertThat(Arrays.stream(tools.getMenuComponents()).filter(JMenuItem.class::isInstance))
                    .hasSize(6).allMatch(JRadioButtonMenuItem.class::isInstance);
            assertThat(itemNamed(tools, "Selección").isSelected()).isTrue();

            Object zoomKey = view.canvas().getInputMap(JComponent.WHEN_FOCUSED)
                    .get(KeyStroke.getKeyStroke(KeyEvent.VK_Z, 0));
            view.canvas().getActionMap().get(zoomKey).actionPerformed(
                    new java.awt.event.ActionEvent(view.canvas(), java.awt.event.ActionEvent.ACTION_PERFORMED, ""));
            assertThat(itemNamed(tools, "Zoom").isSelected()).as("Z on the canvas").isTrue();
            assertThat(itemNamed(tools, "Selección").isSelected()).isFalse();

            view.shortcutActions().get("view.frameTool").actionPerformed(
                    new java.awt.event.ActionEvent(view.canvas(), java.awt.event.ActionEvent.ACTION_PERFORMED, ""));
            assertThat(itemNamed(tools, "Marco").isSelected()).as("the toolbar's Marco").isTrue();
            assertThat(itemNamed(tools, "Zoom").isSelected()).isFalse();

            view.canvas().useDefaultTool(); // Esc
            assertThat(itemNamed(tools, "Selección").isSelected()).isTrue();
            assertThat(itemNamed(tools, "Marco").isSelected()).isFalse();
        } finally {
            view.dispose();
        }
    }

    private static JMenuItem itemNamed(JMenu menu, String text) {
        return Arrays.stream(menu.getMenuComponents())
                .filter(JMenuItem.class::isInstance).map(JMenuItem.class::cast)
                .filter(item -> text.equals(item.getText()))
                .findFirst().orElseThrow(() -> new AssertionError("no item " + text));
    }

    private static JMenu submenu(JMenu menu, MenuSlot slot) {
        return MenuSlots.find(menu, slot).orElseThrow(() -> new AssertionError("no submenu " + slot));
    }

    @Test
    void theStepControlsAreIconOnlyButtonsNamedByTheirTooltip() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            Action advance = view.shortcutActions().get("simulation.advance");
            Action clockEdge = view.shortcutActions().get("simulation.advanceToClockEdge");
            Action clockCycle = view.shortcutActions().get("simulation.advanceClockCycle");
            assertThat(advance.getValue(Action.LARGE_ICON_KEY))
                    .isSameAs(Icons.get(StepIcons.ADVANCE, Icons.TOOLBAR_SIZE));
            assertThat(clockEdge.getValue(Action.LARGE_ICON_KEY))
                    .isSameAs(Icons.get(StepIcons.CLOCK_EDGE, Icons.TOOLBAR_SIZE));
            assertThat(clockCycle.getValue(Action.LARGE_ICON_KEY))
                    .isSameAs(Icons.get(StepIcons.CLOCK_CYCLE, Icons.TOOLBAR_SIZE));
            for (Action action : List.of(advance, clockEdge, clockCycle)) {
                AbstractButton button = Arrays.stream(view.toolBar().getComponents())
                        .filter(AbstractButton.class::isInstance)
                        .map(AbstractButton.class::cast)
                        .filter(candidate -> candidate.getAction() == action)
                        .findFirst().orElseThrow();
                String name = (String) action.getValue(Action.NAME);
                assertThat(button.getHideActionText()).as(name + ": installed before ActionIcons").isTrue();
                assertThat(button.getIcon()).as(name).isNotNull();
                // E Task 14 appends the shortcut: «Avanzar al próximo evento (F7)».
                assertThat(button.getToolTipText()).startsWith(name);
            }
        } finally {
            view.dispose();
        }
    }

    /**
     * The toolbar buttons of the newer features sit grouped by meaning (the user, 2026-11-08): the capture button right
     * after Guardar, «Formas de onda» right after the speed selector, and «Presentar lo que hace la IA» then «Modo
     * presentación» at the end of the left side, after a separator.
     */
    @Test
    void theNewToolbarButtonsAreGroupedByMeaning() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            List<java.awt.Component> bar = Arrays.stream(view.toolBar().getComponents())
                    .filter(child -> !"toolbarOverflow".equals(child.getName())
                            && !(child instanceof javax.swing.JLabel label && label.getIcon() == null))
                            .toList(); // the » button and the step status label are no controls of their own
            AbstractButton save = buttonOn(view, view.actions().save());
            AbstractButton undo = buttonOn(view, view.actions().undo());
            java.awt.Component capture = bar.stream()
                    .filter(cl.almejo.vsim.ui.toolbar.SplitButton.class::isInstance).findFirst().orElseThrow();
            java.awt.Component speed = bar.stream().filter(javax.swing.JComboBox.class::isInstance)
                    .findFirst().orElseThrow();
            AbstractButton waveforms = buttonOn(view, view.shortcutActions().get("waveforms.toggle"));
            AbstractButton present = buttonOn(view, view.shortcutActions().get("view.aiPresent"));
            AbstractButton presentation = Arrays.stream(view.toolBar().getComponents())
                    .filter(javax.swing.JToggleButton.class::isInstance).map(AbstractButton.class::cast)
                    .filter(button -> button.getAction() == null && button.getToolTipText() != null
                            && button.getToolTipText().contains("F11"))
                    .findFirst().orElseThrow();
            assertThat(bar.indexOf(capture)).as("capture after Guardar").isEqualTo(bar.indexOf(save) + 1);
            assertThat(bar.indexOf(undo)).as("capture before the separator before Deshacer")
                    .isEqualTo(bar.indexOf(capture) + 2);
            assertThat(bar.indexOf(waveforms)).as("waveforms after the speed").isEqualTo(bar.indexOf(speed) + 1);
            assertThat(bar.get(bar.indexOf(waveforms) + 1)).as("then the separator of the last group")
                    .isInstanceOf(javax.swing.JToolBar.Separator.class);
            assertThat(bar.indexOf(present)).as("Presentar after the separator").isEqualTo(bar.indexOf(waveforms) + 2);
            assertThat(bar.indexOf(presentation)).as("Modo presentación last, after Presentar")
                    .isEqualTo(bar.indexOf(present) + 1).isEqualTo(bar.size() - 1);
        } finally {
            view.dispose();
        }
    }

    @Test
    void theWaveformsToggleFollowsTheDock() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            Action toggle = view.shortcutActions().get("waveforms.toggle");
            AbstractButton waveforms = buttonOn(view, toggle);
            assertThat(waveforms).isInstanceOf(javax.swing.JToggleButton.class);
            assertThat(waveforms.getIcon()).isNotNull();
            assertThat(waveforms.getHideActionText()).isTrue();
            assertThat(waveforms.getToolTipText()).isEqualTo("Formas de onda");
            assertThat(toggle.getValue(Action.ACCELERATOR_KEY)).as("no shortcut").isNull();
            assertThat(waveforms.isSelected()).isFalse();
            waveforms.doClick(0);
            assertThat(view.bottomDock().isDockShowing()).isTrue();
            assertThat(waveforms.isSelected()).isTrue();
            view.bottomDock().hideDock();
            assertThat(waveforms.isSelected()).as("follows the dock").isFalse();
        } finally {
            view.dispose();
        }
    }

    private static AbstractButton buttonOn(EditorView view, Action action) {
        assertThat(action).isNotNull();
        return Arrays.stream(view.toolBar().getComponents())
                .filter(AbstractButton.class::isInstance)
                .map(AbstractButton.class::cast)
                .filter(candidate -> candidate.getAction() == action)
                .findFirst().orElseThrow();
    }

    @Test
    void theFixedStepTakesF6AndItsSizeFromThePreferences() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            Action step = view.actions().step();
            AbstractButton button = Arrays.stream(view.toolBar().getComponents())
                    .filter(AbstractButton.class::isInstance)
                    .map(AbstractButton.class::cast)
                    .filter(candidate -> candidate.getAction() == step)
                    .findFirst().orElseThrow();
            assertThat(step.getValue(Action.ACCELERATOR_KEY)).isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0));
            assertThat(button.getToolTipText()).startsWith("Avanza la simulación 10 unidades de tiempo (F6)");

            preferences.setStepUnits(100);

            assertThat(step.getValue(Action.NAME)).isEqualTo("Avanzar 100 t");
            assertThat(button.getToolTipText()).startsWith("Avanza la simulación 100 unidades de tiempo (F6)");
            assertThat(view.shortcutActions().get("simulation.stepSize").getValue(Action.ACCELERATOR_KEY)).isNull();
        } finally {
            view.dispose();
        }
    }

    @Test
    void theShortcutsExtensionBindsTheWindowMenuAcceleratorsAndCanvasKeys() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            String name = openDocument.circuitName();
            assertThat(texts(view.menu(MenuId.WINDOW))).containsExactly("Nueva pestaña vacía",
                    "Nueva vista de «" + name + "»", "Nueva vista de «" + name + "» en otra ventana",
                    "Mover el grupo a una ventana nueva", "Plegar / desplegar el grupo", "---", "Pestaña siguiente",
                    "Pestaña anterior", "Cerrar pestaña", "Cerrar los componentes de este circuito",
                    "Reabrir pestaña cerrada", "---", "Dividir", "Siguiente panel", "---", "IA (MCP)…");
            assertThat(view.actions().save().getValue(Action.ACCELERATOR_KEY))
                    .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_S, ShortcutCatalog.menuMask()));
            assertThat(view.canvas().getInputMap(JComponent.WHEN_FOCUSED)
                    .get(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0)))
                    .isEqualTo("shortcut.edit.delete");
        } finally {
            view.dispose();
        }
    }

    @Test
    void theFavoritesAreSharedByTheWindows() {
        EditorView first = new EditorView(openDocument, services, NO_WINDOW);
        EditorView second = new EditorView(openDocument, services, NO_WINDOW);
        try {
            preferences.setPaletteFavorites(List.of("xor", "led"));
            assertThat(first.palette().visibleSections()).startsWith("Favoritos");
            assertThat(second.palette().visibleTypeIds()).startsWith("xor", "led");
        } finally {
            second.dispose();
            first.dispose();
        }
    }

    @Test
    void theRecentComponentsAreSharedByTheWindowsAndComeRightBelowFavorites() {
        EditorView first = new EditorView(openDocument, services, NO_WINDOW);
        EditorView second = new EditorView(openDocument, services, NO_WINDOW);
        try {
            first.canvas().setSize(800, 600);
            first.palette().choose("xor");
            CanvasMouseEvent click = new CanvasMouseEvent(new Point2D.Double(10, 10), new GridPoint(10, 10),
                    first.canvas().viewport().gridToScreen(10, 10), CanvasMouseEvent.PRIMARY, false, false, 1);
            first.canvas().tool().mouseMoved(first.canvas(), click);
            first.canvas().tool().mousePressed(first.canvas(), click);

            assertThat(second.palette().visibleSections()).startsWith("Favoritos", "Recientes");
            assertThat(second.palette().recentEntries()).extracting(entry -> entry.type().id())
                    .containsExactly("xor");
        } finally {
            second.dispose();
            first.dispose();
        }
    }

    @Test
    void quickInsertTakesInsertOnlyOnTheCanvas() {
        EditorView first = new EditorView(openDocument, services, NO_WINDOW);
        try {
            Object binding = first.canvas().getInputMap(JComponent.WHEN_FOCUSED)
                    .get(KeyStroke.getKeyStroke(KeyEvent.VK_INSERT, 0));
            assertThat(first.canvas().getActionMap().get(binding))
                    .isSameAs(first.shortcutActions().get("edit.quickInsert"));
            assertThat(ShortcutCatalog.find("edit.quickInsert").orElseThrow().scope())
                    .isEqualTo(Scope.CANVAS);
        } finally {
            first.dispose();
        }
    }

    @Test
    void disposingEachOfTwoViewsTakesBackExactlyItsListeners() {
        Counts baseline = counts();

        EditorView first = new EditorView(openDocument, services, NO_WINDOW);
        Counts perView = counts().minus(baseline);
        EditorView second = new EditorView(openDocument, services, NO_WINDOW);

        assertThat(perView.library()).as("the extensions follow the library").isPositive();
        assertThat(perView.libraryProblems()).isPositive();
        assertThat(perView.document()).isPositive();
        assertThat(counts()).isEqualTo(baseline.plus(perView, 2));

        second.dispose();
        assertThat(counts()).isEqualTo(baseline.plus(perView, 1));
        first.dispose();
        assertThat(counts()).isEqualTo(baseline);
    }
}
