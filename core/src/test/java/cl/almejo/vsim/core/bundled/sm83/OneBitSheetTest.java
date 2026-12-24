package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import org.junit.jupiter.api.Test;

/** «Un bit» alone, over all its inputs. */
class OneBitSheetTest {

    private static final int INPUT_BITS = 6;

    @Test
    void isDrawnCleanly() {
        ExampleChecks.assertCleanBody(OneBitSheet.body());
    }

    @Test
    void addsSubtractsAndDoesTheLogicOfOneBit() {
        SheetBench bench = new SheetBench(OneBitSheet.body());
        for (int inputs = 0; inputs < 1 << INPUT_BITS; inputs++) {
            int left = inputs & 1;
            int right = inputs >> 1 & 1;
            int subtract = inputs >> 2 & 1;
            int carryIn = inputs >> 3 & 1;
            OneBitSheet.Choice choice = OneBitSheet.Choice.values()[inputs >> 4];
            bench.set("A", left).set("B", right).set("RESTA", subtract).set("ENTRA", carryIn)
                    .set("ELIGE", choice.ordinal()).settle();
            int operand = subtract == 1 ? 1 - right : right;
            int total = left + operand + carryIn;
            int expected = switch (choice) {
                case SUM -> total % 2;
                case XOR -> left ^ operand;
                case AND -> left & operand;
                case OR -> left | operand;
            };
            assertThat(bench.output("RES")).as("%s of inputs %s", choice, Integer.toBinaryString(inputs))
                    .isEqualTo(expected);
            assertThat(bench.output("SALE")).as("carry of inputs %s", Integer.toBinaryString(inputs))
                    .isEqualTo(total / 2);
        }
    }
}
