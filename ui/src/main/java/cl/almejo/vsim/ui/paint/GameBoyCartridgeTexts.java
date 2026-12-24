package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCartridgeState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Controller;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Registers;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Shown;
import cl.almejo.vsim.core.memory.MemoryLinkPaths;
import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The words the «Cartucho Game Boy» says on its face, in Propiedades and in the Problemas list. */
public final class GameBoyCartridgeTexts {

    /** The start of the Problemas list's sentences, one per cause. */
    private static final String PROBLEM_PREFIX = "gameBoyCartridge.problem.";
    private static final int KILOBYTE = 1024;
    private static final int MEGABYTE = 1024 * 1024;
    private static final int BYTE_DIGITS = 2;
    private static final int ADDRESS_DIGITS = 4;
    private static final int WIDE_BANK_COUNT = 256;
    private static final int RAM_ENABLED_VALUE = 0x0A;
    private static final int MODE_ADVANCED = 1;

    private GameBoyCartridgeTexts() {
    }

    /** One line of the controller's registers table: the range it is written at, its name, its value, its meaning. */
    public record RegisterRow(String range, String name, int value, String meaning) {

        /** The value of a register that keeps none. */
        public static final int NO_VALUE = -1;
    }

    /** The Problemas list's sentence about {@code problem}, the part called {@code name}. */
    public static String sentence(GameBoyCartridgeProblem problem, String name) {
        return Messages.format(PROBLEM_PREFIX + problem.cause().name(), name);
    }

    /** The game's title from its header, or {@code fallback} when it has none. */
    public static String title(Shown shown, String fallback) {
        return shown.header().title().isBlank() ? fallback : shown.header().title();
    }

    /** «64 KB» or «2 MB». */
    public static String size(int bytes) {
        return bytes >= MEGABYTE && bytes % MEGABYTE == 0
                ? Messages.format("gameBoyCartridge.size.megabytes", bytes / MEGABYTE)
                : Messages.format("gameBoyCartridge.size.kilobytes", bytes / KILOBYTE);
    }

    /** The controller in use as a name: the header's type name, or the forced controller's. */
    public static String controllerName(Shown shown) {
        if (shown.controller() == shown.header().detected() || shown.controller() == Controller.UNSUPPORTED) {
            return shown.header().typeName();
        }
        return shown.controller() == Controller.NONE ? Messages.text("gameBoyCartridge.controller.none")
                : shown.controller().name();
    }

    /** «MBC1+RAM · ROM 64 KB · RAM 8 KB». */
    public static String summary(Shown shown) {
        String ram = shown.ramBytes() == 0 ? Messages.text("gameBoyCartridge.ram.none")
                : Messages.format("gameBoyCartridge.ram.size", size(shown.ramBytes()));
        return Messages.format("gameBoyCartridge.face.summary", controllerName(shown), size(romBytes(shown)), ram);
    }

    private static int romBytes(Shown shown) {
        return shown.romBanks() * GameBoyCartridge.ROM_BANK_BYTES;
    }

    /** «banco 03». */
    public static String bank(Shown shown, int bank) {
        int digits = shown.romBanks() > WIDE_BANK_COUNT ? BYTE_DIGITS + 1 : BYTE_DIGITS;
        return Messages.format("gameBoyCartridge.face.bank", GameBoyCoreTexts.hex(bank, digits));
    }

    /** What A000–BFFF is now: off, on with its bank, the clock, or none. */
    public static String ram(Shown shown) {
        if (shown.ramBytes() == 0) {
            return Messages.text("gameBoyCartridge.face.ramAbsent");
        }
        if (!ramEnabled(shown)) {
            return Messages.text("gameBoyCartridge.face.ramOff");
        }
        return shown.rtcSelected() ? Messages.text("gameBoyCartridge.face.ramClock")
                : Messages.format("gameBoyCartridge.face.ramOn", shown.ramBank());
    }

    private static boolean ramEnabled(Shown shown) {
        return shown.controller() == Controller.NONE || shown.registers().ramEnabled();
    }

    /** «0 simple» or «1 avanzado» for an MBC1, empty for every other controller. */
    public static String mode(Shown shown) {
        if (shown.controller() != Controller.MBC1) {
            return "";
        }
        return Messages.text(shown.registers().mode() == MODE_ADVANCED ? "gameBoyCartridge.face.mode.1"
                : "gameBoyCartridge.face.mode.0");
    }

    /** «WR 2000 ← 03», or «sin escrituras todavía». */
    public static String lastWrite(Registers registers) {
        if (registers.lastAddress() < 0) {
            return Messages.text("gameBoyCartridge.face.writeNone");
        }
        return Messages.format("gameBoyCartridge.face.write",
                GameBoyCoreTexts.hex(registers.lastAddress(), ADDRESS_DIGITS),
                GameBoyCoreTexts.hex(registers.lastValue(), BYTE_DIGITS));
    }

    /** The name of the file the image came from: the link's file name, else the remembered source, else empty. */
    public static String fileName(Map<String, Object> parameters) {
        String link = String.valueOf(parameters.getOrDefault(MemoryTypes.LINK, ""));
        if (!link.isBlank()) {
            return MemoryLinkPaths.fileName(link);
        }
        return String.valueOf(parameters.getOrDefault(MemoryTypes.SOURCE, ""));
    }

    /** {@code fileName}, or «sin archivo». */
    public static String fileLine(String fileName) {
        return fileName.isBlank() ? Messages.text("gameBoyCartridge.face.noFile") : fileName;
    }

    /** The notes about inputs the part cannot read or an image it does not have; empty when all is well. */
    public static List<String> notes(GameBoyCartridgeState shown) {
        List<String> notes = new ArrayList<>();
        addIf(notes, shown.noImage(), "gameBoyCartridge.face.noImage");
        addIf(notes, shown.clockUndefined(), "gameBoyCartridge.face.clockUndefined");
        addIf(notes, shown.resetUndefined(), "gameBoyCartridge.face.resetUndefined");
        addIf(notes, shown.accessUndefined(), "gameBoyCartridge.face.accessUndefined");
        return notes;
    }

    private static void addIf(List<String> notes, boolean condition, String key) {
        if (condition) {
            notes.add(Messages.text(key));
        }
    }

    /** The registers of the controller in use, each with its value and what it means now; none for no controller. */
    public static List<RegisterRow> registerRows(Shown shown) {
        return switch (shown.controller()) {
            case MBC1 -> mbc1Rows(shown);
            case MBC3 -> mbc3Rows(shown);
            case MBC5 -> mbc5Rows(shown);
            default -> List.of();
        };
    }

    private static RegisterRow enableRow(Shown shown) {
        boolean enabled = shown.registers().ramEnabled();
        return row("0000–1FFF", "gameBoyCartridge.register.ram", enabled ? RAM_ENABLED_VALUE : 0,
                Messages.text(enabled ? "gameBoyCartridge.meaning.ramOn" : "gameBoyCartridge.meaning.ramOff"));
    }

    /** The ROM bank register at {@code range}: its value and the bank it makes. */
    private static RegisterRow romRow(Shown shown, String range) {
        int value = shown.registers().romLow();
        String zero = value == 0 && shown.controller() != Controller.MBC5
                ? Messages.text("gameBoyCartridge.meaning.zeroIsOne") : "";
        return row(range, "gameBoyCartridge.register.romLow", value,
                Messages.format("gameBoyCartridge.meaning.romBank", bank(shown, shown.switchableRomBank())) + zero);
    }

    private static List<RegisterRow> mbc1Rows(Shown shown) {
        Registers registers = shown.registers();
        boolean advanced = registers.mode() == MODE_ADVANCED;
        return List.of(enableRow(shown), romRow(shown, "2000–3FFF"),
                row("4000–5FFF", "gameBoyCartridge.register.second", registers.second(),
                        Messages.format("gameBoyCartridge.meaning.second", bank(shown, shown.fixedRomBank()),
                                shown.ramBank())),
                row("6000–7FFF", "gameBoyCartridge.register.mode", registers.mode(),
                        Messages.format(advanced ? "gameBoyCartridge.meaning.mode.1"
                                : "gameBoyCartridge.meaning.mode.0", registers.mode())));
    }

    private static List<RegisterRow> mbc3Rows(Shown shown) {
        int selected = shown.registers().second();
        String meaning = shown.rtcSelected() ? Messages.format("gameBoyCartridge.meaning.clock", selected)
                : Messages.format("gameBoyCartridge.meaning.ramBank", shown.ramBank());
        return List.of(enableRow(shown), romRow(shown, "2000–3FFF"),
                row("4000–5FFF", "gameBoyCartridge.register.ramBank", selected, meaning),
                row("6000–7FFF", "gameBoyCartridge.register.latch", RegisterRow.NO_VALUE,
                        Messages.text("gameBoyCartridge.meaning.latch")));
    }

    private static List<RegisterRow> mbc5Rows(Shown shown) {
        Registers registers = shown.registers();
        return List.of(enableRow(shown), romRow(shown, "2000–2FFF"),
                row("3000–3FFF", "gameBoyCartridge.register.romHigh", registers.romHigh(),
                        Messages.text("gameBoyCartridge.meaning.romHigh")),
                row("4000–5FFF", "gameBoyCartridge.register.ramBank", registers.second(),
                        Messages.format("gameBoyCartridge.meaning.ramBank", shown.ramBank())));
    }

    private static RegisterRow row(String range, String nameKey, int value, String meaning) {
        return new RegisterRow(range, Messages.text(nameKey), value, meaning);
    }

    /** What to say instead of the table for a controller without registers. */
    public static String noRegisters(Shown shown) {
        return Messages.text(shown.controller() == Controller.NONE ? "gameBoyCartridge.inspector.noRegistersNone"
                : "gameBoyCartridge.inspector.noRegistersUnsupported");
    }
}
