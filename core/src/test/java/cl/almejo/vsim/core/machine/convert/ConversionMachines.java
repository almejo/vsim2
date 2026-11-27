package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.machine.MachineExamples;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.core.machine.MachineExamples.arrow;
import static cl.almejo.vsim.core.machine.MachineExamples.state;

/** The machines the conversion tests share. */
final class ConversionMachines {

    private ConversionMachines() {
    }

    /** The mockup's «Detector 11»: three states, input {@code x}, Moore output {@code Z} in {@code S2}. */
    static StateMachine detector() {
        return MachineExamples.twoOnesDetector();
    }

    /** A 2-bit counter without inputs: {@code A → B → C → D → A} on every edge, outputs none. */
    static StateMachine counter() {
        List<MachineState> states = List.of(state("a", "A", 0, List.of()), state("b", "B", 100, List.of()),
                state("c", "C", 200, List.of()), state("d", "D", 300, List.of()));
        List<MachineTransition> arrows = List.of(arrow("t1", "a", "b", ""), arrow("t2", "b", "c", ""),
                arrow("t3", "c", "d", ""), arrow("t4", "d", "a", ""));
        return new StateMachine(states, arrows, Optional.of("a"), List.of(), List.of(), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    /**
     * A Mealy detector of two 1s: {@code S0 -x-> S1}, {@code S1 -x / Z=1-> S1}, any 0 back to {@code S0} (from
     * {@code S0} by staying: it has no arrow for {@code x'}).
     */
    static StateMachine mealy() {
        List<MachineState> states = List.of(state("s0", "S0", 0, List.of()), state("s1", "S1", 100, List.of()));
        List<MachineTransition> arrows = List.of(arrow("t1", "s0", "s1", "x"),
                new MachineTransition("t2", "s1", "s1", "x", List.of(new OutputAssignment("Z", true))),
                arrow("t3", "s1", "s0", "x'"));
        return new StateMachine(states, arrows, Optional.of("s0"), List.of("x"), List.of("Z"), false, false,
                StateMachine.EDGE_RISING, List.of());
    }

    /**
     * A machine with its inputs {@code a, b} and outputs {@code Y, W} as buses: {@code P} goes to {@code R} with
     * {@code a·b'} and gives {@code Y}, {@code R} goes back with {@code b} and gives {@code W} on the way (Mealy).
     */
    static StateMachine bus() {
        List<MachineState> states = List.of(state("p", "P", 0, List.of(new OutputAssignment("Y", true))),
                state("r", "R", 100, List.of()));
        List<MachineTransition> arrows = List.of(arrow("t1", "p", "r", "a·b'"),
                new MachineTransition("t2", "r", "p", "b", List.of(new OutputAssignment("W", true))));
        return new StateMachine(states, arrows, Optional.of("p"), List.of("a", "b"), List.of("Y", "W"), true, true,
                StateMachine.EDGE_FALLING, List.of());
    }

    /**
     * The detector with its states listed {@code S2, S1, S0} and {@code S0} still the initial one, plus an unreachable
     * state {@code U} (it only leads to {@code S0}).
     */
    static StateMachine initialNotFirst() {
        StateMachine detector = detector();
        List<MachineState> states = new ArrayList<>(detector.states().reversed());
        states.add(state("u", "U", 300, List.of(new OutputAssignment("Z", true))));
        List<MachineTransition> arrows = new ArrayList<>(detector.transitions());
        arrows.add(arrow("t9", "u", "s0", ""));
        return detector.withStates(states).withTransitions(arrows);
    }

    /**
     * A ring of {@code stateCount} states read by {@code inputCount} inputs {@code a0, a1, …}: state {@code k} goes to
     * the next one with input {@code k mod inputCount} and stays otherwise (always goes without inputs); output
     * {@code Z} in the last state.
     */
    static StateMachine ring(int stateCount, int inputCount) {
        List<MachineState> states = new ArrayList<>();
        List<MachineTransition> arrows = new ArrayList<>();
        List<String> inputs = new ArrayList<>();
        for (int input = 0; input < inputCount; input++) {
            inputs.add("a" + input);
        }
        for (int index = 0; index < stateCount; index++) {
            List<OutputAssignment> outputs = index == stateCount - 1
                    ? List.of(new OutputAssignment("Z", true)) : List.of();
            states.add(state("r" + index, "R" + index, index * 100.0, outputs));
            String condition = inputCount == 0 ? "" : inputs.get(index % inputCount);
            arrows.add(arrow("t" + index, "r" + index, "r" + (index + 1) % stateCount, condition));
        }
        return new StateMachine(states, arrows, Optional.of("r0"), inputs, List.of("Z"), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }
}
