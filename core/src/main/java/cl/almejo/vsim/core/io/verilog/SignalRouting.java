package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.placement.GridOccupancy;
import cl.almejo.vsim.core.io.placement.WireRouter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static cl.almejo.vsim.core.io.verilog.GridDistances.distance;
import static cl.almejo.vsim.core.io.verilog.GridDistances.distanceTo;
import static cl.almejo.vsim.core.io.verilog.GridDistances.grown;
import static cl.almejo.vsim.core.io.verilog.GridDistances.length;

/**
 * The wires of one try of the Verilog layout: each signal's consumers joined to the nearest point its net already
 * has, by a simple wire ({@link SimplePaths}), a searched one, or one through a few other wires ({@link RipUp});
 * the consumers left without a wire get a tunnel ({@link TunnelPlacer}). Every search is bounded, and so is the try.
 */
final class SignalRouting {

    /**
     * How far around its two pins a wire's search may go on the first pass: a pin with no way nearby costs little
     * (a search over the whole drawing took minutes on an 8-bit ALU in gates).
     */
    private static final int NEAR_MARGIN = 6;
    /** The same on the second pass, for the few pins the first left without a wire. */
    private static final int FAR_MARGIN = 24;
    /**
     * The most places one wire's search may look at before the pin takes a tunnel. The longest search of the
     * fixtures looks at about 43 000 (an 8-bit ALU in gates); a long wire across a 32-bit design in gates looked at up
     * to 400 000, the old limit, and hundreds of them took the import past twenty minutes.
     */
    private static final int MOST_STATES_PER_WIRE = 60_000;
    /**
     * The most places all the wire searches of one attempt may look at; past it every wire still to draw is a
     * straight or Z-shaped one, or a tunnel, so the import always ends (an 8-bit ALU in gates spends about 1.3
     * million).
     */
    private static final int MOST_ROUTING_STATES = 8_000_000;
    /**
     * A pin farther than this from every point of its net gets its wire only when a straight or Z-shaped one is free,
     * else a tunnel: a wire searched for over several screens is hard to follow, slow to find, and takes the tracks
     * other wires need. The longest wire searched for in the fixtures is 349 units long (an 8-bit ALU in gates, 501
     * units wide); a 32-bit design in gates, 1 500 units wide, had hundreds of 400 to 1 700, most of which found no
     * way anyway.
     */
    private static final int LONGEST_SEARCHED_WIRE = 400;

    /**
     * How a try routes: when a wire is worse than a tunnel ({@code tunnelRule}); the signals a try before had to
     * tunnel, routed first; whether a wire with no free way may take back other wires; whether the try stops at its
     * first tunnel (a try with more room follows).
     */
    record Rules(VerilogLayout.TunnelRule tunnelRule, Set<Integer> routedFirst, boolean wiresMayTakeBack,
                 boolean stopsAtTheFirstTunnel) {
    }

    /**
     * A wire looked for, or empty; and whether it costs more than a tunnel is worth: it would be longer than
     * {@value #LONGEST_SEARCHED_WIRE}, its search gave up at its budget, or the attempt has spent its whole budget for
     * wires. A wider search, or one through other wires, would cost more still, so the pin gets a tunnel right away.
     */
    private record Searched(Optional<List<GridPoint>> path, boolean tooCostly) {
        static final Searched TOO_COSTLY = new Searched(Optional.empty(), true);
    }

    private final ColumnsAndRows placement;
    private final List<BusGlue.Signal> signals;
    private final LayoutDrawing drawing;
    private final Rules rules;
    private final Runnable checkCancelled;
    private final SimplePaths simplePaths;
    private final RipUp ripUp;
    private final TunnelPlacer tunnels;
    /** The consumers that got a tunnel, by signal. */
    private final Map<Integer, List<BusGlue.Endpoint>> tunnelled = new LinkedHashMap<>();
    /** Whether this try stopped at its first tunnel ({@link Rules#stopsAtTheFirstTunnel()}). */
    private boolean gaveUp;
    /** The places the wire searches of this try have looked at (not the tunnels' short wires). */
    private long wireStates;

    /**
     * The wires of {@code placement}'s signals on {@code drawing}, under {@code rules}; the tunnels by the placer
     * {@code tunnelsFor} gives for this routing's rip-up.
     */
    SignalRouting(ColumnsAndRows placement, LayoutDrawing drawing, Rules rules,
                  Function<RipUp, TunnelPlacer> tunnelsFor, Runnable checkCancelled) {
        this.placement = placement;
        this.signals = placement.signals();
        this.drawing = drawing;
        this.rules = rules;
        this.checkCancelled = checkCancelled;
        this.simplePaths = new SimplePaths(drawing, placement);
        this.ripUp = new RipUp(drawing, tunnelled::containsKey, this::routeSignal);
        this.tunnels = tunnelsFor.apply(ripUp);
    }

    /** The consumers that got a tunnel, by signal. */
    Map<Integer, List<BusGlue.Endpoint>> tunnelled() {
        return tunnelled;
    }

    /** The tunnels of the consumers left without a wire. */
    TunnelPlacer tunnels() {
        return tunnels;
    }

    /** Whether this try stopped at its first tunnel. */
    boolean gaveUp() {
        return gaveUp;
    }

    /**
     * The signals going right first, the shortest first, then the ones going back (a register's output to the
     * logic before it); on a small module's retry, the signals the try before had to tunnel come first. Each
     * consumer is joined to the nearest point its net already has ({@link #routeSignal}).
     */
    void route() {
        List<Integer> order = new ArrayList<>();
        for (int signal = 0; signal < signals.size(); signal++) {
            order.add(signal);
        }
        order.sort(Comparator.comparing((Integer signal) -> !rules.routedFirst().contains(signal))
                .thenComparing(signal -> goesBackAnywhere(signals.get(signal)))
                .thenComparingInt(signal -> span(signals.get(signal))));
        for (int signal : order) {
            routeSignal(signal);
            if (!tunnelled.isEmpty() && rules.stopsAtTheFirstTunnel()) {
                gaveUp = true;
                return;
            }
        }
    }

    /** Whether a wire of {@code signal} goes back to a part before its driver. */
    private boolean goesBackAnywhere(BusGlue.Signal signal) {
        GridPoint driver = placement.pinPoint(signal.driver());
        return signal.consumers().stream().anyMatch(consumer -> SimplePaths.goesBack(placement.pinPoint(consumer),
                driver));
    }

    private int span(BusGlue.Signal signal) {
        GridPoint driver = placement.pinPoint(signal.driver());
        return signal.consumers().stream().mapToInt(consumer -> distance(driver, placement.pinPoint(consumer))).max()
                .orElse(0);
    }

    /**
     * The order of a signal's consumers: the ones ahead nearest first, so the wire is a trunk with taps; the ones
     * behind farthest first, so the first loop under the parts runs the whole way and the others only drop to it.
     */
    private static int routingDistance(GridPoint point, GridPoint driver) {
        int distance = distance(driver, point);
        return SimplePaths.goesBack(point, driver) ? -distance : distance;
    }

    /**
     * Each consumer of signal {@code net} in {@link #routingDistance}'s order ({@link #connect}); the ones left
     * without a wire (or whose wire is a long detour) get a tunnel, placed right away while there is still room
     * around the pins.
     */
    private void routeSignal(int net) {
        ripUp.startRouting(net);
        BusGlue.Signal signal = signals.get(net);
        GridPoint driver = placement.pinPoint(signal.driver());
        drawing.anchor(driver, net);
        List<BusGlue.Endpoint> consumers = new ArrayList<>(signal.consumers());
        consumers.sort(Comparator.comparing((BusGlue.Endpoint consumer) -> SimplePaths.goesBack(
                        placement.pinPoint(consumer), driver))
                .thenComparingInt(consumer -> routingDistance(placement.pinPoint(consumer), driver)));
        List<BusGlue.Endpoint> tunnelledHere = new ArrayList<>();
        for (BusGlue.Endpoint consumer : consumers) {
            checkCancelled.run();
            if (!connect(net, placement.pinPoint(consumer), driver)) {
                tunnelledHere.add(consumer);
            }
        }
        if (!tunnelledHere.isEmpty()) {
            tunnelled.put(net, tunnelledHere);
            tunnels.tunnel(net, signal, tunnelledHere);
        }
        ripUp.stopRouting(net);
    }

    /**
     * Joins the pin at {@code point} to its net with a wire: a free way (simple, near, far); failing that, one
     * through a few other nets' wires, which are then taken back and routed again. False when it takes a tunnel.
     */
    private boolean connect(int net, GridPoint point, GridPoint driver) {
        Searched near = pathFor(point, driver, net);
        Searched found = near.path().isEmpty() && !near.tooCostly()
                ? routeToTheNet(point, driver, net, FAR_MARGIN) : near;
        if (found.path().isPresent()) {
            List<GridPoint> path = found.path().get();
            if (rules.tunnelRule().prefersTunnel(length(path), distance(driver, point))) {
                return false;
            }
            drawing.addPath(path, net);
            return true;
        }
        if (found.tooCostly() || !rules.wiresMayTakeBack() || !ripUp.mayGoDeeper()) {
            return false;
        }
        Optional<List<GridPoint>> through = searchToTheNet(point, driver, net, NEAR_MARGIN, ripUp.passage()).path();
        if (through.isEmpty() || rules.tunnelRule().prefersTunnel(length(through.get()), distance(driver, point))) {
            return false;
        }
        return ripUp.drawTakingBack(through.get(), net, Set.of(), () -> drawing.addPath(through.get(), net));
    }

    /** A way from {@code point} to its net: a simple one ({@link SimplePaths}), else the router's near the pins. */
    private Searched pathFor(GridPoint point, GridPoint driver, int net) {
        Optional<List<GridPoint>> simple = simplePaths.pathFor(point, driver, net);
        if (simple.isPresent()) {
            return new Searched(simple, false);
        }
        return routeToTheNet(point, driver, net, NEAR_MARGIN);
    }

    /**
     * The router's wire from {@code point} to the nearest point already joined to {@code net}, inside the box
     * around {@code point} and the driver grown by {@code margin}; it heads for the box around the net's points.
     */
    private Searched routeToTheNet(GridPoint point, GridPoint driver, int net, int margin) {
        return searchToTheNet(point, driver, net, margin, drawing.router().gridRules());
    }

    /**
     * {@link #routeToTheNet} under {@code passage}'s rules, within a wire's limits: never longer than the tunnel
     * rule allows, never more than {@value #MOST_STATES_PER_WIRE} places looked at; no search at all once the
     * try has spent its {@value #MOST_ROUTING_STATES}, or for a pin farther than {@value #LONGEST_SEARCHED_WIRE}
     * from its net ({@link Searched#tooCostly()} then says so).
     */
    private Searched searchToTheNet(GridPoint point, GridPoint driver, int net, int margin,
                                    WireRouter.Passage passage) {
        Bounds netBox = drawing.netBox(net);
        if (wireStates >= MOST_ROUTING_STATES || distanceTo(netBox, point) > LONGEST_SEARCHED_WIRE) {
            return Searched.TOO_COSTLY;
        }
        GridOccupancy occupancy = drawing.occupancy();
        WireRouter.Outcome outcome = drawing.router().search(new WireRouter.Search(point, net,
                candidate -> occupancy.isAnchored(candidate, net), grown(point, driver, margin),
                candidate -> distanceTo(netBox, candidate), passage,
                new WireRouter.Limits(rules.tunnelRule().longestWire(distance(driver, point)), MOST_STATES_PER_WIRE)));
        wireStates += outcome.states();
        return new Searched(outcome.corners(), outcome.stoppedAtItsBudget());
    }
}
