package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.computer.riscv.Rv32Cause;
import cl.almejo.vsim.core.computer.riscv.Rv32Problem;

import java.util.Objects;

/**
 * Something wrong with a «CPU RISC-V» in the Problemas list: it stopped by itself (a trap while the program has no
 * handler, a read nobody answered; it stays stopped until RST), or an input is not a 0 or a 1 (shown while it lasts).
 * {@code netId} is no net: a stable key made of the part and the cause, so the list keeps its place across refreshes.
 *
 * @param netId       {@code riscv-core:<componentId>:<cause>}
 * @param componentId the part
 * @param cause       what is wrong
 * @param address     where the instruction that stopped it starts, 0 for an input
 * @param value       the address of the unanswered read, or what {@code mtval} would hold
 * @param trap        the cause of the trap as {@code mcause} says it (see {@link Rv32Cause}), 0 for an input
 */
public record RiscvCoreProblem(String netId, String componentId, Cause cause, int address, int value, int trap)
        implements Problem {

    /** The start of every problem's key. */
    public static final String PREFIX = "riscv-core:";

    /** What is wrong. */
    public enum Cause {
        /** A trap while the program never wrote {@code mtvec}; stops it. */
        TRAP_WITHOUT_HANDLER(true),
        /** A fetch nobody answered; stops it. */
        UNANSWERED_FETCH(true),
        /** A load nobody answered; stops it. */
        UNANSWERED_LOAD(true),
        /** The read of an atomic operation nobody answered; stops it. */
        UNANSWERED_ATOMIC(true),
        /** CLK is driven Z or in conflict, so there is no edge. */
        UNDEFINED_CLOCK(false),
        /** RST was not a 0 or a 1 at the last edge: it did not reset. */
        UNDEFINED_RESET(false),
        /** EXT was not a 0 or a 1 at the last edge: it counted as 0. */
        UNDEFINED_EXTERNAL(false),
        /** TMR was not a 0 or a 1 at the last edge: it counted as 0. */
        UNDEFINED_TIMER(false),
        /** SFT was not a 0 or a 1 at the last edge: it counted as 0. */
        UNDEFINED_SOFTWARE(false);

        private final boolean stopsTheCore;

        Cause(boolean stopsTheCore) {
            this.stopsTheCore = stopsTheCore;
        }

        /** Whether the processor stays stopped until RST because of this cause. */
        public boolean stopsTheCore() {
            return stopsTheCore;
        }
    }

    public RiscvCoreProblem {
        Objects.requireNonNull(netId, "netId");
        Objects.requireNonNull(componentId, "componentId");
        Objects.requireNonNull(cause, "cause");
    }

    /** The cause the list gives a stop of the processor. */
    public static Cause causeOf(Rv32Problem problem) {
        if (problem.kind() == Rv32Problem.Kind.TRAP_WITHOUT_HANDLER) {
            return Cause.TRAP_WITHOUT_HANDLER;
        }
        return switch (problem.cause()) {
            case Rv32Cause.FETCH_ACCESS_FAULT -> Cause.UNANSWERED_FETCH;
            case Rv32Cause.LOAD_ACCESS_FAULT -> Cause.UNANSWERED_LOAD;
            default -> Cause.UNANSWERED_ATOMIC;
        };
    }

    /** Warnings are only listed; a processor stopped by itself is an error and counts on the red badge. */
    public boolean isWarning() {
        return !cause.stopsTheCore();
    }

    /** Whether there is an address to say: a stopped processor has one, an undefined input does not. */
    public boolean hasAddress() {
        return cause.stopsTheCore();
    }

    /** The problem that stopped the processor of part {@code componentId}. */
    public static RiscvCoreProblem stopped(String componentId, Cause cause, int address, int value, int trap) {
        return new RiscvCoreProblem(key(componentId, cause), componentId, cause, address, value, trap);
    }

    /** The problem {@code cause} of an input of part {@code componentId}. */
    public static RiscvCoreProblem ofInput(String componentId, Cause cause) {
        return new RiscvCoreProblem(key(componentId, cause), componentId, cause, 0, 0, 0);
    }

    private static String key(String componentId, Cause cause) {
        return PREFIX + componentId + ":" + cause.name();
    }
}
