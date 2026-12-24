package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Problem;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The words the «Núcleo Game Boy (SM83)» says about what it did and why it stopped, shared by its
 * drawing and its lists.
 */
public final class GameBoyCoreTexts {

    /** A key of the bundles is its prefix and the name of the enum constant (MessagesTest finds a missing one). */
    private static final String REASON_PREFIX = "gameBoyCore.reason.";
    private static final String PROBLEM_PREFIX = "gameBoyCore.problem.";

    private GameBoyCoreTexts() {
    }

    /** {@code value} as {@code digits} hexadecimal digits, capitals: «0006», «48». */
    public static String hex(int value, int digits) {
        return String.format(Locale.ROOT, "%0" + digits + "X", value);
    }

    /** The address a face shows: the instruction's, or PC's before the first cycle of one. */
    static int shownAddress(Sm83State state) {
        return state.instruction().cycles() == 0 ? state.registers().pc() : state.instruction().address();
    }

    /** The notes about a clock or a reset the core cannot read, or empty when both are fine. */
    static List<String> inputNotes(GameBoyCoreState shown) {
        List<String> notes = new ArrayList<>();
        if (shown.clockUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.clockUndefined"));
        }
        if (shown.resetUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.resetUndefined"));
        }
        return notes;
    }

    /**
     * What the bus did in the cycle: «RD 0006 → 48», «WR FFFC ← 0A», the same with «(adentro)» for an access the core
     * served inside (its high RAM: nothing outside answered), or the internal cycle.
     */
    public static String access(Sm83Access access) {
        String suffix = access.inside() ? "Inside" : "";
        return switch (access.kind()) {
            case READ -> Messages.format("gameBoyCore.bus.read" + suffix, hex(access.address(), 4),
                    hex(access.value(), 2));
            case WRITE -> Messages.format("gameBoyCore.bus.write" + suffix, hex(access.address(), 4),
                    hex(access.value(), 2));
            case NONE -> Messages.text("gameBoyCore.bus.internal");
        };
    }

    /** What the pins announce for the next cycle: «sigue: RD 0007», «sigue: WR FFFC ← 0A» or the internal cycle. */
    public static String next(Sm83Access access) {
        String suffix = access.inside() ? "Inside" : "";
        return switch (access.kind()) {
            case READ -> Messages.format("gameBoyCore.bus.nextRead" + suffix, hex(access.address(), 4));
            case WRITE -> Messages.format("gameBoyCore.bus.nextWrite" + suffix, hex(access.address(), 4),
                    hex(access.value(), 2));
            case NONE -> Messages.text("gameBoyCore.bus.nextInternal");
        };
    }

    /** Why the core stopped, short, for the instruction panel: «lectura sin respuesta en C000». */
    public static String reason(Sm83Problem problem) {
        return Messages.format(REASON_PREFIX + problem.kind().name(), hex(problem.address(), 4));
    }

    /** The sentence of a row of Problemas, about the part called {@code name}. */
    public static String sentence(GameBoyCoreProblem problem, String name) {
        String address = problem.hasAddress() ? hex(problem.address(), 4) : "";
        return Messages.format(PROBLEM_PREFIX + problem.cause().name(), name, address);
    }
}
