package cl.almejo.vsim.core.logic;

import java.util.List;
import java.util.stream.Collectors;

/**
 * An {@link Expression} written as the assistants write theirs ({@code QS0'·x + QS1·x}, {@code (a + b)'},
 * {@code a ⊕ b}): what «Convertir a circuito» shows of an equation read from the arrows. The text reads back through
 * {@link ExpressionParser#parseExpression} to the same expression.
 */
public final class ExpressionText {

    private static final String PRODUCT = "·";
    private static final String SUM = " + ";
    private static final String EXCLUSIVE_OR = " ⊕ ";
    private static final String COMPLEMENT = "'";

    private ExpressionText() {
    }

    public static String of(Expression expression) {
        return switch (expression) {
            case Expression.Variable variable -> variable.name();
            case Expression.Constant constant -> constant.value() ? "1" : "0";
            case Expression.Not not -> operand(not.operand(), true) + COMPLEMENT;
            case Expression.And and -> joined(and.operands(), PRODUCT, false);
            case Expression.Or or -> joined(or.operands(), SUM, true);
            case Expression.Xor xor -> joined(xor.operands(), EXCLUSIVE_OR, true);
        };
    }

    private static String joined(List<Expression> operands, String separator, boolean loose) {
        return operands.stream().map(operand -> operand(operand, !loose)).collect(Collectors.joining(separator));
    }

    /**
     * {@code operand} inside another operation: an OR or XOR always in parentheses, an AND only under a complement or
     * a product ({@code tight}).
     */
    private static String operand(Expression operand, boolean tight) {
        boolean parentheses = switch (operand) {
            case Expression.Or ignored -> true;
            case Expression.Xor ignored -> true;
            case Expression.And ignored -> tight;
            default -> false;
        };
        return parentheses ? "(" + of(operand) + ")" : of(operand);
    }
}
