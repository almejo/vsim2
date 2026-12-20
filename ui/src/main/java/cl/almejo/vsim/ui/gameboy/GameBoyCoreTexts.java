package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Problem;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Locale;

/**
 * The words the «Núcleo Game Boy (SM83)» says about what it did and why it stopped, shared by its
 * drawing and its lists.
 */
public final class GameBoyCoreTexts {

    private GameBoyCoreTexts() {
    }

    /** {@code value} as {@code digits} hexadecimal digits, capitals: «0006», «48». */
    public static String hex(int value, int digits) {
        return String.format(Locale.ROOT, "%0" + digits + "X", value);
    }

    /** What the bus did in the cycle: «RD 0006 → 48», «WR FFFC ← 0A», or the internal cycle. */
    public static String access(Sm83Access access) {
        return switch (access.kind()) {
            case READ -> Messages.format("gameBoyCore.bus.read", hex(access.address(), 4), hex(access.value(), 2));
            case WRITE -> Messages.format("gameBoyCore.bus.write", hex(access.address(), 4), hex(access.value(), 2));
            case NONE -> Messages.text("gameBoyCore.bus.internal");
        };
    }

    /** What the pins announce for the next cycle: «sigue: RD 0007», «sigue: WR FFFC ← 0A» or the internal cycle. */
    public static String next(Sm83Access access) {
        return switch (access.kind()) {
            case READ -> Messages.format("gameBoyCore.bus.nextRead", hex(access.address(), 4));
            case WRITE -> Messages.format("gameBoyCore.bus.nextWrite", hex(access.address(), 4),
                    hex(access.value(), 2));
            case NONE -> Messages.text("gameBoyCore.bus.nextInternal");
        };
    }

    /** Why the core stopped, short, for the instruction panel: «lectura sin respuesta en C000». */
    public static String reason(Sm83Problem problem) {
        String key = switch (problem.kind()) {
            case ILLEGAL_OPCODE -> "gameBoyCore.reason.ILLEGAL_OPCODE";
            case UNANSWERED_READ -> "gameBoyCore.reason.UNANSWERED_READ";
            case CONFLICT_READ -> "gameBoyCore.reason.CONFLICT_READ";
            case UNDEFINED_READ -> "gameBoyCore.reason.UNDEFINED_READ";
        };
        return Messages.format(key, hex(problem.address(), 4));
    }

    /** The sentence of a row of Problemas, about the part called {@code name}. */
    public static String sentence(GameBoyCoreProblem problem, String name) {
        String address = problem.address() < 0 ? "" : hex(problem.address(), 4);
        String key = switch (problem.cause()) {
            case ILLEGAL_OPCODE -> "gameBoyCore.problem.ILLEGAL_OPCODE";
            case UNANSWERED_READ -> "gameBoyCore.problem.UNANSWERED_READ";
            case CONFLICT_READ -> "gameBoyCore.problem.CONFLICT_READ";
            case UNDEFINED_READ -> "gameBoyCore.problem.UNDEFINED_READ";
            case UNDEFINED_CLOCK -> "gameBoyCore.problem.UNDEFINED_CLOCK";
            case UNDEFINED_RESET -> "gameBoyCore.problem.UNDEFINED_RESET";
            case UNDEFINED_INTERRUPTS -> "gameBoyCore.problem.UNDEFINED_INTERRUPTS";
        };
        return Messages.format(key, name, address);
    }
}
