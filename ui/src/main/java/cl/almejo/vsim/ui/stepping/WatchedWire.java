package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.ProbeTarget;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.ui.actions.StepReasons.WireChoice;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.canvas.TopLevelNets;
import cl.almejo.vsim.ui.netcard.NetSummaries;
import cl.almejo.vsim.ui.waveform.ProbeNames;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The wire «Avanzar / Retroceder hasta que cambie» watches (spec 2026-12-16-hasta-que-cambie-un-cable §3.1): the
 * selected wire (several wires of one net count as one), else the last one searched while it still exists, so a click
 * on a switch between two searches does not lose it. Pure: it reads the selection and the document, nothing else.
 */
public sealed interface WatchedWire {

    /**
     * A wire to watch. {@code wire} is the one to remember as the last searched; {@code netId} the net as the
     * simulation names it (under the instance's path in a body tab); {@code name} what the waveforms would call it;
     * {@code driven} whether an output touches its net.
     */
    record Chosen(ElementId wire, String netId, String name, boolean driven) implements WatchedWire {
        public Chosen {
            Objects.requireNonNull(wire, "wire");
            Objects.requireNonNull(netId, "netId");
            Objects.requireNonNull(name, "name");
        }
    }

    /** No wire to watch, and why. */
    record Missing(WireChoice choice) implements WatchedWire {
        public Missing {
            if (choice == WireChoice.CHOSEN) {
                throw new IllegalArgumentException("a missing wire has a reason");
            }
        }
    }

    /**
     * @param mergedNets the top-level nets as the canvas keeps them cached ({@code canvas.highlights().topLevelNets});
     *                   asked only when wires of several nets are selected, because flattening a large circuit is slow
     */
    static WatchedWire of(Selection selection, Optional<ElementId> lastSearched, OpenDocument openDocument,
                          Supplier<TopLevelNets> mergedNets) {
        if (openDocument.isBody() && openDocument.contextPath().isEmpty()) {
            return new Missing(WireChoice.NO_VALUES);
        }
        List<ElementId> wires = selection.ids().stream().filter(id -> isInACircuit(id, openDocument)).toList();
        if (wires.isEmpty()) {
            return lastSearched.filter(id -> isInACircuit(id, openDocument))
                    .map(id -> chosen(id, openDocument)).orElseGet(() -> new Missing(WireChoice.NO_WIRE));
        }
        Set<String> nets = wires.stream().map(id -> netIdOf(id, openDocument)).collect(Collectors.toSet());
        if (nets.size() > 1 && !oneNetOfTheSimulation(nets, mergedNets.get())) {
            return new Missing(WireChoice.DIFFERENT_NETS);
        }
        return chosen(wires.get(0), openDocument);
    }

    private static WatchedWire chosen(ElementId wire, OpenDocument openDocument) {
        String name = ProbeNames.defaultName(new ProbeTarget.WireTarget(wire), openDocument.document(),
                openDocument.netlist(), openDocument.registry());
        return new Chosen(wire, simulationNet(netIdOf(wire, openDocument), openDocument), name,
                NetSummaries.isDriven(openDocument, wire));
    }

    /** A wire of the document that its netlist already has (a deleted one, or a part, is no wire to watch). */
    private static boolean isInACircuit(ElementId id, OpenDocument openDocument) {
        return openDocument.document().wire(id).isPresent() && openDocument.netlist().netForWire(id).isPresent();
    }

    private static String netIdOf(ElementId wire, OpenDocument openDocument) {
        return openDocument.netlist().netForWire(wire).orElseThrow().id().value();
    }

    /** The net as the simulation names it: a body tab shows the values of its instance, under that path. */
    private static String simulationNet(String netId, OpenDocument openDocument) {
        return openDocument.contextPath().map(path -> InstancePath.child(path, netId)).orElse(netId);
    }

    /** Top-level nets a template's pass-through joins are one net to the engine ({@link TopLevelNets}). */
    private static boolean oneNetOfTheSimulation(Set<String> nets, TopLevelNets merged) {
        return nets.stream().map(merged::rootOf).distinct().count() == 1;
    }
}
