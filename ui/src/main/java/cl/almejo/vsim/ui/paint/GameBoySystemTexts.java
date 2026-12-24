package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Access;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Register;
import cl.almejo.vsim.core.simulation.GameBoySystemProblem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayList;
import java.util.List;

/** The words the «Sistema Game Boy» says about its registers, flags and buttons, shared by its face and inspector. */
public final class GameBoySystemTexts {

    /** The start of the Problemas list's sentences, one per cause. */
    private static final String PROBLEM_PREFIX = "gameBoySystem.problem.";

    /** The machine cycles in a second: the core runs one per edge and the divider counts them. */
    private static final int MACHINE_CYCLES_PER_SECOND = 1 << 20;
    private static final int BYTE_DIGITS = 2;
    private static final int ADDRESS_DIGITS = 4;
    static final int BUTTON_COUNT = 8;
    private static final String FLAG_KEY = "gameBoySystem.flag.";
    private static final String FLAG_MEANING_KEY = "gameBoySystem.flagMeaning.";
    private static final String BUTTON_KEY = "gameBoySystem.button.";
    private static final String LIST_SEPARATOR = ", ";
    private static final int TAC_ENABLE = 0x04;
    private static final int SELECT_DIRECTIONS = 0x10;
    private static final int SELECT_BUTTONS = 0x20;

    private GameBoySystemTexts() {
    }

    /** The technical name of {@code register}, the same in every language. */
    public static String registerName(Register register) {
        return switch (register) {
            case JOYPAD -> "P1";
            case DIV -> "DIV";
            case TIMA -> "TIMA";
            case TMA -> "TMA";
            case TAC -> "TAC";
            case INTERRUPT_FLAGS -> "IF";
            case BIOS_OFF -> "BIOS";
        };
    }

    /** {@code value} as two hexadecimal digits, capitals. */
    public static String byteText(int value) {
        return GameBoyCoreTexts.hex(value, BYTE_DIGITS);
    }

    /** The short name of interrupt flag {@code bit} (0–4): «cuadro», «línea», «tiempo», «serie», «botones». */
    public static String flagName(int bit) {
        return Messages.text(FLAG_KEY + bit);
    }

    /** What interrupt flag {@code bit} means, for the inspector. */
    public static String flagMeaning(int bit) {
        return Messages.text(FLAG_MEANING_KEY + bit);
    }

    /** The names of the raised flags, comma separated, or «ninguna». */
    public static String raisedFlags(int flags) {
        List<String> names = new ArrayList<>();
        for (int bit = 0; bit < GameBoySystem.FLAG_COUNT; bit++) {
            if ((flags >> bit & 1) != 0) {
                names.add(flagName(bit));
            }
        }
        return names.isEmpty() ? Messages.text("gameBoySystem.flags.none") : String.join(LIST_SEPARATOR, names);
    }

    /** TAC's rate: «4096 Hz», or «apagado» with the timer off. */
    public static String rate(int tac) {
        if ((tac & TAC_ENABLE) == 0) {
            return Messages.text("gameBoySystem.timer.off");
        }
        return Messages.format("gameBoySystem.timer.rate", String.valueOf(MACHINE_CYCLES_PER_SECOND
                / GameBoySystem.cyclesPerCount(tac)));
    }

    /** The last access as the bus lines name it: «RD FF04 → 3A», «WR FF06 ← C0» or «sin accesos todavía». */
    public static String access(Access access) {
        String address = GameBoyCoreTexts.hex(access.address(), ADDRESS_DIGITS);
        return switch (access.kind()) {
            case READ -> Messages.format("gameBoySystem.access.read", address, byteText(access.value()));
            case WRITE -> Messages.format("gameBoySystem.access.write", address, byteText(access.value()));
            case NONE -> Messages.text("gameBoySystem.access.none");
        };
    }

    /** The name of the button on bit {@code bit} of the gamepad's bus: «derecha» … «Start». */
    static String buttonName(int bit) {
        return Messages.text(BUTTON_KEY + bit);
    }

    /** Whether the button on bit {@code bit} of the gamepad's bus is held in {@code buttons}. */
    static boolean isHeld(int buttons, int bit) {
        return (buttons >> bit & 1) != 0;
    }

    /** The names of the buttons held on the gamepad's bus, in the order of its bits. */
    static List<String> heldButtons(int buttons) {
        List<String> names = new ArrayList<>();
        for (int bit = 0; bit < BUTTON_COUNT; bit++) {
            if (isHeld(buttons, bit)) {
                names.add(buttonName(bit));
            }
        }
        return names;
    }

    /** The buttons held on the gamepad's bus, by name («botones: A, derecha»), or «botones: ninguno». */
    public static String buttons(int buttons) {
        List<String> names = heldButtons(buttons);
        return names.isEmpty() ? Messages.text("gameBoySystem.buttons.none")
                : Messages.format("gameBoySystem.buttons.held", String.join(LIST_SEPARATOR, names));
    }

    /** What FF00's bits 5–4 select now: the buttons, the directions, both or nothing. */
    public static String selection(int select) {
        boolean directions = (select & SELECT_DIRECTIONS) == 0;
        boolean actions = (select & SELECT_BUTTONS) == 0;
        if (directions && actions) {
            return Messages.text("gameBoySystem.select.both");
        }
        if (directions) {
            return Messages.text("gameBoySystem.select.directions");
        }
        return Messages.text(actions ? "gameBoySystem.select.buttons" : "gameBoySystem.select.none");
    }

    /** The value {@code register} shows on the bus in {@code shown} (the joypad as the buttons held now give it). */
    public static int value(Register register, GameBoySystemState shown) {
        GameBoySystem reader = new GameBoySystem();
        reader.restore(shown.registers());
        return reader.read(register.address(), shown.buttons());
    }

    /** What {@code register} means now, for the inspector's table. */
    public static String meaning(Register register, GameBoySystemState shown) {
        GameBoySystem.State registers = shown.registers();
        return switch (register) {
            case JOYPAD -> Messages.format("gameBoySystem.meaning.joypad", selection(registers.select()));
            case DIV -> Messages.text("gameBoySystem.meaning.div");
            case TIMA -> Messages.text("gameBoySystem.meaning.tima");
            case TMA -> Messages.text("gameBoySystem.meaning.tma");
            case TAC -> Messages.format("gameBoySystem.meaning.tac", rate(registers.tac()));
            case INTERRUPT_FLAGS -> Messages.format("gameBoySystem.meaning.flags", raisedFlags(registers.flags()));
            case BIOS_OFF -> Messages.text(registers.biosOn() ? "gameBoySystem.meaning.biosOn"
                    : "gameBoySystem.meaning.biosOff");
        };
    }

    /** The notes about inputs the part cannot read, or empty when all is well. */
    public static List<String> notes(GameBoySystemState shown) {
        List<String> notes = new ArrayList<>();
        if (shown.clockUndefined()) {
            notes.add(Messages.text("gameBoySystem.face.clockUndefined"));
        }
        if (shown.resetUndefined()) {
            notes.add(Messages.text("gameBoySystem.face.resetUndefined"));
        }
        if (shown.accessUndefined()) {
            notes.add(Messages.text("gameBoySystem.face.accessUndefined"));
        }
        return notes;
    }

    /** The Problemas list's sentence about {@code problem}, the part called {@code name}. */
    public static String sentence(GameBoySystemProblem problem, String name) {
        return Messages.format(PROBLEM_PREFIX + problem.cause().name(), name);
    }
}
