package cl.almejo.vsim.ui.problems;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.logic.Bit;
import cl.almejo.vsim.core.logic.ExpressionProblem;
import cl.almejo.vsim.core.machine.MachineConditions;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.simulation.MachineProblem;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.i18n.QuotedNames;
import cl.almejo.vsim.ui.window.InstanceNames;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words of a state machine's problems (hito 2, as in the mockup's «Los problemas, a la vista»): {@link #sentence}
 * says what is wrong inside the machine («El estado C no se alcanza desde el inicio.»), with the states and arrows by
 * their names; {@link #describe} adds which machine, and which copy for the problems of a running copy, for the
 * Problemas list of the whole circuit.
 */
public final class MachineProblemText {

    private static final String LONG = "problem.machine.";
    private static final String SHORT = "problem.machine.short.";
    private static final String LIST_SEPARATOR = ", ";
    private static final String SLASH = "/";
    /** «Z=1» or «Z = 0»: a name given a bit with one «=» (not «==», a comparison). */
    private static final Pattern OUTPUT_ASSIGNMENT = Pattern.compile(
            "(\\p{L}[\\p{L}\\p{Nd}_]*)\\s*=(?!=)\\s*[01](?![\\p{L}\\p{Nd}_])");

    private MachineProblemText() {
    }

    /** «Máquina «Detector»: …», or «Máquina «Detector» en U1 › U3: …» for a running copy. */
    public static String describe(MachineProblem problem, CircuitDocument document) {
        Optional<ComponentDefinition> definition = document.definition(problem.definitionId());
        String machineName = definition.map(ComponentDefinition::name).orElse(problem.definitionId());
        StateMachine machine = definition.flatMap(ComponentDefinition::machine).orElse(StateMachine.initial());
        String sentence = sentence(problem.finding(), machine);
        return problem.instancePath()
                .map(path -> Messages.format("problem.machine.ofCopy", machineName,
                        InstanceNames.path(path, document).orElse(path), sentence))
                .orElseGet(() -> Messages.format("problem.machine.ofMachine", machineName, sentence));
    }

    /** What {@code finding} says about {@code machine}, without naming the machine. */
    public static String sentence(MachineFinding finding, StateMachine machine) {
        return words(finding, machine, LONG);
    }

    /**
     * The same in one short line («A: falta qué pasa con x = 0») for the rows of the machine's Propiedades; the
     * {@link #sentence full sentence} goes in the row's tooltip.
     */
    public static String shortSentence(MachineFinding finding, StateMachine machine) {
        return words(finding, machine, SHORT);
    }

    private static String words(MachineFinding finding, StateMachine machine, String prefix) {
        return switch (finding.kind()) {
            case NO_STATES -> Messages.text(prefix + "noStates");
            case NO_INITIAL_STATE -> Messages.text(prefix + "noInitialState");
            case BAD_CONDITION -> badCondition(finding, machine, prefix);
            case TWO_OTHERWISE -> Messages.format(prefix + "twoOtherwise", stateName(machine, finding),
                    finding.transitionIds().size());
            case NONDETERMINISTIC -> nondeterministic(finding, machine, prefix);
            case READS_OUTPUT_OR_RESERVED -> arrowWords(machine, finding, prefix + "readsOutputOrReserved",
                    QuotedNames.list(finding.names()));
            case TOO_MANY_NAMES -> tooManyNames(finding, machine, prefix);
            case TOO_MANY_STATES -> Messages.format(prefix + "overStates", machine.states().size(),
                    MachineLimits.MAXIMUM_STATES);
            case TOO_MANY_INPUTS -> Messages.format(prefix + "overInputs", machine.inputs().size(),
                    MachineLimits.MAXIMUM_INPUTS);
            case TOO_MANY_OUTPUTS -> Messages.format(prefix + "overOutputs", machine.outputs().size(),
                    MachineLimits.MAXIMUM_OUTPUTS);
            case TOO_MANY_TESTS -> Messages.format(prefix + "overTests", machine.tests().size(),
                    MachineTests.MAXIMUM_TESTS);
            case UNREACHABLE_STATE -> Messages.format(prefix + "unreachable", stateName(machine, finding));
            case STAYS_FOR_SOME_INPUT -> finding.witness().isEmpty()
                    ? Messages.format(prefix + "staysAlways", stateName(machine, finding))
                    : Messages.format(prefix + "stays", stateName(machine, finding),
                    values(finding.witness()));
            case OUTPUT_NEVER_ASSIGNED -> Messages.format(prefix + "outputNeverAssigned", firstName(finding));
            case UNUSED_INPUT -> Messages.format(prefix + "unusedInput", firstName(finding));
            case MOORE_MEALY_CLASH -> mooreMealyClash(finding, machine, prefix);
            case INPUT_UNDEFINED_AT_EDGE -> Messages.format(prefix + "inputUndefined",
                    QuotedNames.list(finding.names()));
            case CLOCK_UNDEFINED -> Messages.format(prefix + "clockUndefined", MachineLimits.CLOCK);
        };
    }

    private static String badCondition(MachineFinding finding, StateMachine machine, String prefix) {
        Optional<MachineTransition> transition = firstTransition(machine, finding);
        String condition = transition.map(MachineTransition::condition).orElse("");
        Optional<String> withSlash = withTheSlash(condition, machine);
        if (withSlash.isPresent()) {
            return arrowWords(machine, finding, prefix + "outputWithoutSlash", withSlash.get());
        }
        Optional<ExpressionProblem> problem = MachineConditions.parse(condition).problem();
        String reason = problem.map(found -> Messages.format(found.messageKey(), found.arguments().toArray()))
                .orElse("");
        if (finding.column() < 0) {
            return arrowWords(machine, finding, prefix + "badConditionNoColumn", reason);
        }
        return arrowWords(machine, finding, prefix + "badCondition", finding.column() + 1, reason);
    }

    /**
     * {@code condition} written as it was surely meant when it holds an output without the slash before it (the
     * user's decision of 2026-11-15: «/» stays the only way, and the problem shows it): «Z=1» → «/ Z=1», «x Z=1» →
     * «x / Z=1»; empty when it has no {@code name=0} or {@code name=1}, or when that name is one of the machine's
     * inputs and not an output («x = 1» is then a comparison a student wrote, not an output).
     */
    private static Optional<String> withTheSlash(String condition, StateMachine machine) {
        Matcher assignment = OUTPUT_ASSIGNMENT.matcher(condition);
        if (condition.contains(SLASH) || !assignment.find()) {
            return Optional.empty();
        }
        String name = assignment.group(1);
        if (machine.inputNames().contains(name) && !machine.outputNames().contains(name)) {
            return Optional.empty();
        }
        String before = condition.substring(0, assignment.start()).strip();
        String outputs = SLASH + " " + condition.substring(assignment.start()).strip();
        return Optional.of(before.isEmpty() ? outputs : before + " " + outputs);
    }

    private static String nondeterministic(MachineFinding finding, StateMachine machine, String prefix) {
        List<String> conditions = finding.transitionIds().stream()
                .map(id -> machine.transition(id).map(MachineTransition::condition).orElse(id)).toList();
        String first = conditions.isEmpty() ? "" : conditions.getFirst();
        String second = conditions.size() < 2 ? "" : conditions.get(1);
        if (finding.witness().isEmpty()) {
            return Messages.format(prefix + "nondeterministicAlways", stateName(machine, finding), first,
                    second);
        }
        return Messages.format(prefix + "nondeterministic", stateName(machine, finding), first, second,
                values(finding.witness()));
    }

    private static String tooManyNames(MachineFinding finding, StateMachine machine, String prefix) {
        String name = firstName(finding);
        return machine.outputNamesUsed().contains(name)
                ? Messages.format(prefix + "tooManyOutputs", name, MachineLimits.MAXIMUM_OUTPUTS)
                : Messages.format(prefix + "tooManyInputs", name, MachineLimits.MAXIMUM_INPUTS);
    }

    private static String mooreMealyClash(MachineFinding finding, StateMachine machine, String prefix) {
        String output = firstName(finding);
        Optional<MachineTransition> transition = firstTransition(machine, finding);
        String arrowValue = transition.flatMap(found -> valueOf(found.outputs(), output)).orElse("");
        String stateValue = transition.flatMap(found -> machine.state(found.fromId()))
                .flatMap(state -> valueOf(state.outputs(), output)).orElse("");
        return arrowWords(machine, finding, prefix + "mooreMealyClash", output, arrowValue, stateValue);
    }

    private static Optional<String> valueOf(List<OutputAssignment> assignments, String output) {
        return assignments.stream().filter(assignment -> assignment.output().equals(output)).findFirst()
                .map(assignment -> Bit.text(assignment.value()));
    }

    /** A sentence about the finding's first arrow: {0} its condition, {1} and {2} its ends, then {@code more}. */
    private static String arrowWords(StateMachine machine, MachineFinding finding, String key, Object... more) {
        Optional<MachineTransition> transition = firstTransition(machine, finding);
        List<Object> arguments = new ArrayList<>();
        arguments.add(transition.map(MachineTransition::condition).orElse(""));
        arguments.add(transition.map(found -> nameOf(machine, found.fromId())).orElse(""));
        arguments.add(transition.map(found -> nameOf(machine, found.toId())).orElse(""));
        arguments.addAll(List.of(more));
        return Messages.format(key, arguments.toArray());
    }

    private static Optional<MachineTransition> firstTransition(StateMachine machine, MachineFinding finding) {
        return finding.transitionIds().stream().findFirst().flatMap(machine::transition);
    }

    private static String stateName(StateMachine machine, MachineFinding finding) {
        return finding.stateIds().stream().findFirst().map(id -> nameOf(machine, id)).orElse("");
    }

    private static String nameOf(StateMachine machine, String stateId) {
        return machine.state(stateId).map(MachineState::name).orElse(stateId);
    }

    private static String firstName(MachineFinding finding) {
        return finding.names().stream().findFirst().orElse("");
    }

    /** «x = 1, y = 0». */
    private static String values(Map<String, Boolean> witness) {
        List<String> parts = new ArrayList<>();
        witness.forEach((name, value) -> parts.add(Messages.format("problem.machine.value", name, Bit.number(value))));
        return String.join(LIST_SEPARATOR, parts);
    }
}
