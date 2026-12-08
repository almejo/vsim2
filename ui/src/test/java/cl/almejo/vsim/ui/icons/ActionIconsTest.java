package cl.almejo.vsim.ui.icons;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.actions.EditorActions;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.library.TemplateIcons;
import cl.almejo.vsim.ui.stepping.StepIcons;
import cl.almejo.vsim.ui.export.ExportIcons;
import cl.almejo.vsim.ui.wiring.TidyIcons;
import cl.almejo.vsim.ui.waveform.WaveformIcons;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JMenuItem;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

class ActionIconsTest {

    private OpenDocument openDocument;
    private EditorView view;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorServices services = EditorServices.of(PainterRegistry.standard(), ColorScheme.LIGHT)
                .withExtensions(List.of(new ActionIcons()));
        view = new EditorView(openDocument, services, NO_WINDOW);
    }

    @AfterEach
    void close() {
        view.dispose();
        openDocument.close();
    }

    private static List<AbstractButton> toolbarButtons(EditorView target) {
        return Arrays.stream(target.toolBar().getComponents())
                .filter(AbstractButton.class::isInstance)
                .map(AbstractButton.class::cast)
                .filter(button -> button.getAction() != null)
                .toList();
    }

    private static AbstractButton toolbarButton(EditorView target, Action action) {
        return toolbarButtons(target).stream().filter(button -> button.getAction() == action).findFirst().orElseThrow();
    }

    @Test
    void everyIconFileIsUsedAndEveryUsedNameHasAFile() throws IOException {
        TreeSet<String> used = new TreeSet<>(ActionIcons.iconNames(view).values());
        used.addAll(TemplateIcons.names());
        used.add(EditorActions.SPEED_ICON);
        used.addAll(WaveformIcons.names());
        used.addAll(StepIcons.names());
        used.addAll(ExportIcons.names());
        used.addAll(cl.almejo.vsim.ui.capture.CaptureIcons.names());
        used.addAll(cl.almejo.vsim.ui.wiring.WireModeIcons.names());
        used.add("wire"); // the Propiedades card of a wire (PropertiesPanel); the Cable tool that also used it is gone
        used.addAll(TidyIcons.names());
        used.addAll(cl.almejo.vsim.ui.frames.FrameIcons.names());
        used.addAll(cl.almejo.vsim.ui.sticky.StickyNoteIcons.names());
        used.addAll(cl.almejo.vsim.ui.labels.TextToolIcons.names());
        used.addAll(cl.almejo.vsim.ui.memory.MemoryIcons.names());
        used.addAll(cl.almejo.vsim.ui.wiring.WiresFollowIcons.names());
        used.addAll(cl.almejo.vsim.ui.busvalues.BusValuesIcons.names());
        used.addAll(cl.almejo.vsim.ui.magnifier.MagnifierIcons.names());
        used.addAll(cl.almejo.vsim.ui.lens.LensIcons.names());
        used.addAll(cl.almejo.vsim.ui.sheets.SheetsIcons.names());
        used.addAll(cl.almejo.vsim.ui.snap.SnapIcons.names());
        used.addAll(cl.almejo.vsim.ui.print.PrintIcons.names());
        used.addAll(cl.almejo.vsim.ui.ai.present.PresentationIcons.names());
        used.addAll(cl.almejo.vsim.ui.fullscreen.FullScreenIcons.names());
        used.addAll(cl.almejo.vsim.ui.ai.AiIcons.names());
        used.addAll(cl.almejo.vsim.ui.inline.InlineIcons.names());
        used.addAll(cl.almejo.vsim.ui.search.FindIcons.names());
        used.addAll(cl.almejo.vsim.ui.appearance.ShapeEditorIcons.names());
        used.addAll(cl.almejo.vsim.ui.panels.ParameterIcons.names());
        used.addAll(cl.almejo.vsim.ui.window.InspectorPanel.iconNames());
        used.add(cl.almejo.vsim.ui.whatsnew.TutorialExtension.ICON); // the right panel's «Primeros pasos» section
        used.add(cl.almejo.vsim.ui.karnaugh.TableImportPanel.HINT_ICON);
        used.add("netcard-pin"); // the red 📌 of the signal card (netcard.SignalCard, package-private)
        assertThat(used).containsExactlyElementsOf(IconsTest.iconNames());
    }

    @Test
    void actionsGetSmallIconsForMenusAndLargeOnesForTheToolbar() {
        for (Map.Entry<Action, String> entry : ActionIcons.iconNames(view).entrySet()) {
            assertThat(entry.getKey().getValue(Action.SMALL_ICON)).as(entry.getValue())
                    .isSameAs(Icons.get(entry.getValue(), Icons.MENU_SIZE));
            assertThat(entry.getKey().getValue(Action.LARGE_ICON_KEY)).as(entry.getValue())
                    .isSameAs(Icons.get(entry.getValue(), Icons.TOOLBAR_SIZE));
        }
        JMenuItem saveItem = new JMenuItem(view.actions().save());
        assertThat(saveItem.getIcon()).isSameAs(Icons.get("save", Icons.MENU_SIZE));
    }

    @Test
    void toolbarButtonsShowOnlyTheirIconAndNameTheActionInTheTooltip() {
        assertThat(toolbarButtons(view)).isNotEmpty();
        for (AbstractButton button : toolbarButtons(view)) {
            String name = String.valueOf(button.getAction().getValue(Action.NAME));
            assertThat(button.getIcon()).as(name).isSameAs(button.getAction().getValue(Action.LARGE_ICON_KEY));
            assertThat(button.getHideActionText()).as(name).isTrue();
            assertThat(button.getText()).as(name).isNullOrEmpty();
            assertThat(button.getToolTipText()).as(name).isNotBlank();
        }
        assertThat(toolbarButton(view, view.actions().save()).getToolTipText())
                .isEqualTo(view.actions().save().getValue(Action.NAME));
    }

    @Test
    void theUndoTooltipFollowsTheNameOfTheStepItWouldUndo() {
        AbstractButton undo = toolbarButton(view, view.actions().undo());
        String before = undo.getToolTipText();
        place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
        assertThat(undo.getToolTipText()).isEqualTo(view.actions().undo().getValue(Action.NAME))
                .isNotEqualTo(before);
    }

    @Test
    void theReturnedRemovalStopsFollowingNames() {
        EditorView plain = new EditorView(openDocument,
                EditorServices.of(PainterRegistry.standard(), ColorScheme.LIGHT), NO_WINDOW);
        try {
            Runnable removal = new ActionIcons().install(plain);
            AbstractButton undo = toolbarButton(plain, plain.actions().undo());
            removal.run();
            String before = undo.getToolTipText();
            place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
            assertThat(plain.actions().undo().getValue(Action.NAME)).isNotEqualTo(before);
            assertThat(undo.getToolTipText()).isEqualTo(before);
        } finally {
            plain.dispose();
        }
    }
}
