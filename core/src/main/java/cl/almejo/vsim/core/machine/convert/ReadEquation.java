package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.Expression;
import cl.almejo.vsim.core.logic.ExpressionLine;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One column of a machine with one flip-flop per state, read from its arrows (step 4 without maps): the column
 * ({@code DS1}, {@code Z}), its expression over the flip-flops and inputs, the terms it was read from and how they make
 * the expression ({@link Shape}).
 *
 * @param column     the excitation or output column
 * @param expression what the column's gates compute
 * @param terms      the arrows and states it was read from, in state then arrow order
 * @param shape      how the terms make the expression
 */
public record ReadEquation(String column, Expression expression, List<Term> terms, Shape shape) {

    public ReadEquation {
        Objects.requireNonNull(column, "column");
        Objects.requireNonNull(expression, "expression");
        terms = List.copyOf(terms);
        Objects.requireNonNull(shape, "shape");
    }

    /** How the {@code terms} make the {@code expression}. */
    public enum Shape {
        /**
         * The OR of every term (a single term alone; 0 without terms): «llegan a S2: desde S1 con x, desde S2 con x».
         */
        SUM,
        /**
         * Every state gives the same condition, and exactly one flip-flop is on at a time, so the sum is that condition
         * alone ({@code DS0 = QS0·x' + QS1·x' + QS2·x' = x'}).
         */
        SAME_FROM_EVERY_STATE,
        /**
         * The complement of the sum: {@code K} of a JK flip-flop (it clears when the state is left), and the {@code D}
         * or {@code J} of the initial state's flip-flop, which keeps its complement
         * ({@link StateCodes#storesComplement}).
         */
        COMPLEMENT_OF_SUM,
        /** The complement of {@link #SAME_FROM_EVERY_STATE}'s condition ({@code DS0 = (x')' = x}). */
        COMPLEMENT_OF_SAME_FROM_EVERY_STATE,
        /** {@code T} of a T flip-flop: the sum XOR the flip-flop (it toggles when its next value differs). */
        SUM_XOR_FLIP_FLOP
    }

    /** Why a term is there. */
    public enum Reason {
        /** An arrow with a condition: the flip-flop of its source AND its condition. */
        ARROW,
        /** The «otherwise» arrow: none of the source's other conditions holds. */
        OTHERWISE,
        /** No arrow holds, so the state stays: none of its conditions holds. */
        STAYS,
        /** A Moore output of the state: its flip-flop alone. */
        IN_STATE
    }

    /**
     * One term: the state it comes from (its flip-flop is in the product), why ({@link Reason}), the arrow (empty for
     * {@link Reason#STAYS} and {@link Reason#IN_STATE}) and the condition the flip-flop is ANDed with (the constant 1
     * when none).
     */
    public record Term(String fromStateId, Reason reason, Optional<String> transitionId, Expression condition) {

        public Term {
            Objects.requireNonNull(fromStateId, "fromStateId");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(transitionId, "transitionId");
            Objects.requireNonNull(condition, "condition");
        }
    }

    /** The line «Circuito desde expresiones» would build. */
    public ExpressionLine line() {
        return new ExpressionLine(column, expression);
    }
}
