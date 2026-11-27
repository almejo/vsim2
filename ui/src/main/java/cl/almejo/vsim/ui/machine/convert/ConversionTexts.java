package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.logic.ExpressionText;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.logic.TermText;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.MachineKind;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.ConversionCheck;
import cl.almejo.vsim.core.machine.convert.ConversionCost;
import cl.almejo.vsim.core.machine.convert.ConversionPlan;
import cl.almejo.vsim.core.machine.convert.FlipFlopKind;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.core.machine.convert.ReadEquation;
import cl.almejo.vsim.core.machine.convert.StateCodes;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.KarnaughMaps;
import cl.almejo.vsim.ui.problems.MachineProblemText;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The words of «Convertir a circuito» (the mockup of 2026-11-24): what each step says about the machine, its codes,
 * its equations and the circuit it builds. Pure text from the core's records, so the steps only lay it out.
 */
public final class ConversionTexts {

    private static final String LIST_SEPARATOR = ", ";
    private static final String CODE_SEPARATOR = " · ";

    private ConversionTexts() {
    }

    /** «Convertir «Detector 11» a circuito»: the dialog's title. */
    public static String title(String machineName) {
        return Messages.format("machine.convert.title", machineName);
    }

    /** Why a machine cannot be converted, as the user reads it ({@link MachineConversion#blockers}). */
    public static String blocked(List<String> blockers) {
        return Messages.format("machine.convert.blocked", blockers.stream().map(Messages::text)
                .collect(Collectors.joining(LIST_SEPARATOR)));
    }

    // --- step 1 ---

    /** «Entradas: x · Salidas: Z (Moore: …) · Reloj: CLK, flanco de bajada · RST vuelve a S0 al tiro». */
    static List<String> machineSummary(StateMachine machine) {
        List<String> lines = new ArrayList<>();
        lines.add(machine.inputNames().isEmpty() ? Messages.text("machine.convert.diagram.noInputs")
                : Messages.format("machine.convert.diagram.inputs", String.join(LIST_SEPARATOR, machine.inputNames())));
        lines.add(machine.outputNames().isEmpty() ? Messages.text("machine.convert.diagram.noOutputs")
                : Messages.format("machine.convert.diagram.outputs", String.join(LIST_SEPARATOR,
                        machine.outputNames()), kind(MachineKind.of(machine))));
        lines.add(Messages.format("machine.convert.diagram.clock", Messages.text(
                StateMachine.EDGE_RISING.equals(machine.edge()) ? "step.edge.rising" : "step.edge.falling")));
        lines.add(Messages.format("machine.convert.diagram.reset", initialName(machine)));
        return lines;
    }

    private static String kind(MachineKind kind) {
        if (kind.moore() && kind.mealy()) {
            return Messages.text("machine.convert.diagram.kind.both");
        }
        return Messages.text(kind.mealy() ? "machine.convert.diagram.kind.mealy" : "machine.convert.diagram.kind.moore");
    }

    /** The warnings of the machine (they never block): «S3 no se alcanza desde el estado inicial». */
    static List<String> warnings(StateMachine machine, List<MachineFinding> findings) {
        return findings.stream().filter(MachineFinding::isWarning)
                .map(finding -> MachineProblemText.sentence(finding, machine)).toList();
    }

    // --- step 2 ---

    static String encodingName(StateEncoding encoding) {
        return Messages.text(switch (encoding) {
            case BINARY -> "machine.convert.encoding.binary";
            case GRAY -> "machine.convert.encoding.gray";
            case ONE_HOT -> "machine.convert.encoding.oneHot";
        });
    }

    /** Why this code: the mockup's paragraph under the cards. */
    static String encodingWhy(StateEncoding encoding, StateMachine machine) {
        return switch (encoding) {
            case BINARY -> Messages.text("machine.convert.why.binary");
            case GRAY -> Messages.text("machine.convert.why.gray");
            case ONE_HOT -> Messages.format("machine.convert.why.oneHot", initialName(machine));
        };
    }

    /** «S0 = 00 · S1 = 01 · S2 = 11». */
    static String codes(StateCodes codes, StateMachine machine) {
        return codes.codeByStateId().entrySet().stream()
                .map(entry -> stateName(machine, entry.getKey()) + " = " + entry.getValue())
                .collect(Collectors.joining(CODE_SEPARATOR));
    }

    /** «2 flip-flops · 1 compuerta», or why the code cannot be used. */
    static String cost(ConversionCost cost) {
        return cost.gates().map(gates -> Messages.format("machine.convert.cost", cost.flipFlops(),
                        gates.gateCount()))
                .orElseGet(() -> Messages.text(cost.unavailableReason().orElseThrow()));
    }

    /** The available code with the fewest gates, flip-flops breaking ties: «la más barata». */
    static StateEncoding cheapest(Map<StateEncoding, ConversionCost> costs) {
        StateEncoding best = StateEncoding.ONE_HOT;
        for (StateEncoding encoding : StateEncoding.values()) {
            ConversionCost cost = costs.get(encoding);
            ConversionCost bestCost = costs.get(best);
            if (cost.available() && (weight(cost) < weight(bestCost))) {
                best = encoding;
            }
        }
        return best;
    }

    private static long weight(ConversionCost cost) {
        return cost.gates().map(gates -> (long) gates.gateCount() * 1000 + cost.flipFlops()).orElse(Long.MAX_VALUE);
    }

    // --- step 3 ---

    static String tableHelp(FlipFlopKind kind) {
        return Messages.text(switch (kind) {
            case D -> "machine.convert.table.help.d";
            case JK -> "machine.convert.table.help.jk";
            case T -> "machine.convert.table.help.t";
        });
    }

    /** The note under the table: the unused codes, or the one flip-flop per state's. */
    static String tableNote(StateCodes codes, StateMachine machine) {
        if (codes.encoding() == StateEncoding.ONE_HOT) {
            return Messages.format("machine.convert.table.oneHotNote", initialName(machine));
        }
        if (codes.unusedCodes().isEmpty()) {
            return Messages.text("machine.convert.table.noUnused");
        }
        return Messages.format("machine.convert.table.unusedNote", String.join(LIST_SEPARATOR, codes.unusedCodes()));
    }

    // --- step 4 ---

    /** One column of step 4 without a map: its title, its words, its equation and why it has that shape. */
    record EquationText(String title, List<String> words, String equation) {
    }

    /** The equations of one flip-flop per state, each term in words. */
    static List<EquationText> readEquations(ConversionPlan plan, StateMachine machine) {
        List<EquationText> texts = new ArrayList<>();
        int perFlipFlop = plan.table().flipFlops().excitationPrefixes().size();
        int excitationColumns = plan.codes().bitCount() * perFlipFlop;
        List<MachineState> ordered = orderedStates(plan.codes(), machine);
        for (int index = 0; index < plan.equations().size(); index++) {
            ReadEquation equation = plan.equations().get(index);
            List<String> words = new ArrayList<>();
            if (index < excitationColumns) {
                int bit = index / perFlipFlop;
                String state = ordered.get(bit).name();
                words.add(terms(equation, machine, "machine.convert.equation.arrivals",
                        "machine.convert.equation.noArrivals", state));
                shapeWords(equation, plan, bit, index % perFlipFlop, state).ifPresent(words::add);
            } else {
                words.add(terms(equation, machine, "machine.convert.equation.outputTerms",
                        "machine.convert.equation.noOutputTerms", equation.column()));
            }
            texts.add(new EquationText(equation.column(), words,
                    equation.column() + " = " + ExpressionText.of(equation.expression())));
        }
        return texts;
    }

    /** The states in the order of their flip-flops. */
    private static List<MachineState> orderedStates(StateCodes codes, StateMachine machine) {
        return codes.codeByStateId().keySet().stream().map(id -> machine.state(id).orElseThrow()).toList();
    }

    private static String terms(ReadEquation equation, StateMachine machine, String someKey, String noneKey,
                                String subject) {
        if (equation.terms().isEmpty()) {
            return Messages.format(noneKey, subject);
        }
        String listed = equation.terms().stream().map(term -> term(term, machine))
                .collect(Collectors.joining(LIST_SEPARATOR));
        return Messages.format(someKey, subject, listed);
    }

    private static String term(ReadEquation.Term term, StateMachine machine) {
        String from = stateName(machine, term.fromStateId());
        String condition = ExpressionText.of(term.condition());
        return switch (term.reason()) {
            case ARROW -> "1".equals(condition) ? Messages.format("machine.convert.term.arrowAlways", from)
                    : Messages.format("machine.convert.term.arrow", from, condition);
            case OTHERWISE -> Messages.format("machine.convert.term.otherwise", from, condition);
            case STAYS -> Messages.format("machine.convert.term.stays", from, condition);
            case IN_STATE -> Messages.format("machine.convert.term.inState", from);
        };
    }

    /** Why the column is not just the sum: a complement kept, the K of a JK, the T, one condition from every state. */
    private static Optional<String> shapeWords(ReadEquation equation, ConversionPlan plan, int bit,
                                                         int pinOfFlipFlop, String state) {
        List<String> parts = new ArrayList<>();
        if (plan.codes().storesComplement(bit)) {
            parts.add(Messages.format("machine.convert.equation.complementStored", state));
        }
        switch (equation.shape()) {
            case SAME_FROM_EVERY_STATE, COMPLEMENT_OF_SAME_FROM_EVERY_STATE -> parts.add(Messages.format(
                    "machine.convert.equation.same", ExpressionText.of(equation.terms().getFirst().condition())));
            case SUM_XOR_FLIP_FLOP -> parts.add(Messages.text("machine.convert.equation.t"));
            default -> {
                // a plain sum, or its complement: said by the K and the kept complement
            }
        }
        if (plan.table().flipFlops() == FlipFlopKind.JK && pinOfFlipFlop == 1) {
            parts.add(Messages.text("machine.convert.equation.k"));
        }
        return parts.isEmpty() ? Optional.empty() : Optional.of(String.join(" ", parts));
    }

    /** The minimized equations, each term in words: for a table too big for a map. */
    static List<EquationText> minimizedEquations(Minimization minimization) {
        List<EquationText> texts = new ArrayList<>();
        List<String> names = minimization.spec().inputNames();
        for (int output = 0; output < minimization.outputs().size(); output++) {
            List<String> words = new ArrayList<>();
            for (Term term : minimization.outputs().get(output).terms()) {
                words.add(Messages.format("machine.convert.term.minimized", TermText.product(term, names),
                        values(term, names)));
            }
            texts.add(new EquationText(minimization.spec().outputNames().get(output), words,
                    TermText.typedExpression(minimization, output)));
        }
        return texts;
    }

    /** «Q1 = 0, Q0 = 1, x = 1»: the variables the term keeps and their values. */
    private static String values(Term term, List<String> names) {
        List<String> parts = new ArrayList<>();
        for (int input = 0; input < names.size(); input++) {
            if (term.uses(input, names.size())) {
                parts.add(names.get(input) + " = " + (term.valueOf(input, names.size()) ? 1 : 0));
            }
        }
        return parts.isEmpty() ? Messages.text("machine.convert.term.always") : String.join(LIST_SEPARATOR, parts);
    }

    // --- step 5 ---

    static String flipFlopName(FlipFlopKind kind) {
        return switch (kind) {
            case D -> "D";
            case JK -> "JK";
            case T -> "T";
        };
    }

    static String gatesName(GeneratorOptions.GateStyle gates) {
        return Messages.text(switch (gates) {
            case AND_OR_NOT -> "machine.convert.gates.andOrNot";
            case NAND_ONLY -> "machine.convert.gates.nandOnly";
            case NOR_ONLY -> "machine.convert.gates.norOnly";
        });
    }

    /** «Lo que se va a crear»: the flip-flops, the gates, the pins. */
    static List<String> whatIsCreated(ConversionPlan plan, ConversionCost cost, StateMachine machine) {
        List<String> lines = new ArrayList<>();
        lines.add(Messages.format("machine.convert.create.flipFlopLine", plan.codes().bitCount(),
                flipFlopName(plan.options().flipFlops())));
        if (plan.codes().storesComplement(0)) {
            lines.add(Messages.format("machine.convert.create.complementLine", initialName(machine)));
        }
        cost.gates().ifPresent(gates -> lines.add(Messages.format("machine.convert.create.gatesLine",
                KarnaughMaps.costText(gates))));
        List<String> pins = new ArrayList<>(List.of("CLK", "RST"));
        pins.addAll(machine.inputNames());
        pins.addAll(machine.outputNames());
        lines.add(Messages.format("machine.convert.create.pins", String.join(LIST_SEPARATOR, pins)));
        return lines;
    }

    /** «✓ El circuito hace lo mismo que la máquina…», or where it differs. */
    static String check(ConversionCheck check, StateMachine machine) {
        if (check.passed()) {
            return check.exhaustive() ? Messages.format("machine.convert.check.passed", check.statesChecked())
                    : Messages.format("machine.convert.check.sampled", check.combinations());
        }
        return check.mismatch().map(mismatch -> Messages.format("machine.convert.check.failed",
                        stateName(machine, mismatch.stateId()), inputs(mismatch.inputs()), mismatch.output(),
                        mismatch.expected() ? 1 : 0))
                .orElseGet(() -> Messages.text("machine.convert.check.error"));
    }

    private static String inputs(Map<String, Boolean> inputs) {
        if (inputs.isEmpty()) {
            return Messages.text("machine.convert.check.noInputs");
        }
        return inputs.entrySet().stream().map(entry -> entry.getKey() + " = " + (entry.getValue() ? 1 : 0))
                .collect(Collectors.joining(LIST_SEPARATOR));
    }

    // --- shared ---

    static String stateName(StateMachine machine, String stateId) {
        return machine.state(stateId).map(MachineState::name).orElse(stateId);
    }

    private static String initialName(StateMachine machine) {
        return machine.initialStateId().map(id -> stateName(machine, id)).orElse("");
    }
}
