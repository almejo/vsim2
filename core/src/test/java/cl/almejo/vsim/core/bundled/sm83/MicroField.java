package cl.almejo.vsim.core.bundled.sm83;

import java.util.List;

/**
 * The fields of a microcode word, lowest bits first: the one place that says which bits each signal takes, for the ROM
 * and for the sheets that split its output.
 */
enum MicroField {
    BASE(MicroSignals.Base.values()),
    STEP(MicroSignals.Step.values()),
    ADDRESS(MicroSignals.Address.values()),
    BUS(MicroSignals.Bus.values()),
    PAIR_SELECT(MicroSignals.PairSelect.values()),
    OPERAND_A(MicroSignals.OperandA.values()),
    OPERAND_B(MicroSignals.OperandB.values()),
    OPERATION(MicroSignals.Operation.values()),
    BYTE_STORE(MicroSignals.ByteStore.values()),
    PAIR_STORE(MicroSignals.PairStore.values()),
    PAIR_SOURCE(MicroSignals.PairSource.values()),
    STACK_POINTER(MicroSignals.StackPointer.values()),
    PROGRAM_COUNTER(MicroSignals.ProgramCounter.values()),
    LATCH_STORE(MicroSignals.LatchStore.values()),
    ZERO_FLAG(MicroSignals.ZeroFlag.values()),
    SUBTRACT_FLAG(MicroSignals.SubtractFlag.values()),
    HALF_CARRY_FLAG(MicroSignals.HalfCarryFlag.values()),
    CARRY_FLAG(MicroSignals.CarryFlag.values()),
    NEXT(MicroSignals.Next.values()),
    EFFECT(MicroSignals.Effect.values());

    /** The bits of the whole word. */
    static final int WORD_WIDTH = widthUpTo(values().length);

    private final List<MicroSignals.Signal> signals;
    private final int width;

    MicroField(MicroSignals.Signal... signals) {
        this.signals = List.of(signals);
        width = Integer.SIZE - Integer.numberOfLeadingZeros(signals.length - 1);
    }

    private static int widthUpTo(int fieldCount) {
        int total = 0;
        for (int index = 0; index < fieldCount; index++) {
            total += values()[index].width;
        }
        return total;
    }

    /** Its values, each at the position of its code; the first is the one of a row that does not say it. */
    List<MicroSignals.Signal> signals() {
        return signals;
    }

    int width() {
        return width;
    }

    /** Its lowest bit in the word. */
    int firstBit() {
        return widthUpTo(ordinal());
    }

    /** The field {@code signal} belongs to. */
    static MicroField of(MicroSignals.Signal signal) {
        for (MicroField field : values()) {
            if (field.signals.contains(signal)) {
                return field;
            }
        }
        throw new IllegalArgumentException("No field has the signal " + signal);
    }
}
