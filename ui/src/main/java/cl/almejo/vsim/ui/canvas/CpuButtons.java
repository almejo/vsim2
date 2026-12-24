package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.simulation.InstructionRequest;
import cl.almejo.vsim.core.simulation.NetChangeProgress;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Look;
import cl.almejo.vsim.ui.paint.CpuButtonsPainter;
import cl.almejo.vsim.ui.paint.PartTransform;

import java.awt.geom.Point2D;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * What the buttons of the CPU parts of one place show, as of one look at its simulation: which one is lit and which
 * are off, and why. Equal values look the same, so a canvas paints again when it changes.
 *
 * @param running          whether the snapshot says the simulation runs (a search counts as running)
 * @param playingBackward  whether the history is playing backwards: no button is lit then
 * @param historyOn        whether the circuit keeps a history to go back in
 * @param somethingEarlier whether the history keeps something earlier than where the simulation stands
 * @param context          in a component's tab, the instance whose values it shows; empty elsewhere
 * @param valuesShown      false only in a component's tab «Sin valores», where nothing is simulated
 * @param searching        whether any search goes on: a CPU's instruction or a wire's change
 * @param instruction      the instruction search going on, if it is one
 */
public record CpuButtons(boolean running, boolean playingBackward, boolean historyOn, boolean somethingEarlier,
                         Optional<String> context, boolean valuesShown, boolean searching,
                         Optional<InstructionRequest> instruction) {

    /** Why a button is off; {@link #messageKey()} says it in the tooltip. */
    public enum OffReason {
        NO_VALUES("inside.noValuesHint"),
        STOPPED("cpuButtons.off.stopped"),
        HISTORY_OFF("cpuButtons.off.historyOff"),
        NOTHING_EARLIER("cpuButtons.off.nothingEarlier");

        private final String messageKey;

        OffReason(String messageKey) {
            this.messageKey = messageKey;
        }

        public String messageKey() {
            return messageKey;
        }
    }

    /** The state of {@code openDocument}'s buttons with {@code snapshot} shown; EDT. */
    public static CpuButtons of(OpenDocument openDocument, SimulationSnapshot snapshot) {
        Optional<NetChangeProgress> progress = openDocument.netChangeProgress();
        return new CpuButtons(snapshot.running(), openDocument.playingBackward(), openDocument.keepsHistory(),
                openDocument.latestHistory().canRewind(), openDocument.contextPath(),
                !openDocument.isBody() || openDocument.contextPath().isPresent(), progress.isPresent(),
                progress.map(NetChangeProgress::request)
                        .filter(InstructionRequest.class::isInstance).map(InstructionRequest.class::cast));
    }

    /**
     * The button of the CPU part {@code component}, painted by {@code painter}, under {@code gridPosition} on a canvas
     * shown at {@code zoom}; off ones included.
     */
    public static Optional<Control> controlAt(CpuButtonsPainter painter, OpenDocument openDocument,
                                              Component component, Point2D gridPosition, double zoom) {
        ComponentType type = openDocument.registry().typeOf(component);
        return painter.controlAt(type, component.parameters(), component.orientation(),
                PartTransform.toLocal(type, component, gridPosition), zoom);
    }

    /**
     * Why {@code control} of the CPU part {@code component}, painted by {@code painter}, is off now in
     * {@code openDocument}; empty when it works.
     */
    public static Optional<OffReason> offReasonNow(CpuButtonsPainter painter, OpenDocument openDocument,
                                                   Component component, Control control) {
        SimulationSnapshot snapshot = openDocument.latestSnapshot();
        return of(openDocument, snapshot).offReason(control,
                painter.stopped(snapshot.componentState(component.id().value())));
    }

    /** {@code part} as the simulation names it in this place. */
    public String flatId(ElementId part) {
        return context.map(path -> InstancePath.child(path, part.value())).orElse(part.value());
    }

    /**
     * Why {@code control} of a CPU that is {@code stopped} by a problem or not is off; empty when it works. ⏸ and ▶
     * always work.
     */
    public Optional<OffReason> offReason(Control control, boolean stopped) {
        boolean arrow = control == Control.BACK || control == Control.NEXT;
        if (!arrow) {
            return Optional.empty();
        }
        if (!valuesShown) {
            return Optional.of(OffReason.NO_VALUES);
        }
        if (control == Control.NEXT) {
            return stopped ? Optional.of(OffReason.STOPPED) : Optional.empty();
        }
        if (!historyOn) {
            return Optional.of(OffReason.HISTORY_OFF);
        }
        return somethingEarlier ? Optional.empty() : Optional.of(OffReason.NOTHING_EARLIER);
    }

    /** What the buttons of the CPU {@code flatId}, {@code stopped} or not, show. */
    public Look lookFor(String flatId, boolean stopped) {
        Set<Control> off = EnumSet.noneOf(Control.class);
        for (Control control : Control.values()) {
            offReason(control, stopped).ifPresent(reason -> off.add(control));
        }
        return new Look(litFor(flatId), off);
    }

    /** ⏸ paused, ▶ running, an arrow while its CPU is looked for; none while another search or a playback goes. */
    private Optional<Control> litFor(String flatId) {
        if (!valuesShown || playingBackward) {
            return Optional.empty();
        }
        if (searching) {
            return instruction.filter(request -> request.componentId().equals(flatId))
                    .map(request -> request.backward() ? Control.BACK : Control.NEXT);
        }
        return Optional.of(running ? Control.PLAY : Control.PAUSE);
    }
}
