package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.Expression;
import cl.almejo.vsim.core.machine.MachineConditions;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The equations of a machine with one flip-flop per state, read from its arrows (decision 4 of hitos 5–7: no
 * minimization, so it serves a machine of any size). The flip-flop of a state is on after the edge when an arrow into
 * it is taken: from each state {@code F} with an arrow to it, {@code QF} AND the arrow's condition (the initial
 * state's flip-flop keeps its complement, so it is {@code QF'} there and its own column is the complement of the sum,
 * see {@link StateCodes#storesComplement}); an «otherwise»
 * arrow's condition is that none of {@code F}'s conditions holds, and so is staying for lack of an arrow. An output is
 * the OR, over the states, of where it is 1: the whole state for a Moore output, the arrows that give it for a Mealy
 * one (an arrow's value wins over its state's, as in the simulation).
 * <p>
 * The conditions may be used as read because the machine has no errors: two arrows of a state that hold at once go to
 * the same state with the same outputs.
 */
final class ArrowEquations {

    private static final Expression ALWAYS = new Expression.Constant(true);
    private static final Expression NEVER = new Expression.Constant(false);

    private final StateMachine machine;
    private final List<MachineState> states;
    private final Map<String, String> bitOfState = new HashMap<>();
    private final Map<String, String> columnOfInput = new HashMap<>();
    private final Map<String, Expression> conditions = new HashMap<>();

    private ArrowEquations(StateMachine machine, StateCodes codes) {
        this.machine = machine;
        this.states = StateCoding.ordered(machine);
        for (int index = 0; index < states.size(); index++) {
            bitOfState.put(states.get(index).id(), codes.bitNames().get(index));
        }
        ConversionColumns.inputBits(machine).forEach(bit -> columnOfInput.put(bit.name(), bit.column()));
        for (MachineTransition transition : machine.transitions()) {
            MachineConditions.parse(transition.condition()).expression()
                    .ifPresent(expression -> conditions.put(transition.id(), renamed(expression)));
        }
    }

    /** The excitation columns ({@code table}'s, in its order) and then the outputs, for {@code codes} of ONE_HOT. */
    static List<ReadEquation> equations(StateMachine machine, StateCodes codes, TransitionTable table) {
        return new ArrowEquations(machine, codes).equations(table);
    }

    private List<ReadEquation> equations(TransitionTable table) {
        List<ReadEquation> equations = new ArrayList<>();
        int column = 0;
        List<String> names = table.excitationNames();
        for (MachineState state : states) {
            List<ReadEquation.Term> terms = arrivals(state.id());
            boolean sameFromEveryState = sameFromEveryState(terms);
            Expression arrival = sameFromEveryState ? terms.getFirst().condition() : sum(terms);
            Column on = new Column(arrival, sameFromEveryState ? ReadEquation.Shape.SAME_FROM_EVERY_STATE
                    : ReadEquation.Shape.SUM);
            Column off = new Column(not(arrival), sameFromEveryState
                    ? ReadEquation.Shape.COMPLEMENT_OF_SAME_FROM_EVERY_STATE : ReadEquation.Shape.COMPLEMENT_OF_SUM);
            // What the flip-flop keeps after the edge: the complement for the initial state's.
            boolean complement = isInitial(state.id());
            Column next = complement ? off : on;
            Column cleared = complement ? on : off;
            switch (table.flipFlops()) {
                case D -> equations.add(next.equation(names.get(column), terms));
                case JK -> {
                    equations.add(next.equation(names.get(column), terms));
                    equations.add(cleared.equation(names.get(column + 1), terms));
                }
                // T = what it keeps now XOR what it keeps next = in the state now XOR arriving, for both kinds.
                case T -> equations.add(new ReadEquation(names.get(column),
                        new Expression.Xor(List.of(arrival, flipFlop(state.id()))), terms,
                        ReadEquation.Shape.SUM_XOR_FLIP_FLOP));
            }
            column += table.flipFlops().excitationPrefixes().size();
        }
        for (ConversionColumns.PinBit output : ConversionColumns.outputBits(machine)) {
            List<ReadEquation.Term> terms = outputTerms(output.name());
            equations.add(new ReadEquation(output.column(), sum(terms), terms, ReadEquation.Shape.SUM));
        }
        return equations;
    }

    /** An expression of a column and how it is made from the terms. */
    private record Column(Expression expression, ReadEquation.Shape shape) {

        ReadEquation equation(String name, List<ReadEquation.Term> terms) {
            return new ReadEquation(name, expression, terms, shape);
        }
    }

    /** Whether {@code stateId} is the initial state, whose flip-flop keeps its complement. */
    private boolean isInitial(String stateId) {
        return stateId.equals(states.getFirst().id());
    }

    /** Every way into {@code stateId}, from the states in code order and their arrows in model order. */
    private List<ReadEquation.Term> arrivals(String stateId) {
        List<ReadEquation.Term> terms = new ArrayList<>();
        for (MachineState from : states) {
            for (MachineTransition transition : machine.transitionsFrom(from.id())) {
                if (transition.toId().equals(stateId)) {
                    terms.add(term(from.id(), transition));
                }
            }
            if (from.id().equals(stateId) && staysSometimes(from.id())) {
                terms.add(new ReadEquation.Term(from.id(), ReadEquation.Reason.STAYS, Optional.empty(),
                        noneHolds(from.id())));
            }
        }
        return terms;
    }

    /** Where output {@code output} is 1: whole states (Moore) or the arrows that give it (Mealy). */
    private List<ReadEquation.Term> outputTerms(String output) {
        List<ReadEquation.Term> terms = new ArrayList<>();
        for (MachineState state : states) {
            boolean inState = value(state.outputs(), output).orElse(false);
            List<MachineTransition> leaving = machine.transitionsFrom(state.id());
            boolean arrowsAgree = leaving.stream()
                    .allMatch(transition -> value(transition.outputs(), output).orElse(inState) == inState);
            if (inState && arrowsAgree) {
                terms.add(new ReadEquation.Term(state.id(), ReadEquation.Reason.IN_STATE, Optional.empty(), ALWAYS));
                continue;
            }
            for (MachineTransition transition : leaving) {
                if (value(transition.outputs(), output).orElse(inState)) {
                    terms.add(term(state.id(), transition));
                }
            }
            if (inState && staysSometimes(state.id())) {
                terms.add(new ReadEquation.Term(state.id(), ReadEquation.Reason.STAYS, Optional.empty(),
                        noneHolds(state.id())));
            }
        }
        return terms;
    }

    private ReadEquation.Term term(String fromId, MachineTransition transition) {
        if (transition.isOtherwise()) {
            return new ReadEquation.Term(fromId, ReadEquation.Reason.OTHERWISE, Optional.of(transition.id()),
                    noneHolds(fromId));
        }
        return new ReadEquation.Term(fromId, ReadEquation.Reason.ARROW, Optional.of(transition.id()),
                conditions.get(transition.id()));
    }

    /**
     * Whether {@code stateId} stays for some inputs: it has no «otherwise» arrow and its conditions do not cover every
     * combination of the inputs they read.
     */
    private boolean staysSometimes(String stateId) {
        List<MachineTransition> leaving = machine.transitionsFrom(stateId);
        if (leaving.stream().anyMatch(MachineTransition::isOtherwise)) {
            return false;
        }
        Expression anyHolds = not(noneHolds(stateId));
        List<String> names = List.copyOf(anyHolds.variables());
        for (long combination = 0; combination < 1L << names.size(); combination++) {
            Map<String, Boolean> values = new HashMap<>();
            for (int index = 0; index < names.size(); index++) {
                values.put(names.get(index), (combination >> index & 1) == 1);
            }
            if (!anyHolds.evaluate(values)) {
                return true;
            }
        }
        return false;
    }

    /** That none of the conditions of {@code stateId}'s arrows holds (always, when it has none). */
    private Expression noneHolds(String stateId) {
        List<Expression> held = machine.transitionsFrom(stateId).stream()
                .filter(transition -> !transition.isOtherwise())
                .map(transition -> conditions.get(transition.id()))
                .toList();
        return held.isEmpty() ? ALWAYS : not(held.size() == 1 ? held.getFirst() : new Expression.Or(held));
    }

    /**
     * Whether every state brings exactly one term with the same condition: since exactly one flip-flop is on, the sum
     * is that condition.
     */
    private boolean sameFromEveryState(List<ReadEquation.Term> terms) {
        if (terms.size() != states.size() || states.size() < 2) {
            return false;
        }
        for (int index = 0; index < terms.size(); index++) {
            if (!terms.get(index).fromStateId().equals(states.get(index).id())
                    || !terms.get(index).condition().equals(terms.getFirst().condition())) {
                return false;
            }
        }
        return true;
    }

    private Expression sum(List<ReadEquation.Term> terms) {
        List<Expression> products = terms.stream().map(this::product).toList();
        if (products.isEmpty()) {
            return NEVER;
        }
        return products.size() == 1 ? products.getFirst() : new Expression.Or(products);
    }

    /** {@code QF} AND the term's condition, flattened ({@code QS1·x·y}, {@code QS2} for the constant 1). */
    private Expression product(ReadEquation.Term term) {
        Expression flipFlop = flipFlop(term.fromStateId());
        Expression condition = term.condition();
        if (condition.equals(ALWAYS)) {
            return flipFlop;
        }
        List<Expression> operands = new ArrayList<>();
        operands.add(flipFlop);
        if (condition instanceof Expression.And and) {
            operands.addAll(and.operands());
        } else {
            operands.add(condition);
        }
        return new Expression.And(operands);
    }

    /** That the machine is in {@code stateId}: its flip-flop, or its complement for the initial state's. */
    private Expression flipFlop(String stateId) {
        Expression variable = new Expression.Variable(bitOfState.get(stateId));
        return isInitial(stateId) ? new Expression.Not(variable) : variable;
    }

    /** The complement, without double negations or a negated constant. */
    private static Expression not(Expression expression) {
        return switch (expression) {
            case Expression.Not not -> not.operand();
            case Expression.Constant constant -> new Expression.Constant(!constant.value());
            default -> new Expression.Not(expression);
        };
    }

    /** {@code expression} with the machine's input names replaced by their columns ({@code a} → {@code in0}). */
    private Expression renamed(Expression expression) {
        return switch (expression) {
            case Expression.Variable variable -> new Expression.Variable(
                    columnOfInput.getOrDefault(variable.name(), variable.name()));
            case Expression.Constant constant -> constant;
            case Expression.Not not -> new Expression.Not(renamed(not.operand()));
            case Expression.And and -> new Expression.And(and.operands().stream().map(this::renamed).toList());
            case Expression.Or or -> new Expression.Or(or.operands().stream().map(this::renamed).toList());
            case Expression.Xor xor -> new Expression.Xor(xor.operands().stream().map(this::renamed).toList());
        };
    }

    private static Optional<Boolean> value(List<OutputAssignment> assignments, String output) {
        return assignments.stream().filter(assignment -> assignment.output().equals(output))
                .map(OutputAssignment::value).reduce((first, second) -> second);
    }
}
