package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.component.standard.RiscvCoreTypes;
import cl.almejo.vsim.core.computer.riscv.Rv32Cause;
import cl.almejo.vsim.core.simulation.RiscvCoreProblem;

/**
 * A row of the Problemas list for the AI from a «CPU RISC-V»: kind {@code RISCV_<CAUSE>}, pointed at the part, with an
 * English sentence.
 */
public final class RiscvCoreProblemViews {

    private static final String RESET_AGAIN = "; a reset (RST = 1 at a clock edge) starts it again";

    private static final String KIND_PREFIX = "RISCV_";

    private RiscvCoreProblemViews() {
    }

    static String kindOf(RiscvCoreProblem problem) {
        return KIND_PREFIX + problem.cause().name();
    }

    static ProblemView view(ReadSource source, RiscvCoreProblem problem) {
        ProblemReferences references = new ProblemReferences(source);
        references.element(problem.componentId());
        return references.view(kindOf(problem), problem.isWarning(), problem.netId(), sentence(problem));
    }

    /** What the AI reads about a processor that stopped or read an input it cannot use. */
    static String sentence(RiscvCoreProblem problem) {
        return switch (problem.cause()) {
            case TRAP_WITHOUT_HANDLER -> "A RISC-V processor stopped: a trap with mcause " + mcause(problem.trap())
                    + " in the instruction at " + hex(problem.address()) + ", and the program never wrote mtvec, so it"
                    + " has no handler" + RESET_AGAIN;
            case UNANSWERED_FETCH -> unanswered("instruction fetch", problem);
            case UNANSWERED_LOAD -> unanswered("load", problem);
            case UNANSWERED_ATOMIC -> unanswered("atomic operation", problem);
            case UNDEFINED_CLOCK ->
                    "The CLK of a RISC-V processor is driven Z or in conflict: it is never a clock edge";
            case UNDEFINED_RESET -> "The RST of a RISC-V processor was not 0 or 1 at the last edge: it did not reset";
            case UNDEFINED_EXTERNAL -> undefinedRequest("EXT");
            case UNDEFINED_TIMER -> undefinedRequest("TMR");
            case UNDEFINED_SOFTWARE -> undefinedRequest("SFT");
        };
    }

    private static String unanswered(String read, RiscvCoreProblem problem) {
        return "A RISC-V processor stopped: nobody answered the " + read + " at address " + hex(problem.value())
                + " (DI is Z, in conflict or undefined), in the instruction at " + hex(problem.address()) + RESET_AGAIN
                + ", or the parameter \"" + RiscvCoreTypes.UNANSWERED_READ + "\" set to \""
                + RiscvCoreTypes.ACCESS_FAULT + "\" gives the program an access fault instead";
    }

    private static String undefinedRequest(String pin) {
        return "The " + pin + " of a RISC-V processor was not 0 or 1 at the last edge: it counted as 0";
    }

    private static String mcause(int cause) {
        return (Rv32Cause.isInterrupt(cause) ? "interrupt " : "") + Rv32Cause.number(cause);
    }

    private static String hex(int value) {
        return String.format("%08X", value);
    }
}
