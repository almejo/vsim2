package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.logic.Expression;
import cl.almejo.vsim.core.logic.ExpressionText;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.ConversionPlan;
import cl.almejo.vsim.core.machine.convert.ReadEquation;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.ColoredExpression;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The cards of step 4 with one flip-flop per state, in the family of the Karnaugh ones but without a map: each term of
 * an equation (one per arrow, per «stays» or per state of an output) is a product with its own colour (its index, as a
 * group has on a map) and its own line under the equation with a pill of that colour, so pointing at the term or at
 * the line lights the other (through the card's {@link cl.almejo.vsim.ui.karnaugh.HoverState}) and a click pins it.
 * An equation that is not the sum of its terms, or its complement (the same condition from every state, a T
 * flip-flop's XOR), has no coloured terms and keeps its words.
 */
final class ReadCards {

    private static final String SUM = " + ";
    /** How a complemented sum is written: between parentheses ({@code (a + b)'}) or, for one variable, without. */
    private static final List<Around> COMPLEMENTS = List.of(new Around("(", ")'"), new Around("", "'"));
    private static final List<Around> NO_COMPLEMENT = List.of(new Around("", ""));

    /** What goes before and after the sum. */
    private record Around(String before, String after) {
    }

    private ReadCards() {
    }

    static List<EquationCard> of(ConversionPlan plan, StateMachine machine) {
        List<EquationCard> cards = new ArrayList<>();
        int perFlipFlop = plan.table().flipFlops().excitationPrefixes().size();
        int excitationColumns = plan.codes().bitCount() * perFlipFlop;
        List<MachineState> ordered = ConversionTexts.orderedStates(plan.codes(), machine);
        for (int index = 0; index < plan.equations().size(); index++) {
            ReadEquation equation = plan.equations().get(index);
            boolean excitation = index < excitationColumns;
            List<ColoredExpression.Run> runs = runs(equation);
            List<EquationCard.Line> lines = new ArrayList<>();
            if (equation.terms().isEmpty()) {
                String subject = excitation ? ordered.get(index / perFlipFlop).name() : equation.column();
                lines.add(EquationCard.Line.plain(Messages.format(excitation ? "machine.convert.equation.noArrivals"
                        : "machine.convert.equation.noOutputTerms", subject)));
            } else {
                lines.addAll(termLines(equation, machine, runs.stream().anyMatch(run -> run.colorIndex() >= 0)));
            }
            if (excitation) {
                int bit = index / perFlipFlop;
                ConversionTexts.shapeWords(equation, plan, bit, index % perFlipFlop, ordered.get(bit).name())
                        .ifPresent(words -> lines.add(EquationCard.Line.plain(words)));
            }
            cards.add(new EquationCard(equation.column(), new ColoredExpression(runs), lines));
        }
        return cards;
    }

    /** One line per term: its pill and product when the equation shows it coloured, else the words alone. */
    private static List<EquationCard.Line> termLines(ReadEquation equation, StateMachine machine, boolean colored) {
        List<EquationCard.Line> lines = new ArrayList<>();
        List<Expression> products = products(equation);
        for (int index = 0; index < equation.terms().size(); index++) {
            String words = capitalized(ConversionTexts.term(equation.terms().get(index), machine));
            lines.add(colored ? new EquationCard.Line(index, ExpressionText.of(products.get(index)), words, "")
                    : EquationCard.Line.plain(words));
        }
        return lines;
    }

    /** The equation's text, its terms coloured when it is their sum (or its complement), else one plain run. */
    private static List<ColoredExpression.Run> runs(ReadEquation equation) {
        String plain = equation.column() + " = " + ExpressionText.of(equation.expression());
        List<Expression> products = products(equation);
        List<ColoredExpression.Run> sum = new ArrayList<>();
        for (int index = 0; index < products.size(); index++) {
            if (index > 0) {
                sum.add(new ColoredExpression.Run(SUM, -1));
            }
            sum.add(new ColoredExpression.Run(ExpressionText.of(products.get(index)), index));
        }
        boolean complement = equation.shape() == ReadEquation.Shape.COMPLEMENT_OF_SUM;
        for (Around around : products.isEmpty() ? List.<Around>of() : complement ? COMPLEMENTS : NO_COMPLEMENT) {
            List<ColoredExpression.Run> runs = new ArrayList<>();
            runs.add(new ColoredExpression.Run(equation.column() + " = " + around.before(), -1));
            runs.addAll(sum);
            runs.add(new ColoredExpression.Run(around.after(), -1));
            // the text must be the equation's: a sum written another way (a lone variable complemented) is not split
            if (new ColoredExpression(runs).text().equals(plain)) {
                return runs;
            }
        }
        return List.of(new ColoredExpression.Run(plain, -1));
    }

    /** The products of the sum, one per term in the terms' order; none when the equation is not a sum of its terms. */
    private static List<Expression> products(ReadEquation equation) {
        boolean complement = equation.shape() == ReadEquation.Shape.COMPLEMENT_OF_SUM;
        if (equation.terms().isEmpty() || !complement && equation.shape() != ReadEquation.Shape.SUM) {
            return List.of();
        }
        Expression sum = equation.expression();
        if (complement && sum instanceof Expression.Not not) {
            sum = not.operand();
        }
        List<Expression> products = sum instanceof Expression.Or or ? or.operands() : List.of(sum);
        return products.size() == equation.terms().size() ? products : List.of();
    }

    private static String capitalized(String words) {
        return words.isEmpty() ? words : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }
}
