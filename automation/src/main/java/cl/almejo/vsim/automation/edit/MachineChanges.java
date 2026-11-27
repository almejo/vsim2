package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.automation.PlainText;
import cl.almejo.vsim.automation.machine.MachineTestText;
import cl.almejo.vsim.core.logic.ExpressionProblem;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineConditions;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * The AI's {@link MachineChange}s as pure functions of the machine (what the machine's tab does with the user's
 * gestures): each gives the machine after the change, refusing with an {@link AutomationException} what the user
 * could not draw (an unknown state, a condition that cannot be read, an output that is an input). New states get the
 * first free id {@code s0, s1, …}, new arrows {@code t1, t2, …}, as the tab numbers them.
 */
final class MachineChanges {

    /** The farthest a state may be from the diagram's origin, in diagram units. */
    static final double MAXIMUM_POSITION = 1_000_000;

    private static final String STATE_ID_PREFIX = "s";
    private static final String TRANSITION_ID_PREFIX = "t";

    /** The machine after a change, and the id of the state or arrow it added (for its alias). */
    record Changed(StateMachine machine, Optional<String> newId) {
    }

    private MachineChanges() {
    }

    /**
     * {@code machine} after {@code change}; {@code aliases} maps the bare aliases given earlier in the call to the ids
     * of this machine's states and arrows.
     */
    static Changed apply(StateMachine machine, MachineChange change, Map<String, String> aliases) {
        MachineReferencesInCall references = new MachineReferencesInCall(machine, aliases);
        return switch (change) {
            case MachineChange.AddState addState -> addState(machine, addState);
            case MachineChange.SetState setState -> same(setState(machine, references.state(setState.state()),
                    setState));
            case MachineChange.DeleteState delete -> same(withoutState(machine, references.state(delete.state())));
            case MachineChange.AddArrow addArrow -> addArrow(machine, references, addArrow);
            case MachineChange.SetArrow setArrow -> same(setArrow(machine, references.arrow(setArrow.arrow()),
                    setArrow));
            case MachineChange.DeleteArrow delete -> same(machine.withTransitions(machine.transitions().stream()
                    .filter(arrow -> !arrow.id().equals(references.arrow(delete.arrow()))).toList()));
            case MachineChange.SetTest setTest -> same(withTest(machine, setTest));
            case MachineChange.DeleteTest delete -> same(machine.withTests(machine.tests().stream()
                    .filter(test -> !test.id().equals(references.test(delete.test()))).toList()));
        };
    }

    private static Changed same(StateMachine machine) {
        return new Changed(machine, Optional.empty());
    }

    private static Changed addState(StateMachine machine, MachineChange.AddState addState) {
        if (!MachineLimits.canAddState(machine)) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, "A machine has at most "
                    + MachineLimits.MAXIMUM_STATES + " states");
        }
        String id = firstFree(STATE_ID_PREFIX, 0, candidate -> machine.state(candidate).isPresent());
        String name = requireStateName(machine, addState.name(), id);
        List<MachineState> states = new ArrayList<>(machine.states());
        states.add(new MachineState(id, name, position(addState.x(), addState.y()),
                assignments(machine, addState.outputs())));
        StateMachine added = machine.withStates(states);
        boolean initial = addState.initial() || machine.states().isEmpty();
        return new Changed(initial ? added.withInitialStateId(Optional.of(id)) : added, Optional.of(id));
    }

    private static Changed addArrow(StateMachine machine, MachineReferencesInCall references,
                                    MachineChange.AddArrow addArrow) {
        String id = firstFree(TRANSITION_ID_PREFIX, 1, candidate -> machine.transition(candidate).isPresent());
        List<MachineTransition> transitions = new ArrayList<>(machine.transitions());
        transitions.add(new MachineTransition(id, references.state(addArrow.from()), references.state(addArrow.to()),
                requireCondition(machine, addArrow.condition()), assignments(machine, addArrow.outputs())));
        return new Changed(machine.withTransitions(transitions), Optional.of(id));
    }

    private static StateMachine setState(StateMachine machine, String stateId, MachineChange.SetState setState) {
        if (setState.x().isPresent() != setState.y().isPresent()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A state moves with x and y together");
        }
        MachineState state = machine.state(stateId).orElseThrow();
        if (setState.name().isPresent()) {
            state = state.withName(requireStateName(machine, setState.name().get(), stateId));
        }
        if (setState.x().isPresent()) {
            state = state.withPosition(position(setState.x().getAsInt(), setState.y().getAsInt()));
        }
        if (setState.outputs().isPresent()) {
            state = state.withOutputs(assignments(machine, setState.outputs().get()));
        }
        MachineState changed = state;
        StateMachine result = machine.withState(stateId, old -> changed);
        return setState.initial() ? result.withInitialStateId(Optional.of(stateId)) : result;
    }

    private static StateMachine setArrow(StateMachine machine, String arrowId, MachineChange.SetArrow setArrow) {
        MachineTransition arrow = machine.transition(arrowId).orElseThrow();
        if (setArrow.condition().isPresent()) {
            arrow = arrow.withCondition(requireCondition(machine, setArrow.condition().get()));
        }
        if (setArrow.outputs().isPresent()) {
            arrow = arrow.withOutputs(assignments(machine, setArrow.outputs().get()));
        }
        MachineTransition changed = arrow;
        return machine.withTransition(arrowId, old -> changed);
    }

    /** {@code machine} without state {@code stateId} and its arrows; without an initial state when it was that. */
    private static StateMachine withoutState(StateMachine machine, String stateId) {
        Predicate<MachineTransition> touches = arrow -> arrow.fromId().equals(stateId)
                || arrow.toId().equals(stateId);
        return machine.withTransitions(machine.transitions().stream().filter(touches.negate()).toList())
                .withInitialStateId(machine.initialStateId().filter(initial -> !initial.equals(stateId)))
                .withStates(machine.states().stream().filter(state -> !state.id().equals(stateId)).toList());
    }

    private static StateMachine withTest(StateMachine machine, MachineChange.SetTest setTest) {
        String name = PlainText.require(setTest.name().strip(), "test name");
        if (name.isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A test needs a name");
        }
        List<MachineTest> tests = new ArrayList<>(machine.tests());
        Optional<MachineTest> existing = tests.stream().filter(test -> test.name().equals(name)).findFirst();
        if (existing.isEmpty() && tests.size() >= MachineTests.MAXIMUM_TESTS) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, "A machine keeps at most "
                    + MachineTests.MAXIMUM_TESTS + " tests; replace or delete one");
        }
        String id = existing.map(MachineTest::id).orElseGet(() -> MachineTests.freeId(tests));
        MachineTest test = new MachineTest(id, name, MachineTestText.columns(machine, setTest.inputs(),
                setTest.expected(), setTest.reset()));
        existing.ifPresentOrElse(old -> tests.set(tests.indexOf(old), test), () -> tests.add(test));
        return machine.withTests(tests);
    }

    /** {@code name} stripped, plain, not blank and no other state's name (in any case: the AI names states so). */
    private static String requireStateName(StateMachine machine, String name, String stateId) {
        String stripped = PlainText.require(name.strip(), "state name");
        if (stripped.isEmpty()) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A state needs a name");
        }
        boolean taken = machine.states().stream().anyMatch(state -> !state.id().equals(stateId)
                && state.name().equalsIgnoreCase(stripped));
        if (taken) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "The machine has a state "
                    + stripped + " already; choose another name");
        }
        return stripped;
    }

    /**
     * {@code condition} as typed, when it reads: in the notation of «Circuito desde expresiones», never naming an
     * output, {@code CLK} or {@code RST}.
     */
    private static String requireCondition(StateMachine machine, String condition) {
        PlainText.require(condition, "condition");
        MachineConditions.ParsedCondition parsed = MachineConditions.parse(condition);
        if (parsed.problem().isPresent()) {
            ExpressionProblem problem = parsed.problem().get();
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "The condition \"" + condition
                    + "\" cannot be read at column " + (problem.column() + 1) + " (" + problem.messageKey()
                    + "). Write x' for not x, a·b or a b for and, a + b for or, ^ for xor; letters written "
                    + "together are one name");
        }
        for (String name : parsed.names()) {
            if (MachineLimits.isReserved(name) || machine.outputNames().contains(name)
                    || machine.outputNamesUsed().contains(name)) {
                throw new AutomationException(AutomationError.INVALID_PARAMETER, "A condition reads only inputs; "
                        + name + " is " + (MachineLimits.isReserved(name) ? "the machine's own pin" : "an output"));
            }
        }
        return condition;
    }

    /** {@code outputs} as assignments in name order, each name an output (or a new one), never an input. */
    private static List<OutputAssignment> assignments(StateMachine machine, Map<String, Boolean> outputs) {
        List<OutputAssignment> assignments = new ArrayList<>();
        new TreeMap<>(outputs).forEach((name, value) -> {
            requireOutputName(machine, name);
            assignments.add(new OutputAssignment(name, value));
        });
        return assignments;
    }

    private static void requireOutputName(StateMachine machine, String name) {
        MachineConditions.ParsedCondition parsed = MachineConditions.parse(name);
        if (parsed.problem().isPresent() || !parsed.names().equals(Set.of(name))) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "\"" + name + "\" is not a name an "
                    + "output can have (letters, digits and _; no spaces)");
        }
        if (MachineLimits.isReserved(name) || machine.inputNames().contains(name)
                || machine.inputNamesUsed().contains(name)) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, name + " is "
                    + (MachineLimits.isReserved(name) ? "the machine's own pin" : "an input") + ", not an output");
        }
    }

    private static DiagramPoint position(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || Math.abs(x) > MAXIMUM_POSITION
                || Math.abs(y) > MAXIMUM_POSITION) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "A state's centre is within "
                    + MAXIMUM_POSITION + " diagram units of the origin");
        }
        return new DiagramPoint(x, y);
    }

    /** {@code prefix} followed by the first number from {@code first} that {@code taken} refuses: {@code s3}. */
    private static String firstFree(String prefix, int first, Predicate<String> taken) {
        int number = first;
        while (taken.test(prefix + number)) {
            number++;
        }
        return prefix + number;
    }

    /** How the AI names a machine's states, arrows and tests within one call. */
    private record MachineReferencesInCall(StateMachine machine, Map<String, String> aliases) {

        /** A state by {@code new:<alias>}, id or name (in any case). */
        String state(String reference) {
            String id = aliased(reference);
            Optional<MachineState> found = machine.state(id)
                    .or(() -> machine.states().stream().filter(state -> state.name().equals(id)).findFirst())
                    .or(() -> machine.states().stream().filter(state -> state.name().equalsIgnoreCase(id))
                            .findFirst());
            return found.map(MachineState::id).orElseThrow(() -> new AutomationException(
                    AutomationError.INVALID_REFERENCE, "The machine has no state " + reference + "; its states are "
                    + machine.states().stream().map(MachineState::name).toList()));
        }

        /** An arrow by {@code new:<alias>} or id. */
        String arrow(String reference) {
            String id = aliased(reference);
            return machine.transition(id).map(MachineTransition::id).orElseThrow(() -> new AutomationException(
                    AutomationError.INVALID_REFERENCE, "The machine has no arrow " + reference + "; its arrows are "
                    + machine.transitions().stream().map(MachineTransition::id).toList()));
        }

        /** A saved test by name or id. */
        String test(String reference) {
            return machine.tests().stream()
                    .filter(test -> test.id().equals(reference) || test.name().equals(reference))
                    .map(MachineTest::id).findFirst().orElseThrow(() -> new AutomationException(
                            AutomationError.INVALID_REFERENCE, "The machine has no test " + reference
                            + "; its tests are " + machine.tests().stream().map(MachineTest::name).toList()));
        }

        private String aliased(String reference) {
            if (!reference.startsWith(EditPlanner.ALIAS_PREFIX)) {
                return reference;
            }
            String id = aliases.get(reference.substring(EditPlanner.ALIAS_PREFIX.length()));
            if (id == null) {
                throw new AutomationException(AutomationError.INVALID_REFERENCE, "No state or arrow of this machine "
                        + "was added as " + reference + " earlier in this call");
            }
            return id;
        }
    }
}
