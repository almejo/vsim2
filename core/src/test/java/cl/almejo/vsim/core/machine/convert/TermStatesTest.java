package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What a minimized term says in state words: which states its state-bit literals select. */
class TermStatesTest {

    private static final List<String> NAMES = List.of("Q1", "Q0", "x");

    private final StateMachine detector = ConversionMachines.detector();

    private TermStates binary(long mask, long value) {
        return TermStates.of(new Term(mask, value), NAMES, MachineConversion.codes(detector, StateEncoding.BINARY),
                detector);
    }

    private TermStates gray(long mask, long value) {
        return TermStates.of(new Term(mask, value), NAMES, MachineConversion.codes(detector, StateEncoding.GRAY),
                detector);
    }

    @Test
    void aTermThatFixesEveryStateBitNamesOneState() {
        TermStates states = binary(0b111, 0b011);

        assertThat(states.stateNames()).containsExactly("S1");
        assertThat(states.anyState()).isFalse();
        assertThat(states.bitLiterals()).containsExactly("Q1 = 0", "Q0 = 1");
        assertThat(states.inputLiterals()).containsExactly("x = 1");
    }

    @Test
    void aTermThatFixesOneBitNamesEveryStateWithThatBit() {
        assertThat(binary(0b010, 0b000).stateNames()).containsExactly("S0", "S2");
        assertThat(binary(0b010, 0b000).inputLiterals()).isEmpty();
    }

    @Test
    void aTermWithoutStateBitsIsInAnyState() {
        TermStates states = binary(0b001, 0b000);

        assertThat(states.anyState()).isTrue();
        assertThat(states.stateNames()).isEmpty();
        assertThat(states.bitLiterals()).isEmpty();
        assertThat(states.inputLiterals()).containsExactly("x = 0");
    }

    @Test
    void unusedCodesAreDontCaresAndAreNotNamed() {
        // binary 11 is unused: Q1 = 1 selects only S2 (10)
        assertThat(binary(0b100, 0b100).stateNames()).containsExactly("S2");
        // Gray 10 is unused: Q1 = 1, Q0 = 0 is a code no state has
        TermStates none = gray(0b110, 0b100);
        assertThat(none.stateNames()).isEmpty();
        assertThat(none.anyState()).isFalse();
    }

    @Test
    void grayCodesSelectByTheirOwnBits() {
        assertThat(gray(0b010, 0b010).stateNames()).containsExactly("S1", "S2");
        assertThat(gray(0b100, 0b100).stateNames()).containsExactly("S2");
    }

    @Test
    void oneHotTermsReadTheirStoredBits() {
        StateCodes oneHot = MachineConversion.codes(detector, StateEncoding.ONE_HOT);
        List<String> names = List.of("QS0", "QS1", "QS2", "x");

        // S2 = 101: QS0 = 1 and QS2 = 1 name only S2
        TermStates states = TermStates.of(new Term(0b1010, 0b1010), names, oneHot, detector);

        assertThat(states.stateNames()).containsExactly("S2");
        assertThat(states.bitLiterals()).containsExactly("QS0 = 1", "QS2 = 1");
    }
}
