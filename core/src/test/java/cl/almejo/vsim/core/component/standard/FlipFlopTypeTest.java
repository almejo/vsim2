package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.GateHarness;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The one description of the flip-flops («¿Qué máquina es?» and «Convertir a circuito» read it): every flip-flop type
 * has its entry, and its next Q is what the simulated flip-flop does on the edge, for every Q and every data bit.
 */
class FlipFlopTypeTest {

    @Test
    void everyFlipFlopTypeHasItsEntryAndNothingElseHasOne() {
        assertThat(SequentialTypes.FLIP_FLOPS).allMatch(typeId -> FlipFlopType.of(typeId).isPresent());
        assertThat(FlipFlopType.of(StandardComponentTypes.AND)).isEmpty();
    }

    @Test
    void jkHoldsResetsSetsAndToggles() {
        assertThat(FlipFlopType.JK.next(true, List.of(false, false))).contains(true);
        assertThat(FlipFlopType.JK.next(true, List.of(false, true))).contains(false);
        assertThat(FlipFlopType.JK.next(false, List.of(true, false))).contains(true);
        assertThat(FlipFlopType.JK.next(true, List.of(true, true))).contains(false);
        assertThat(FlipFlopType.SET_RESET.next(false, List.of(true, true))).isEmpty();
    }

    @Test
    void theNextQIsWhatTheSimulatedFlipFlopDoesOnTheEdge() {
        for (FlipFlopType type : FlipFlopType.values()) {
            ComponentType component = StandardComponentTypes.registry().require(type.typeId());
            for (boolean before : List.of(false, true)) {
                for (int data = 0; data < 1 << type.dataPins().size(); data++) {
                    List<Boolean> bits = bits(data, type.dataPins().size());
                    Optional<Boolean> expected = type.next(before, bits);
                    assertThat(simulated(component, type, before, bits)).as("%s Q=%s data=%s", type, before, bits)
                            .isEqualTo(expected);
                }
            }
        }
    }

    /**
     * Q after one falling edge with {@code bits} on the data pins, Q being {@code before} first; empty when Q and Q̅
     * are no code (equal, or undefined).
     */
    private static Optional<Boolean> simulated(ComponentType component, FlipFlopType type, boolean before,
            List<Boolean> bits) {
        int clock = pinNamed(component, SequentialTypes.CLOCK_PIN);
        GateHarness harness = new GateHarness(type.typeId()).advance(2);
        if (before) {
            List<Boolean> setting = type == FlipFlopType.TOGGLE ? List.of(true) : settingToOne(type);
            drive(harness, component, type, setting);
            harness.set(clock, Value.ONE).advance(2).set(clock, Value.ZERO).advance(2);
        }
        drive(harness, component, type, bits);
        harness.set(clock, Value.ONE).advance(2).set(clock, Value.ZERO).advance(2);
        Value output = harness.output(pinNamed(component, SequentialTypes.OUTPUT_PIN));
        Value notOutput = harness.output(pinNamed(component, SequentialTypes.NOT_OUTPUT_PIN));
        boolean code = output.isFullyDefined() && notOutput.equals(output.not());
        return code ? Optional.of(output.equals(Value.ONE)) : Optional.empty();
    }

    /** The data bits that set Q to 1 from 0: D = 1, J K = 10, S R = 10. */
    private static List<Boolean> settingToOne(FlipFlopType type) {
        List<Boolean> setting = new ArrayList<>();
        for (int index = 0; index < type.dataPins().size(); index++) {
            setting.add(index == 0);
        }
        return setting;
    }

    private static void drive(GateHarness harness, ComponentType component, FlipFlopType type, List<Boolean> bits) {
        for (int index = 0; index < bits.size(); index++) {
            harness.set(pinNamed(component, type.dataPins().get(index)), Value.of(bits.get(index)));
        }
    }

    private static List<Boolean> bits(int data, int count) {
        List<Boolean> bits = new ArrayList<>();
        for (int index = count - 1; index >= 0; index--) {
            bits.add((data >> index & 1) == 1);
        }
        return bits;
    }

    private static int pinNamed(ComponentType type, String name) {
        return type.pins().stream().map(PinSpec::name).toList().indexOf(name);
    }
}
