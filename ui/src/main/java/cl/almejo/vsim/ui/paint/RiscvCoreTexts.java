package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.computer.riscv.Rv32Access;
import cl.almejo.vsim.core.computer.riscv.Rv32Cause;
import cl.almejo.vsim.core.computer.riscv.Rv32Disassembler;
import cl.almejo.vsim.core.computer.riscv.Rv32Problem;
import cl.almejo.vsim.core.computer.riscv.Rv32State;
import cl.almejo.vsim.core.simulation.RiscvCoreProblem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Locale;

/** The words the «CPU RISC-V» says about what it did and why it stopped, shared by its drawing and its lists. */
public final class RiscvCoreTexts {

    /** A key of the bundles is its prefix and the name of the enum constant or the number of the trap. */
    private static final String TRAP_PREFIX = "riscvCore.trap.";
    private static final String PROBLEM_PREFIX = "riscvCore.problem.";
    private static final String READ_PREFIX = "riscvCore.read.";
    private static final String NO_INSTRUCTION = "—";
    private static final int WORD_DIGITS = 8;

    private RiscvCoreTexts() {
    }

    /** An address or a word as 8 hexadecimal digits, capitals: «0000000C». */
    public static String hex(int value) {
        return String.format(Locale.ROOT, "%0" + WORD_DIGITS + "X", value);
    }

    /** The name of the trap {@code mcauseValue}: of an exception by its number, of an interrupt by its source. */
    static String trapName(int mcauseValue) {
        String suffix = (mcauseValue & Rv32Cause.INTERRUPT) != 0 ? "i" + (mcauseValue & ~Rv32Cause.INTERRUPT)
                : Integer.toString(mcauseValue);
        return Messages.text(TRAP_PREFIX + suffix);
    }

    /** The instruction the processor is in: its assembly, «Interrupción: temporizador», or «—» before the first. */
    static String name(Rv32State state) {
        Rv32State.Instruction instruction = state.instruction();
        return switch (instruction.form()) {
            case NONE -> NO_INSTRUCTION;
            case INTERRUPT -> Messages.format("riscvCore.face.interrupt", trapName(instruction.bits()));
            case COMPRESSED, FULL -> Rv32Disassembler.name(instruction);
        };
    }

    /** What the bus did at the last clock: «RD 0000000C → 00A58023», «WR 10000000 ← 48» or «sin acceso». */
    static String access(RiscvCoreState.LastClock last) {
        if (last.taken().isEmpty() || last.taken().get().kind() == Rv32Access.Kind.NONE) {
            return Messages.text("riscvCore.bus.none");
        }
        Rv32Access taken = last.taken().get();
        if (taken.kind() == Rv32Access.Kind.WRITE) {
            return Messages.format("riscvCore.bus.write", hex(taken.address()), written(taken));
        }
        return Messages.format("riscvCore.bus.read", hex(taken.address()),
                last.wordUndefined() ? Messages.text("riscvCore.bus.noAnswer") : hex(last.word()));
    }

    /** What the pins show for the next clock: «sigue: RD 0000000C», «sigue: WR 10000000 ← 48»… */
    static String next(Rv32Access access) {
        return switch (access.kind()) {
            case READ -> Messages.format("riscvCore.bus.nextRead", hex(access.address()));
            case WRITE -> Messages.format("riscvCore.bus.nextWrite", hex(access.address()), written(access));
            case NONE -> Messages.text("riscvCore.bus.nextNone");
        };
    }

    /** The bytes written, without the lanes that are not: two digits for each. */
    private static String written(Rv32Access write) {
        int digits = Integer.bitCount(write.mask()) * 2;
        long value = Integer.toUnsignedLong(write.value()) >>> Integer.numberOfTrailingZeros(write.mask()) * Byte.SIZE;
        return String.format(Locale.ROOT, "%0" + digits + "X", value);
    }

    /** The headline of a stop in the part: «Detenida: ecall en 00000020». */
    static String headline(Rv32Problem problem) {
        return problem.kind() == Rv32Problem.Kind.UNANSWERED_READ
                ? Messages.format("riscvCore.face.unanswered", hex(problem.value()))
                : Messages.format("riscvCore.face.trapped", trapName(problem.cause()), hex(problem.address()));
    }

    /** The line under it. */
    static String reason(Rv32Problem problem) {
        return Messages.text(problem.kind() == Rv32Problem.Kind.UNANSWERED_READ ? "riscvCore.face.unansweredReason"
                : "riscvCore.face.noHandler");
    }

    /** The line of the Problemas list for {@code problem} of the part called {@code pieceName}. */
    public static String sentence(RiscvCoreProblem problem, String pieceName) {
        String key = PROBLEM_PREFIX + problem.cause().name();
        return switch (problem.cause()) {
            case TRAP_WITHOUT_HANDLER -> Messages.format(key, pieceName, trapName(problem.trap()),
                    hex(problem.address()));
            case UNANSWERED_FETCH, UNANSWERED_LOAD, UNANSWERED_ATOMIC -> Messages.format(
                    PROBLEM_PREFIX + "UNANSWERED", pieceName,
                    Messages.text(READ_PREFIX + problem.cause().name()), hex(problem.value()),
                    hex(problem.address()));
            case UNDEFINED_CLOCK, UNDEFINED_RESET, UNDEFINED_EXTERNAL, UNDEFINED_TIMER, UNDEFINED_SOFTWARE ->
                    Messages.format(key, pieceName);
        };
    }
}
