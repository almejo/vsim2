package cl.almejo.vsim.ui.i18n;

import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.problems.MachineProblemText;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A machine sentence that inserts a name the user gave (a state, an arrow's ends, a pin) puts it between quotes, so
 * it reads as a name: «El estado «Falla» no se alcanza…». The placeholders that receive names are listed here, key by
 * key; every other placeholder of the machine keys is a number, a code, an equation or a text already quoted, and the
 * lists of names are quoted name by name in the Java.
 */
class MachineNamesQuotedTest {

    private static final String SPANISH_OPEN = "«";
    private static final String SPANISH_CLOSE = "»";
    private static final String ENGLISH_OPEN = "“";
    private static final String ENGLISH_CLOSE = "”";

    /** Key → the placeholders that receive one name each. */
    private static final Map<String, List<Integer>> NAMES = new TreeMap<>();

    static {
        NAMES.put("machine.stateName.taken", List.of(0));
        NAMES.put("machine.outputs.reserved", List.of(0));
        NAMES.put("machine.outputs.repeated", List.of(0));
        NAMES.put("machine.kindChange.added", List.of(0, 1));
        NAMES.put("machine.kindChange.initialOutputs", List.of(0));
        for (String prefix : List.of("problem.machine.", "problem.machine.short.")) {
            NAMES.put(prefix + "badCondition", List.of(1, 2));
            NAMES.put(prefix + "outputWithoutSlash", List.of(1, 2));
            NAMES.put(prefix + "badConditionNoColumn", List.of(1, 2));
            NAMES.put(prefix + "twoOtherwise", List.of(0));
            NAMES.put(prefix + "nondeterministic", List.of(0));
            NAMES.put(prefix + "nondeterministicAlways", List.of(0));
            NAMES.put(prefix + "readsOutputOrReserved", List.of(1, 2));
            NAMES.put(prefix + "unreachable", List.of(0));
            NAMES.put(prefix + "stays", List.of(0));
            NAMES.put(prefix + "staysAlways", List.of(0));
            NAMES.put(prefix + "outputNeverAssigned", List.of(0));
            NAMES.put(prefix + "unusedInput", List.of(0));
            NAMES.put(prefix + "mooreMealyClash", List.of(1, 2, 3));
        }
        NAMES.put("machine.pins.unused.tooltip", List.of(0));
        NAMES.put("machine.pins.remove.tooltip", List.of(0));
        NAMES.put("machine.pins.uses.tooltip", List.of(0));
        NAMES.put("machine.pins.bit.tooltip", List.of(1));
        NAMES.put("machine.pins.input.accessible", List.of(0));
        NAMES.put("machine.pins.output.accessible", List.of(0));
        NAMES.put("machine.pins.problem.reserved", List.of(0));
        NAMES.put("machine.pins.problem.takenInput", List.of(0));
        NAMES.put("machine.pins.problem.takenOutput", List.of(0));
        NAMES.put("machine.test.summary.failure", List.of(1));
        NAMES.put("machine.test.summary.comparedFailure", List.of(1));
        NAMES.put("machine.test.summary.comparedNoValue", List.of(1));
        NAMES.put("machine.test.ghostTip", List.of(0));
        NAMES.put("machine.infer.asyncPinFromLogic", List.of(0));
        NAMES.put("machine.infer.widePin", List.of(0));
        NAMES.put("machine.infer.undefinedFlipFlopInput", List.of(1, 2));
        NAMES.put("machine.infer.undefinedOutput", List.of(0, 1));
        NAMES.put("machine.infer.forbiddenSetAndReset", List.of(0, 1));
        NAMES.put("machine.infer.resetNotToFirstState", List.of(0));
        NAMES.put("machine.infer.resetAlsoLogic", List.of(0));
        NAMES.put("machine.convert.diagram.reset", List.of(0));
        NAMES.put("machine.convert.table.oneHotNote", List.of(0));
        NAMES.put("machine.convert.why.oneHot", List.of(0));
        NAMES.put("machine.convert.equation.arrivals", List.of(0));
        NAMES.put("machine.convert.equation.noArrivals", List.of(0));
        NAMES.put("machine.convert.equation.outputTerms", List.of(0));
        NAMES.put("machine.convert.equation.noOutputTerms", List.of(0));
        NAMES.put("machine.convert.equation.complementStored", List.of(0));
        NAMES.put("machine.convert.term.arrow", List.of(0));
        NAMES.put("machine.convert.term.arrowAlways", List.of(0));
        NAMES.put("machine.convert.term.otherwise", List.of(0));
        NAMES.put("machine.convert.term.stays", List.of(0));
        NAMES.put("machine.convert.term.inState", List.of(0));
        NAMES.put("machine.convert.create.complementLine", List.of(0));
        NAMES.put("machine.convert.check.failed", List.of(0, 2));
    }

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    @Test
    void everyPlaceholderThatReceivesANameIsQuotedInBothBundles() throws IOException {
        List<String> unquoted = new ArrayList<>();
        Properties spanish = load("messages_es");
        Properties english = load("messages_en");
        NAMES.forEach((key, placeholders) -> {
            for (int placeholder : placeholders) {
                check(unquoted, spanish, key, placeholder, SPANISH_OPEN, SPANISH_CLOSE);
                check(unquoted, english, key, placeholder, ENGLISH_OPEN, ENGLISH_CLOSE);
            }
        });
        assertThat(unquoted).isEmpty();
    }

    @Test
    void theUnreachableStateWarningQuotesTheStateInBothLanguages() {
        StateMachine machine = new StateMachine(
                List.of(new MachineState("falla", "Falla", DiagramPoint.ORIGIN, List.of())), List.of(),
                Optional.empty(), List.of(), List.of(), false, false, StateMachine.EDGE_FALLING, List.of());
        MachineFinding finding = new MachineFinding(MachineFinding.Kind.UNREACHABLE_STATE, List.of("falla"),
                List.of(), List.of(), Map.of(), MachineFinding.NO_COLUMN);

        assertThat(MachineProblemText.sentence(finding, machine))
                .isEqualTo("El estado «Falla» no se alcanza desde el inicio.");
        Messages.initialize(Locale.ENGLISH);
        assertThat(MachineProblemText.sentence(finding, machine))
                .isEqualTo("State “Falla” cannot be reached from the start.");
    }

    private static void check(List<String> unquoted, Properties bundle, String key, int placeholder, String open,
                              String close) {
        String text = bundle.getProperty(key);
        String quoted = open + "{" + placeholder + "}" + close;
        if (text == null || !text.contains(quoted)) {
            unquoted.add(key + " {" + placeholder + "} in " + (open.equals(SPANISH_OPEN) ? "es" : "en") + ": " + text);
        }
    }

    private static Properties load(String name) throws IOException {
        Properties properties = new Properties();
        try (InputStream stream = MachineNamesQuotedTest.class.getResourceAsStream("/i18n/" + name + ".properties");
             Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
