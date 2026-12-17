package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.value.Value;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * What every «Control de juego» of a circuit holds: the union of what each hand holds, a hand being the mouse of one
 * pane or the keys of one window. Letting go of one hand leaves what the others hold, and everything can be let go at
 * once ({@link #releaseEverything}); a hand only says what it presses and releases, so a button let go for it does not
 * come back with the next one it presses. The controls are named as the simulation names them. EDT only.
 */
public final class HeldGamePads {

    private final BiConsumer<String, Value> drive;
    /** By control, then by hand: the bits held. A control nobody holds has no entry. */
    private final Map<String, Map<Object, Integer>> heldByPad = new LinkedHashMap<>();
    /** The parameters of each control of the simulated circuit: new ones make a new part, with everything let go. */
    private Map<String, Map<String, Object>> parametersByPad = Map.of();

    /** {@code drive} gives a control (its simulation id) the eight bits it holds, each time they change. */
    public HeldGamePads(BiConsumer<String, Value> drive) {
        this.drive = Objects.requireNonNull(drive, "drive");
    }

    /** {@code hand} holds button {@code button} (its bit) of {@code pad} down. */
    public void press(String pad, Object hand, int button) {
        int before = heldIn(pad);
        heldByPad.computeIfAbsent(pad, newPad -> new IdentityHashMap<>())
                .merge(hand, 1 << button, (held, pressed) -> held | pressed);
        driveWhenChanged(pad, before);
    }

    /** {@code hand} lets go of button {@code button}, on whatever control it holds it. */
    public void release(Object hand, int button) {
        releaseBits(hand, 1 << button);
    }

    /** {@code hand} lets go of everything. */
    public void releaseAll(Object hand) {
        releaseBits(hand, -1);
    }

    /** Every hand lets go of {@code pad}. */
    public void releasePad(String pad) {
        int before = heldIn(pad);
        heldByPad.remove(pad);
        driveWhenChanged(pad, before);
    }

    /** Every hand lets go of every control (the simulation stops, restarts or goes back). */
    public void releaseEverything() {
        List.copyOf(heldByPad.keySet()).forEach(this::releasePad);
    }

    /**
     * The simulated circuit is now {@code circuit}: a held control that is not in it any more, or has other
     * parameters, is let go.
     */
    public void follow(FlatCircuit circuit) {
        Map<String, Map<String, Object>> parameters = new HashMap<>();
        for (FlatComponent component : circuit.components()) {
            if (component.type().id().equals(StandardComponentTypes.GAME_PAD)) {
                parameters.put(component.id(), component.parameters());
            }
        }
        List.copyOf(heldByPad.keySet()).stream()
                .filter(pad -> !Objects.equals(parameters.get(pad), parametersByPad.get(pad)))
                .forEach(this::releasePad);
        parametersByPad = parameters;
    }

    private void releaseBits(Object hand, int bits) {
        for (String pad : List.copyOf(heldByPad.keySet())) {
            int before = heldIn(pad);
            Map<Object, Integer> hands = heldByPad.get(pad);
            hands.computeIfPresent(hand, (sameHand, held) -> (held & ~bits) == 0 ? null : held & ~bits);
            if (hands.isEmpty()) {
                heldByPad.remove(pad);
            }
            driveWhenChanged(pad, before);
        }
    }

    private int heldIn(String pad) {
        return heldByPad.getOrDefault(pad, Map.of()).values().stream().reduce(0, (some, others) -> some | others);
    }

    private void driveWhenChanged(String pad, int before) {
        int held = heldIn(pad);
        if (held != before) {
            drive.accept(pad, Value.of(GamePadTypes.WIDTH, held));
        }
    }
}
