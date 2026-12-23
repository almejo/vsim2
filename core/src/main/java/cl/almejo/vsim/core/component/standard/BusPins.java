package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.value.Value;

/**
 * How a Game Boy part reads the pins of the shared bus: an unconnected input counts as 0, a strobe in Z (a bus the core
 * let go during the DMA) as 0, and anything else that is not a 0 or a 1 as {@link #UNDEFINED}.
 */
final class BusPins {

    /** What a pin reads when it is driven to something that is not a defined number. */
    static final int UNDEFINED = -1;

    private BusPins() {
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
}
