package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.value.Value;

/**
 * How the parts on the Game Boy's bus read their input pins: a number, a bit, a strobe, the clock, and the access the
 * address and the strobes ask for at an edge. One reading for the system, the cartridge and the sound.
 */
final class GameBoyBusPins {

    /** What an input pin that is not a 0 or a 1 reads as. */
    static final int UNDEFINED = -1;
    /** The address of a cycle that made no access. */
    static final int NO_ADDRESS = -1;

    private GameBoyBusPins() {
    }

    /** The access of one cycle: {@code address} is {@link #NO_ADDRESS} unless exactly one strobe asked for one. */
    record Access(int address, boolean read, boolean write, boolean undefined) {
    }

    /** CLK is a problem when something drives it and it is neither 0 nor 1; a pin nobody drives is just free. */
    static boolean isUndefinedClock(BehaviorContext context, int clockPin) {
        return !context.input(clockPin).isFullyDefined() && context.isDriven(clockPin);
    }

    /** A 1-bit input as 0 or 1: unconnected counts as 0, anything else that is not a 0 or a 1 is {@link #UNDEFINED}. */
    static int bit(BehaviorContext context, int pinIndex) {
        return (int) bits(context, pinIndex);
    }

    /** RD or WR: 0 when nobody drives it or it is in Z (a bus let go), else its bit or {@link #UNDEFINED}. */
    static int strobe(BehaviorContext context, int pinIndex) {
        return context.input(pinIndex).isFullyHighImpedance() ? 0 : bit(context, pinIndex);
    }

    /** An input pin's number as an int, 0 when it is unconnected or not a defined number. */
    static int numberOf(BehaviorContext context, int pinIndex) {
        return (int) Math.max(0, bits(context, pinIndex));
    }

    /** An input pin's number: unconnected counts as 0, a Z, conflict or part-Z value is {@link #UNDEFINED}. */
    static long bits(BehaviorContext context, int pinIndex) {
        Value value = context.input(pinIndex);
        if (value.isFullyDefined()) {
            return value.bits();
        }
        return value.isFullyHighImpedance() && !context.isDriven(pinIndex) ? 0 : UNDEFINED;
    }

    /** What {@code data}, the wires of DI, answers to a read of the core: a byte or one of the bus's failures. */
    static int answerOn(Value data) {
        if (data.isFullyDefined()) {
            return (int) data.bits();
        }
        if (data.conflict()) {
            return Sm83Bus.CONFLICT;
        }
        return data.isFullyHighImpedance() ? Sm83Bus.UNANSWERED : Sm83Bus.UNDEFINED;
    }

    /** What {@code data}, the wires of DI, brought for the address the DMA put out, or why it could not be read. */
    static int dmaByteOn(Value data) {
        if (data.isFullyDefined()) {
            return (int) data.bits();
        }
        return data.isFullyHighImpedance() ? VideoCycle.DMA_UNANSWERED : VideoCycle.DMA_UNDEFINED;
    }

    /**
     * What the pins say at this edge. RD or WR in Z is no strobe: the core lets the bus go during the DMA, and that is
     * no access, not a problem. An undefined RD or WR, or an undefined A while one of them asks for an access, leaves
     * no access and is a problem.
     */
    static Access access(BehaviorContext context, int addressPin, int readPin, int writePin) {
        long address = bits(context, addressPin);
        int read = strobe(context, readPin);
        int write = strobe(context, writePin);
        boolean undefined = read == UNDEFINED || write == UNDEFINED || read != write && address == UNDEFINED;
        boolean access = !undefined && read != write;
        return new Access(access ? (int) address : NO_ADDRESS, access && read == 1, access && write == 1, undefined);
    }
}
