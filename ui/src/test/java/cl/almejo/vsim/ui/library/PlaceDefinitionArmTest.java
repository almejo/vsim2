package cl.almejo.vsim.ui.library;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.tools.TestToolContext;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.panes.CanvasPanes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static org.assertj.core.api.Assertions.assertThat;

/** {@link PlaceDefinitionTool#arm}: the tools of every pane of a split window share what was settled. */
class PlaceDefinitionArmTest {

    private final DefinitionBundle bundle = DefinitionBundle.of(ExampleDefinitions.doubleInverter(),
            id -> Optional.of(ExampleDefinitions.inverter()));

    @Test
    void theCancelIsToldOnceWhicheverPaneToolEndsFirstAndNeverAfterPlacing() {
        OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorView view = new EditorView(openDocument, EditorServices.of(PainterRegistry.standard(),
                ColorScheme.LIGHT), NO_WINDOW);
        try (TestToolContext context = new TestToolContext(openDocument)) {
            CanvasPanes panes = view.canvasPanes();
            panes.setSize(800, 300);
            panes.split(CanvasPanes.Orientation.VERTICAL, 0.5);
            panes.doLayout();

            PlaceDefinitionTool.arm(view, bundle, PlaceDefinitionTool.Extras.of("command.convertMachine", "Hint",
                    "Nothing was added", PlaceDefinitionTool.AfterPlacing.STAY));
            List<PlaceDefinitionTool> tools = view.panes().stream()
                    .map(pane -> (PlaceDefinitionTool) pane.tool()).toList();
            assertThat(tools).hasSize(2);
            tools.get(1).deactivated(context);
            tools.get(0).deactivated(context);
            assertThat(context.notices).containsExactly("Nothing was added");

            PlaceDefinitionTool.arm(view, bundle, PlaceDefinitionTool.Extras.of("command.convertMachine", "Hint",
                    "Again", PlaceDefinitionTool.AfterPlacing.STAY));
            List<PlaceDefinitionTool> second = view.panes().stream()
                    .map(pane -> (PlaceDefinitionTool) pane.tool()).toList();
            second.get(0).mousePressed(context, TestToolContext.at(10, 10));
            second.get(0).deactivated(context);
            second.get(1).deactivated(context);
            assertThat(context.notices).containsExactly("Nothing was added");
        } finally {
            view.dispose();
            openDocument.close();
        }
    }
}
