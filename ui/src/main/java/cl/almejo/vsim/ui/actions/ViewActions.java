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
        Action zoomTool = Actions.of(Messages.text("action.toolZoom"), () -> toolChoice.choose(ZoomTool::new));
        zoomTool.putValue(Action.SHORT_DESCRIPTION, Messages.text("tooltip.toolZoom"));
        return new ViewActions(
                Actions.of(Messages.text("action.toolSelect"), toolChoice::useDefault),
                Actions.of(Messages.text("action.toolPan"), () -> toolChoice.choose(PanTool::new)),
                zoomTool,
                NamedActions.withKey("action.zoomIn", "view.zoomIn",
                        () -> zoom.run(ContentZoom::zoomIn, CircuitCanvas::zoomIn)),
                NamedActions.withKey("action.zoomOut", "view.zoomOut",
                        () -> zoom.run(ContentZoom::zoomOut, CircuitCanvas::zoomOut)),
                NamedActions.withKey("action.zoomReset", "view.zoomReset",
                        () -> zoom.run(ContentZoom::resetZoom, CircuitCanvas::resetZoom)),
                zoomToFitAction(zoom, zoomToCircuit),
                zoomToSelectionAction(zoomToSelected),
                Actions.of(Messages.text("action.centerView"),
                        () -> zoom.run(ContentZoom::center, CircuitCanvas::centerCircuit)));
    }

    private static Action zoomToFitAction(ZoomRunner zoom, Runnable zoomToCircuit) {
        Action action = Actions.of(Messages.text("action.zoomToFit"),
                () -> zoom.run(ContentZoom::zoomToFit, pane -> zoomToCircuit.run()));
        AcceleratorTooltip.install(action, () -> Messages.text("tooltip.zoomToFit"));
        return action;
    }

    private static Action zoomToSelectionAction(Runnable zoomToSelected) {
        Action action = Actions.of(Messages.text("action.zoomToSelection"), zoomToSelected);
        AcceleratorTooltip.install(action, () -> Messages.text("tooltip.zoomToSelection"));
        Actions.disabledBecause(action, () -> Messages.text("reason.needsSelection"));
        return action;
    }
}
