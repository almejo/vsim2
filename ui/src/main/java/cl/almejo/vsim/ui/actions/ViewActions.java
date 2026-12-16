package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.tools.PanTool;
import cl.almejo.vsim.ui.tools.ZoomTool;

import javax.swing.Action;
import java.util.function.Consumer;

/** The actions of Herramientas and Ver that choose a tool or move the view: the tools, the zoom and the centring. */
record ViewActions(Action selectTool, Action panTool, Action zoomTool, Action zoomIn, Action zoomOut,
                   Action zoomReset, Action zoomToFit, Action zoomToSelection, Action centerView) {

    /** Runs a zoom on the content the view shows instead of its panes when there is one, else on the active pane. */
    @FunctionalInterface
    interface ZoomRunner {
        void run(Consumer<ContentZoom> onContent, Consumer<CircuitCanvas> onPane);
    }

    static ViewActions create(ToolChoice toolChoice, ZoomRunner zoom, Runnable zoomToCircuit,
                              Runnable zoomToSelected) {
        Action zoomTool = CatalogActions.plain("action.toolZoom", () -> toolChoice.choose(ZoomTool::new));
        zoomTool.putValue(Action.SHORT_DESCRIPTION, Messages.text("tooltip.toolZoom"));
        return new ViewActions(
                CatalogActions.plain("action.toolSelect", toolChoice::useDefault),
                CatalogActions.plain("action.toolPan", () -> toolChoice.choose(PanTool::new)),
                zoomTool,
                CatalogActions.withKey("action.zoomIn", "view.zoomIn",
                        () -> zoom.run(ContentZoom::zoomIn, CircuitCanvas::zoomIn)),
                CatalogActions.withKey("action.zoomOut", "view.zoomOut",
                        () -> zoom.run(ContentZoom::zoomOut, CircuitCanvas::zoomOut)),
                CatalogActions.withKey("action.zoomReset", "view.zoomReset",
                        () -> zoom.run(ContentZoom::resetZoom, CircuitCanvas::resetZoom)),
                zoomToFitAction(zoom, zoomToCircuit),
                zoomToSelectionAction(zoomToSelected),
                CatalogActions.plain("action.centerView",
                        () -> zoom.run(ContentZoom::center, CircuitCanvas::centerCircuit)));
    }

    private static Action zoomToFitAction(ZoomRunner zoom, Runnable zoomToCircuit) {
        Action action = CatalogActions.plain("action.zoomToFit",
                () -> zoom.run(ContentZoom::zoomToFit, pane -> zoomToCircuit.run()));
        AcceleratorTooltip.install(action, () -> Messages.text("tooltip.zoomToFit"));
        return action;
    }

    private static Action zoomToSelectionAction(Runnable zoomToSelected) {
        Action action = CatalogActions.plain("action.zoomToSelection", zoomToSelected);
        AcceleratorTooltip.install(action, () -> Messages.text("tooltip.zoomToSelection"));
        Actions.disabledBecause(action, () -> Messages.text("reason.needsSelection"));
        return action;
    }
}
