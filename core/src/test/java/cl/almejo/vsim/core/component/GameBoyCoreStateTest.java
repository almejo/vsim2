package cl.almejo.vsim.core.component;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState.Register;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Flags;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import org.junit.jupiter.api.Test;

/** The one mapping from a register or a flag of the part to the core's state, and the mark of what a cycle changed. */
class GameBoyCoreStateTest {

    private static Sm83State state(int flags, int accumulator, int programCounter) {
        Sm83State.Registers registers = new Sm83State.Registers(accumulator, flags, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66,
                0xFFFE, programCounter);
        return new Sm83State(registers, false, Sm83State.Mode.RUNNING, null,
                new Sm83State.Instruction(0, 0, false, 0, 0),
                new Sm83State.Progress(false, false, -1, -1, 0, 0, Sm83Access.none(0), 0));
    }

    @Test
    void eachRegisterReadsItsOwnValue() {
        Sm83State state = state(0xB0, 0x77, 0x0150);
        assertThat(Register.values()).extracting(register -> GameBoyCoreState.value(state, register))
                .containsExactly(0x77, 0xB0, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x0150, 0xFFFE, 1, 0, 1, 1);
    }

    @Test
    void eachFlagReadsItsOwnBitOfF() {
        for (Register flag : new Register[] {Register.FLAG_Z, Register.FLAG_N, Register.FLAG_H, Register.FLAG_C}) {
            int mask = switch (flag) {
                case FLAG_Z -> Sm83Flags.ZERO;
                case FLAG_N -> Sm83Flags.SUBTRACT;
                case FLAG_H -> Sm83Flags.HALF_CARRY;
                default -> Sm83Flags.CARRY;
            };
            assertThat(GameBoyCoreState.value(state(mask, 0, 0), flag)).as("%s alone", flag).isOne();
            assertThat(GameBoyCoreState.value(state(Sm83Flags.ALL & ~mask, 0, 0), flag)).as("%s off", flag).isZero();
        }
    }

    @Test
    void aCycleMarksTheRegistersAndTheFlagsThatChanged() {
        int changed = GameBoyCoreState.changedBetween(state(Sm83Flags.ZERO, 0x01, 0x0100),
                state(Sm83Flags.ZERO | Sm83Flags.CARRY, 0x02, 0x0100));
        GameBoyCoreState shown = new GameBoyCoreState(state(0, 0, 0), changed, Sm83Access.none(0), false, false,
                false);
        assertThat(Register.values()).filteredOn(shown::changed)
                .containsExactly(Register.A, Register.F, Register.FLAG_C);
    }

    @Test
    void nothingChangedMarksNothing() {
        assertThat(GameBoyCoreState.changedBetween(state(0x50, 3, 9), state(0x50, 3, 9))).isZero();
    }
}
