package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.simulation.Cpu6502Problem;

/** A row of the Problemas list for the AI from a «CPU 6502 (W65C02S)»: kind {@code CPU_6502_<CAUSE>}. */
public final class Cpu6502ProblemViews {

    private static final String KIND_PREFIX = "CPU_6502_";
    private static final String RESET_AGAIN = "; RESB = 0 at a falling edge of PHI2 starts it again";

    private Cpu6502ProblemViews() {
    }

    static String kindOf(Cpu6502Problem problem) {
        return KIND_PREFIX + problem.cause().name();
    }

    static ProblemView view(ReadSource source, Cpu6502Problem problem) {
        ProblemReferences references = new ProblemReferences(source);
        references.element(problem.componentId());
        return references.view(kindOf(problem), problem.isWarning(), problem.netId(), sentence(problem));
    }

    private static String sentence(Cpu6502Problem problem) {
        String where = String.format(" at address %04X", problem.address());
        return switch (problem.cause()) {
            case UNANSWERED_READ -> "A 6502 CPU stopped: nobody answered its read (D is Z)" + where + RESET_AGAIN;
            case CONFLICT_READ -> "A 6502 CPU stopped: two drivers disagree on D in its read" + where + RESET_AGAIN;
            case UNDEFINED_READ -> "A 6502 CPU stopped: D was undefined in its read" + where + RESET_AGAIN;
            case RESERVED_OPCODE -> "A 6502 CPU ran an opcode the W65C02S keeps for later" + where
                    + ": it does nothing, so the program is likely lost (the first one since the reset is listed)";
            case UNDEFINED_CLOCK -> "The PHI2 of a 6502 CPU is driven Z or in conflict: it is never a clock edge";
            case LOOSE_CLOCK -> "The PHI2 of a 6502 CPU is joined to nothing: without a clock it does not run";
            case UNDEFINED_INPUT -> "The input " + problem.pin() + " of a 6502 CPU is not 0 or 1: it counts as 1";
            case LOOSE_INPUT -> "The input " + problem.pin() + " of a 6502 CPU is joined to nothing: it counts as 1;"
                    + " tie it to 1 as the real chip needs";
        };
    }
}
