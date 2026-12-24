package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.actions.AcceleratorTooltip;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.InstructionRequest;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.CpuButtons;
import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import cl.almejo.vsim.ui.paint.CpuButtonsPainter;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

import javax.swing.Action;
import java.awt.event.ActionEvent;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Makes the buttons |◀ ⏸ ▶ ▶| on the face of any CPU part work in every editor view: ⏸ and ▶ are the toolbar's, the
 * arrows search the part's instructions with the strip, Esc and notices of «hasta que cambie un cable», and each
 * button has its tooltip, with the reason when it is off. The parts are found by their painter
 * ({@link CpuButtonsPainter}), never by type.
 */
public final class CpuButtonsExtension implements EditorExtension {

    private static final int FRAME_MILLISECONDS = 50;

    private final Supplier<FrameTicker> tickers;
    private final LongSupplier clock;

    public CpuButtonsExtension() {
        this(() -> FrameTicker.swing(FRAME_MILLISECONDS), System::currentTimeMillis);
    }

    CpuButtonsExtension(Supplier<FrameTicker> tickers, LongSupplier clock) {
        this.tickers = tickers;
        this.clock = clock;
    }

    @Override
    public Runnable install(EditorView view) {
        Teardown teardown = new Teardown();
        WireSearchSession session = new WireSearchSession(WireSearchSession.Engine.of(view.openDocument()),
                new ViewStrip(view), view.historyNotices()::show, tickers.get(), clock);
        teardown.add(session::dispose);
        teardown.add(view.addEscapeClaim(session::going, session::stopByUser));
        teardown.add(view.setCpuButtonPresser((part, control) -> press(view, session, part, control)));
        teardown.add(view.forEachPane(pane -> pane.addToolTipOverride(gridPoint -> toolTip(view, pane,
                gridPoint))));
        return teardown::run;
    }

    private static void press(EditorView view, WireSearchSession session, Component part, Control control) {
        switch (control) {
            case PAUSE -> perform(view.actions().pause());
            case PLAY -> perform(view.actions().start());
            case BACK, NEXT -> search(view.openDocument(), session, part, control == Control.BACK);
        }
    }

    /** As the toolbar's button would: only while it is enabled. */
    private static void perform(Action action) {
        if (action.isEnabled()) {
            action.actionPerformed(new ActionEvent(action, ActionEvent.ACTION_PERFORMED, ""));
        }
    }

    /** Ignored while a search goes on: the engine runs one at a time. */
    private static void search(OpenDocument openDocument, WireSearchSession session, Component part,
                               boolean backward) {
        if (openDocument.netChangeProgress().isEmpty()) {
            session.start(new InstructionRequest(openDocument.flatComponentId(part.id()), name(openDocument, part),
                    backward));
        }
    }

    private static String name(OpenDocument openDocument, Component part) {
        return part.label().isBlank() ? Messages.componentName(openDocument.registry().typeOf(part)) : part.label();
    }

    /** The tooltip of the button under {@code gridPoint} in {@code pane}; the topmost part with one there. */
    private static Optional<String> toolTip(EditorView view, CircuitCanvas pane, Point2D gridPoint) {
        OpenDocument openDocument = view.openDocument();
        List<Component> components = openDocument.document().components();
        for (int index = components.size() - 1; index >= 0; index--) {
            Component part = components.get(index);
            Optional<CpuButtonsPainter> painter = pane.cpuButtonsPainter(part);
            Optional<Control> control = painter.flatMap(found -> CpuButtons.controlAt(found, openDocument, part,
                    gridPoint, pane.viewport().zoom()));
            if (control.isPresent()) {
                return Optional.of(toolTipText(view, pane, part, painter.get(), control.get()));
            }
        }
        return Optional.empty();
    }

    private static String toolTipText(EditorView view, CircuitCanvas pane, Component part, CpuButtonsPainter painter,
                                      Control control) {
        String text = switch (control) {
            case BACK -> Messages.text("cpuButtons.tooltip.back");
            case PAUSE -> AcceleratorTooltip.withKey(view.actions().pause(), Messages.text("cpuButtons.tooltip.pause"));
            case PLAY -> AcceleratorTooltip.withKey(view.actions().start(), Messages.text("cpuButtons.tooltip.play"));
            case NEXT -> Messages.text("cpuButtons.tooltip.next");
        };
        return CpuButtons.offReasonOn(painter, view.openDocument(), pane.displayedSnapshot(), part, control)
                .map(reason -> Messages.format("cpuButtons.tooltip.off", text, Messages.text(reason.messageKey())))
                .orElse(text);
    }
}
