package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.Expression;
import cl.almejo.vsim.core.logic.GateCost;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.TermText;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps 2–4 of «Convertir a circuito»: codes, transition table, minimization, read equations, costs and blockers. */
class MachineConversionTest {

    private static final LogicValue X = LogicValue.DONT_CARE;
    private static final LogicValue ZERO = LogicValue.ZERO;
    private static final LogicValue ONE = LogicValue.ONE;

    @Test
    void theDetectorsStatesAreNumberedInDiagramOrderFromTheInitialState() {
        StateCodes binary = MachineConversion.codes(ConversionMachines.detector(), StateEncoding.BINARY);
        StateCodes gray = MachineConversion.codes(ConversionMachines.detector(), StateEncoding.GRAY);
        StateCodes oneHot = MachineConversion.codes(ConversionMachines.detector(), StateEncoding.ONE_HOT);

        assertThat(binary.bitNames()).containsExactly("Q1", "Q0");
        assertThat(binary.codeByStateId()).containsExactly(Map.entry("s0", "00"), Map.entry("s1", "01"),
                Map.entry("s2", "10"));
        assertThat(binary.unusedCodes()).containsExactly("11");
        assertThat(gray.codeByStateId()).containsExactly(Map.entry("s0", "00"), Map.entry("s1", "01"),
                Map.entry("s2", "11"));
        assertThat(gray.unusedCodes()).containsExactly("10");
        assertThat(oneHot.bitNames()).containsExactly("QS0", "QS1", "QS2");
        assertThat(oneHot.codeByStateId()).containsExactly(Map.entry("s0", "000"), Map.entry("s1", "110"),
                Map.entry("s2", "101"));
        assertThat(oneHot.unusedCodes()).isEmpty();
        assertThat(oneHot.storesComplement(0)).as("S0's flip-flop keeps its complement").isTrue();
        assertThat(oneHot.storesComplement(1)).isFalse();
        assertThat(binary.storesComplement(0)).isFalse();
    }

    @Test
    void theInitialStateGetsTheAllZeroCodeEvenWhenItIsNotTheFirstState() {
        StateMachine machine = ConversionMachines.initialNotFirst();

        StateCodes binary = MachineConversion.codes(machine, StateEncoding.BINARY);
        StateCodes oneHot = MachineConversion.codes(machine, StateEncoding.ONE_HOT);

        assertThat(binary.codeByStateId()).containsExactly(Map.entry("s0", "00"), Map.entry("s2", "01"),
                Map.entry("s1", "10"), Map.entry("u", "11"));
        assertThat(oneHot.bitNames()).containsExactly("QS0", "QS2", "QS1", "QU");
    }

    @Test
    void aMachineWithOneStateStillHasOneFlipFlop() {
        StateMachine single = StateMachine.initial();

        assertThat(MachineConversion.codes(single, StateEncoding.BINARY).bitNames()).containsExactly("Q0");
        assertThat(MachineConversion.codes(single, StateEncoding.GRAY).codeByStateId()).containsEntry("s0", "0");
    }

    @Test
    void theDetectorsTableHasEveryCodeWithEveryInputAndTheUnusedCodeIsNoImporta() {
        StateMachine detector = ConversionMachines.detector();
        TransitionTable table = MachineConversion.table(detector,
                MachineConversion.codes(detector, StateEncoding.GRAY), FlipFlopKind.D);

        assertThat(table.inputBitNames()).containsExactly("x");
        assertThat(table.excitationNames()).containsExactly("D1", "D0");
        assertThat(table.outputBitNames()).containsExactly("Z");
        assertThat(table.rows()).hasSize(8);
        assertThat(table.rows().stream().map(row -> row.code() + row.inputs()).toList())
                .containsExactly("000", "001", "010", "011", "100", "101", "110", "111");
        TransitionRow fromS1WithOne = table.rows().get(3);
        assertThat(fromS1WithOne.stateId()).contains("s1");
        assertThat(fromS1WithOne.nextStateId()).contains("s2");
        assertThat(fromS1WithOne.nextCode()).contains("11");
        assertThat(fromS1WithOne.transitionId()).contains("t2");
        assertThat(fromS1WithOne.excitation()).containsExactly(ONE, ONE);
        TransitionRow unused = table.rows().get(4);
        assertThat(unused.unused()).isTrue();
        assertThat(unused.excitation()).containsExactly(X, X);
        assertThat(unused.outputs()).containsExactly(X);
        assertThat(table.spec()).isPresent();
        assertThat(table.spec().orElseThrow().inputNames()).containsExactly("Q1", "Q0", "x");
        assertThat(table.spec().orElseThrow().outputNames()).containsExactly("D1", "D0", "Z");
    }

    @Test
    void grayGivesTheMockupsEquationsForTheDetector() {
        ConversionPlan plan = MachineConversion.plan(ConversionMachines.detector(), ConversionOptions.DEFAULTS);

        assertThat(equations(plan)).containsExactly("D1 = Q0·x", "D0 = x", "Z = Q1");
        assertThat(plan.mapFits()).isTrue();
        assertThat(plan.available()).isTrue();
    }

    @Test
    void mapsFitUpToFiveVariablesDrawnAsTwoMaps() {
        ConversionOptions binary = ConversionOptions.DEFAULTS.withEncoding(StateEncoding.BINARY);

        ConversionPlan five = MachineConversion.plan(ConversionMachines.ring(5, 2), binary);
        ConversionPlan six = MachineConversion.plan(ConversionMachines.ring(5, 3), binary);

        assertThat(five.table().variableCount()).isEqualTo(5);
        assertThat(five.mapFits()).isTrue();
        assertThat(six.table().variableCount()).isEqualTo(6);
        assertThat(six.mapFits()).isFalse();
    }

    @Test
    void binaryGivesTheMockupsEquationsForTheDetector() {
        ConversionPlan plan = MachineConversion.plan(ConversionMachines.detector(),
                ConversionOptions.DEFAULTS.withEncoding(StateEncoding.BINARY));

        assertThat(equations(plan)).containsExactly("D1 = Q0·x + Q1·x", "D0 = Q1'·Q0'·x", "Z = Q1");
    }

    @Test
    void oneFlipFlopPerStateReadsEachEquationFromTheArrowsThatArrive() {
        ConversionPlan plan = MachineConversion.plan(ConversionMachines.detector(),
                ConversionOptions.DEFAULTS.withEncoding(StateEncoding.ONE_HOT));

        assertThat(plan.minimization()).isEmpty();
        assertThat(plan.equations()).extracting(ReadEquation::column).containsExactly("DS0", "DS1", "DS2", "Z");
        ReadEquation toS0 = plan.equations().get(0);
        assertThat(toS0.shape()).as("S0's flip-flop keeps the complement: DS0 = (x')' = x")
                .isEqualTo(ReadEquation.Shape.COMPLEMENT_OF_SAME_FROM_EVERY_STATE);
        assertThat(toS0.expression()).isEqualTo(new Expression.Variable("x"));
        assertThat(toS0.terms()).extracting(ReadEquation.Term::reason).containsExactly(ReadEquation.Reason.ARROW,
                ReadEquation.Reason.OTHERWISE, ReadEquation.Reason.ARROW);
        assertThat(plan.equations().get(1).expression()).as("in S0 is QS0 = 0").isEqualTo(new Expression.And(
                List.of(new Expression.Not(new Expression.Variable("QS0")), new Expression.Variable("x"))));
        assertThat(plan.equations().get(2).expression())
                .isEqualTo(new Expression.Or(List.of(and("QS1", "x"), and("QS2", "x"))));
        ReadEquation output = plan.equations().get(3);
        assertThat(output.expression()).isEqualTo(new Expression.Variable("QS2"));
        assertThat(output.terms()).extracting(ReadEquation.Term::reason)
                .containsExactly(ReadEquation.Reason.IN_STATE);
    }

    @Test
    void jkAndTGiveTheExcitationOfATwoBitCounter() {
        StateMachine counter = ConversionMachines.counter();

        ConversionPlan jk = MachineConversion.plan(counter,
                new ConversionOptions(StateEncoding.BINARY, FlipFlopKind.JK, GeneratorOptions.DEFAULTS));
        ConversionPlan toggle = MachineConversion.plan(counter,
                new ConversionOptions(StateEncoding.BINARY, FlipFlopKind.T, GeneratorOptions.DEFAULTS));

        assertThat(jk.table().excitationNames()).containsExactly("J1", "K1", "J0", "K0");
        assertThat(jk.table().rows().get(0).excitation()).containsExactly(ZERO, X, ONE, X);
        assertThat(jk.table().rows().get(3).excitation()).containsExactly(X, ONE, X, ONE);
        assertThat(equations(jk)).containsExactly("J1 = Q0", "K1 = Q0", "J0 = 1", "K0 = 1");
        assertThat(equations(toggle)).containsExactly("T1 = Q0", "T0 = 1");
    }

    @Test
    void aMealyOutputDependsOnTheInputsAndAMooreOutputOnlyOnTheState() {
        ConversionPlan mealy = MachineConversion.plan(ConversionMachines.mealy(),
                ConversionOptions.DEFAULTS.withEncoding(StateEncoding.BINARY));
        ConversionPlan moore = MachineConversion.plan(ConversionMachines.detector(), ConversionOptions.DEFAULTS);

        assertThat(equations(mealy)).containsExactly("D0 = x", "Z = Q0·x");
        assertThat(moore.minimization().orElseThrow().outputs().get(2).terms())
                .allSatisfy(term -> assertThat(term.uses(2, 3)).isFalse());
    }

    @Test
    void aBusMachinesInputBitsAreCalledAsItsConditionsCallThemAndItsOutputBitsAfterTheBusPin() {
        StateMachine bus = ConversionMachines.bus();
        TransitionTable table = MachineConversion.table(bus, MachineConversion.codes(bus, StateEncoding.BINARY),
                FlipFlopKind.D);

        assertThat(table.inputBitNames()).containsExactly("a", "b");
        assertThat(table.outputBitNames()).containsExactly("out0", "out1");
        assertThat(equations(MachineConversion.plan(bus, ConversionOptions.DEFAULTS)))
                .containsExactly("D0 = a·b' + Q0·b'", "out0 = Q0'", "out1 = Q0·b");
    }

    @Test
    void anInputNoConditionReadsIsNotAColumn() {
        StateMachine detector = ConversionMachines.detector();
        StateMachine withUnusedInput = detector.withPinNames(List.of("x", "y"), detector.outputNames());

        TransitionTable table = MachineConversion.table(withUnusedInput,
                MachineConversion.codes(withUnusedInput, StateEncoding.GRAY), FlipFlopKind.D);

        assertThat(table.inputBitNames()).containsExactly("x");
    }

    @Test
    void stateBitsGetAnotherNameWhenAPinAlreadyHasTheirs() {
        StateMachine detector = ConversionMachines.detector();
        StateMachine clash = detector.withPinNames(List.of("x", "q0"), List.of("Z", "D1"));

        StateCodes codes = MachineConversion.codes(clash, StateEncoding.BINARY);
        TransitionTable table = MachineConversion.table(clash, codes, FlipFlopKind.D);

        assertThat(codes.bitNames()).doesNotContain("Q0").doesNotHaveDuplicates();
        assertThat(table.excitationNames()).doesNotContain("D1");
        assertThat(table.spec()).isPresent();
    }

    @Test
    void aMachineTooBigForATruthTableCanOnlyBeBuiltWithOneFlipFlopPerState() {
        StateMachine big = ConversionMachines.ring(64, 5);

        ConversionPlan binary = MachineConversion.plan(big, ConversionOptions.DEFAULTS.withEncoding(
                StateEncoding.BINARY));
        ConversionPlan oneHot = MachineConversion.plan(big, ConversionOptions.DEFAULTS.withEncoding(
                StateEncoding.ONE_HOT));
        Map<StateEncoding, ConversionCost> costs = MachineConversion.costs(big, FlipFlopKind.D,
                GeneratorOptions.GateStyle.AND_OR_NOT);

        assertThat(binary.available()).isFalse();
        assertThat(binary.unavailableReason()).contains(MachineConversion.TOO_MANY_VARIABLES);
        assertThat(binary.mapFits()).isFalse();
        assertThat(oneHot.available()).isTrue();
        assertThat(oneHot.equations()).hasSize(65);
        assertThat(costs.get(StateEncoding.GRAY).available()).isFalse();
        assertThat(costs.get(StateEncoding.ONE_HOT).flipFlops()).isEqualTo(64);
        assertThat(costs.get(StateEncoding.ONE_HOT).gates()).isPresent();
    }

    @Test
    void theCostsOfTheDetectorAreTheMockupsCards() {
        Map<StateEncoding, ConversionCost> costs = MachineConversion.costs(ConversionMachines.detector(),
                FlipFlopKind.D, GeneratorOptions.GateStyle.AND_OR_NOT);

        assertThat(costs.get(StateEncoding.GRAY).flipFlops()).isEqualTo(2);
        assertThat(costs.get(StateEncoding.GRAY).gates().orElseThrow().gatesByType()).containsExactly(
                Map.entry("and2", 1));
        assertThat(costs.get(StateEncoding.ONE_HOT).flipFlops()).isEqualTo(3);
        assertThat(costs.get(StateEncoding.ONE_HOT).gates().orElseThrow().gatesByType()).containsExactly(
                Map.entry("and2", 3), Map.entry("or2", 1), Map.entry("not", 1));
    }

    @Test
    void oneFlipFlopPerStateBuildsWithOnlyNandOrOnlyNorToo() {
        for (GeneratorOptions.GateStyle style : List.of(GeneratorOptions.GateStyle.NAND_ONLY,
                GeneratorOptions.GateStyle.NOR_ONLY)) {
            String family = style == GeneratorOptions.GateStyle.NAND_ONLY ? "NAND" : "NOR";

            ConversionCost oneHot = MachineConversion.costs(ConversionMachines.detector(), FlipFlopKind.T, style)
                    .get(StateEncoding.ONE_HOT);

            assertThat(oneHot.gates().orElseThrow().gatesByType().keySet()).as("%s", style)
                    .allSatisfy(key -> assertThat(GateCost.familyOfKey(key)).isEqualTo(family));
        }
    }

    @Test
    void aRisingEdgeMachineCountsTheClocksInverter() {
        Map<StateEncoding, ConversionCost> costs = MachineConversion.costs(ConversionMachines.mealy(),
                FlipFlopKind.D, GeneratorOptions.GateStyle.AND_OR_NOT);

        assertThat(costs.get(StateEncoding.BINARY).gates().orElseThrow().gatesByType()).containsExactly(
                Map.entry("and2", 1), Map.entry("not", 1));
    }

    @Test
    void aMachineWithErrorsCannotBeConvertedAndSaysWhy() {
        StateMachine detector = ConversionMachines.detector();
        StateMachine noInitial = detector.withInitialStateId(Optional.empty());
        StateMachine badCondition = detector.withTransition("t1", arrow -> arrow.withCondition("x +"));
        StateMachine clash = detector.withTransition("t0", arrow -> arrow.withCondition("1"));

        assertThat(MachineConversion.blockers(detector)).isEmpty();
        assertThat(MachineConversion.blockers(noInitial)).containsExactly(MachineConversion.BLOCKED_PREFIX
                + "noInitialState");
        assertThat(MachineConversion.blockers(badCondition)).containsExactly(MachineConversion.BLOCKED_PREFIX
                + "badCondition");
        assertThat(MachineConversion.blockers(clash)).containsExactly(MachineConversion.BLOCKED_PREFIX
                + "nondeterministic");
        assertThat(MachineConversion.blockers(ConversionMachines.initialNotFirst())).isEmpty();
    }

    private static Expression and(String first, String second) {
        return new Expression.And(List.of(new Expression.Variable(first), new Expression.Variable(second)));
    }

    private static List<String> equations(ConversionPlan plan) {
        Minimization minimization = plan.minimization().orElseThrow();
        List<String> lines = new ArrayList<>();
        for (int output = 0; output < minimization.outputs().size(); output++) {
            lines.add(TermText.typedExpression(minimization, output));
        }
        return lines;
    }
}
