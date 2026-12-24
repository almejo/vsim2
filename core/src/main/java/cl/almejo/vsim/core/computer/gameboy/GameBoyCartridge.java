package cl.almejo.vsim.core.computer.gameboy;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;

/**
 * A Game Boy cartridge, headless: the game's ROM image, its memory bank controller (MBC) and its RAM (spec
 * 2026-12-23 §1). It decodes by address only (0000–7FFF the ROM, A000–BFFF the RAM) and knows no pins; the part
 * {@code GameBoyCartridgeBehavior} calls {@link #read} between edges and {@link #write} at the edge with WR = 1.
 * The facts are Pan Docs': the header, MBC1, MBC3 (without its clock) and MBC5; nothing is copied from any emulator.
 *
 * <p>Bank numbers are masked to the size of the ROM and of the RAM (where Pan Docs is silent, MBC3 and MBC5 do the
 * same as MBC1). A disabled or absent RAM reads FF. The image's trailing zero bytes are not told apart from bytes it
 * does not have (a memory keeps no zeros), so the ROM's size is the header's, and what is past the image reads 00; an
 * empty image reads FF (nothing is plugged in).
 */
public final class GameBoyCartridge {

    /** Which memory bank controller the cartridge has. */
    public enum Controller {
        NONE, MBC1, MBC3, MBC5,
        /** One this version does not know: bank 0 and 1 as a plain 32 KB ROM, writes ignored. */
        UNSUPPORTED
    }

    /** What the teacher chose for the part's «Controlador». */
    public enum Choice {
        HEADER(null), NONE(Controller.NONE), MBC1(Controller.MBC1), MBC3(Controller.MBC3), MBC5(Controller.MBC5);

        private final Controller forced;

        Choice(Controller forced) {
            this.forced = forced;
        }
    }

    /**
     * The facts of header bytes 0134–014F. {@code present} is false when the image is too short to have one; then
     * the title is empty, the type {@code 00} and the sizes the plain 32 KB ROM's. {@code romBytes} and
     * {@code ramBytes} are what the size codes say.
     */
    public record Header(boolean present, String title, int typeCode, String typeName, Controller detected,
                         int romBytes, int ramBytes) {

        public Header {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(typeName, "typeName");
            Objects.requireNonNull(detected, "detected");
        }
    }

    /**
     * The controller's registers as the games wrote them ({@code romLow} 2000–3FFF, {@code romHigh} MBC5's bit 8 from
     * 3000–3FFF, {@code second} 4000–5FFF, {@code mode} MBC1's 6000–7FFF) and the last write to any of them
     * ({@code lastAddress} -1 when none).
     */
    public record Registers(boolean ramEnabled, int romLow, int romHigh, int second, int mode, int lastAddress,
                            int lastValue) {
    }

    /** What the part saves between events: the registers and a copy of the RAM. */
    public record State(Registers registers, byte[] ram) {

        public State {
            Objects.requireNonNull(registers, "registers");
            ram = ram.clone();
        }

        @Override
        public byte[] ram() {
            return ram.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof State state && registers.equals(state.registers)
                    && Arrays.equals(ram, state.ram);
        }

        @Override
        public int hashCode() {
            return Objects.hash(registers, Arrays.hashCode(ram));
        }

        @Override
        public String toString() {
            return "State[" + registers + ", ram " + ram.length + " bytes]";
        }
    }

    /** Where the banks are now, for the face and Propiedades. */
    public record Shown(Header header, Controller controller, Registers registers, int romBanks, int fixedRomBank,
                        int switchableRomBank, int ramBanks, int ramBank, boolean rtcSelected, int ramBytes) {
    }

    private static final int ROM_END = 0x8000;
    private static final int RAM_START = 0xA000;
    private static final int RAM_END = 0xBFFF;
    private static final int RAM_BANK_SIZE = 0x2000;
    /** The size of a ROM bank. */
    public static final int ROM_BANK_BYTES = 0x4000;
    private static final int SWITCHABLE = 0x4000;
    private static final int OPEN_BUS = 0xFF;
    private static final int HEADER_END = 0x150;
    private static final int TITLE_START = 0x134;
    private static final int TITLE_LENGTH = 16;
    private static final int TYPE = 0x147;
    private static final int ROM_SIZE = 0x148;
    private static final int RAM_SIZE = 0x149;
    private static final int MINIMUM_ROM = 32 * 1024;
    private static final int LAST_ROM_SIZE_CODE = 8;
    private static final int RAM_ENABLE_NIBBLE = 0x0A;
    private static final int NO_WRITE = -1;
    private static final int FIRST_CLOCK_SELECT = 0x08;
    private static final int LAST_CLOCK_SELECT = 0x0C;

    private static final Map<Integer, String> TYPE_NAMES = Map.ofEntries(
            Map.entry(0x00, "ROM ONLY"), Map.entry(0x01, "MBC1"), Map.entry(0x02, "MBC1+RAM"),
            Map.entry(0x03, "MBC1+RAM+BATTERY"), Map.entry(0x05, "MBC2"), Map.entry(0x06, "MBC2+BATTERY"),
            Map.entry(0x08, "ROM+RAM"), Map.entry(0x09, "ROM+RAM+BATTERY"), Map.entry(0x0B, "MMM01"),
            Map.entry(0x0C, "MMM01+RAM"), Map.entry(0x0D, "MMM01+RAM+BATTERY"),
            Map.entry(0x0F, "MBC3+TIMER+BATTERY"), Map.entry(0x10, "MBC3+TIMER+RAM+BATTERY"),
            Map.entry(0x11, "MBC3"), Map.entry(0x12, "MBC3+RAM"), Map.entry(0x13, "MBC3+RAM+BATTERY"),
            Map.entry(0x19, "MBC5"), Map.entry(0x1A, "MBC5+RAM"), Map.entry(0x1B, "MBC5+RAM+BATTERY"),
            Map.entry(0x1C, "MBC5+RUMBLE"), Map.entry(0x1D, "MBC5+RUMBLE+RAM"),
            Map.entry(0x1E, "MBC5+RUMBLE+RAM+BATTERY"), Map.entry(0x20, "MBC6"),
            Map.entry(0x22, "MBC7+SENSOR+RUMBLE+RAM+BATTERY"), Map.entry(0xFC, "POCKET CAMERA"),
            Map.entry(0xFD, "BANDAI TAMA5"), Map.entry(0xFE, "HuC3"), Map.entry(0xFF, "HuC1+RAM+BATTERY"));

    private final byte[] image;
    private final Header header;
    private final Controller controller;
    private final int romBytes;
    private final int ramBytes;
    private final boolean rumble;
    private byte[] ram;
    private Registers registers;

    /** A cartridge of {@code image} (any length, kept as given) with the controller {@code choice} says. */
    public GameBoyCartridge(byte[] image, Choice choice) {
        this.image = Objects.requireNonNull(image, "image");
        this.header = parseHeader(image);
        this.controller = choice.forced != null ? choice.forced : header.detected();
        int declared = header.present() && header.romBytes() > 0 ? header.romBytes() : 0;
        this.romBytes = declared > 0 ? declared : Math.max(MINIMUM_ROM, Integer.highestOneBit(
                Math.max(1, image.length - 1)) << 1);
        this.ramBytes = controller == Controller.UNSUPPORTED ? 0 : header.ramBytes();
        this.rumble = header.typeCode() >= 0x1C && header.typeCode() <= 0x1E;
        this.ram = new byte[ramBytes];
        resetRegisters();
    }

    /** Reads header bytes 0134–014F of {@code image}. */
    public static Header parseHeader(byte[] image) {
        if (image.length < HEADER_END) {
            return new Header(false, "", 0, TYPE_NAMES.get(0), Controller.NONE, MINIMUM_ROM, 0);
        }
        int typeCode = image[TYPE] & 0xFF;
        return new Header(true, title(image), typeCode, typeName(typeCode), controllerOf(typeCode),
                romBytesOf(image[ROM_SIZE] & 0xFF), ramBytesOf(image[RAM_SIZE] & 0xFF));
    }

    private static String title(byte[] image) {
        StringBuilder title = new StringBuilder();
        for (int index = 0; index < TITLE_LENGTH; index++) {
            int character = image[TITLE_START + index] & 0xFF;
            if (character < ' ' || character > '~') {
                break;
            }
            title.append((char) character);
        }
        return title.toString().stripTrailing();
    }

    private static String typeName(int typeCode) {
        String name = TYPE_NAMES.get(typeCode);
        return name != null ? name : String.format("$%02X", typeCode);
    }

    private static Controller controllerOf(int typeCode) {
        return switch (typeCode) {
            case 0x00, 0x08, 0x09 -> Controller.NONE;
            case 0x01, 0x02, 0x03 -> Controller.MBC1;
            case 0x0F, 0x10, 0x11, 0x12, 0x13 -> Controller.MBC3;
            case 0x19, 0x1A, 0x1B, 0x1C, 0x1D, 0x1E -> Controller.MBC5;
            default -> Controller.UNSUPPORTED;
        };
    }

    /** 0148: 32 KiB shifted by the code, for $00–$08; 0 for any other. */
    private static int romBytesOf(int code) {
        return code <= LAST_ROM_SIZE_CODE ? MINIMUM_ROM << code : 0;
    }

    private static int ramBytesOf(int code) {
        return switch (code) {
            case 2 -> 8 * 1024;
            case 3 -> 32 * 1024;
            case 4 -> 128 * 1024;
            case 5 -> 64 * 1024;
            default -> 0;
        };
    }

    /** Whether the cartridge answers {@code address}: 0000–7FFF and A000–BFFF. */
    public static boolean answers(int address) {
        return address >= 0 && address < ROM_END || address >= RAM_START && address <= RAM_END;
    }

    public Controller controller() {
        return controller;
    }

    public Header header() {
        return header;
    }

    /** How many bytes the ROM has: the header's, or the image's own size rounded up when the header says none. */
    public int romBytes() {
        return romBytes;
    }

    public int ramBytes() {
        return ramBytes;
    }

    /** The byte at {@code address}; FF where nothing answers (a disabled, absent or clock RAM, an empty image). */
    public int read(int address) {
        if (address >= RAM_START && address <= RAM_END) {
            return readRam(address - RAM_START);
        }
        if (address < 0 || address >= ROM_END || image.length == 0) {
            return OPEN_BUS;
        }
        int offset = romBankAt(address) * ROM_BANK_BYTES + (address & (ROM_BANK_BYTES - 1));
        return offset < image.length ? image[offset] & 0xFF : 0;
    }

    private int readRam(int offset) {
        if (!ramReachable()) {
            return OPEN_BUS;
        }
        return ram[ramOffset(offset)] & 0xFF;
    }

    private boolean ramReachable() {
        return ramBytes > 0 && ramEnabled() && !rtcSelected();
    }

    private int ramOffset(int offset) {
        return (ramBank() * RAM_BANK_SIZE + offset) % ramBytes;
    }

    /** A write at {@code address}: to the RAM when it is reachable, else to the controller's registers. */
    public void write(int address, int value) {
        int data = value & 0xFF;
        if (address >= RAM_START && address <= RAM_END) {
            if (ramReachable()) {
                ram[ramOffset(address - RAM_START)] = (byte) data;
            }
            return;
        }
        if (address < 0 || address >= ROM_END) {
            return;
        }
        Registers before = registers;
        registers = switch (controller) {
            case MBC1 -> writeMbc1(before, address, data);
            case MBC3 -> writeMbc3(before, address, data);
            case MBC5 -> writeMbc5(before, address, data);
            default -> before;
        };
        registers = new Registers(registers.ramEnabled(), registers.romLow(), registers.romHigh(), registers.second(),
                registers.mode(), address, data);
    }

    private static Registers writeMbc1(Registers before, int address, int data) {
        return switch (address >> 13) {
            case 0 -> enable(before, data);
            case 1 -> new Registers(before.ramEnabled(), data & 0x1F, 0, before.second(), before.mode(), 0, 0);
            case 2 -> new Registers(before.ramEnabled(), before.romLow(), 0, data & 0x03, before.mode(), 0, 0);
            default -> new Registers(before.ramEnabled(), before.romLow(), 0, before.second(), data & 0x01, 0, 0);
        };
    }

    private static Registers writeMbc3(Registers before, int address, int data) {
        return switch (address >> 13) {
            case 0 -> enable(before, data);
            case 1 -> new Registers(before.ramEnabled(), data & 0x7F, 0, before.second(), 0, 0, 0);
            case 2 -> new Registers(before.ramEnabled(), before.romLow(), 0, data & 0x0F, 0, 0, 0);
            default -> before;
        };
    }

    private Registers writeMbc5(Registers before, int address, int data) {
        return switch (address >> 12) {
            case 0, 1 -> enable(before, data);
            case 2 -> new Registers(before.ramEnabled(), data, before.romHigh(), before.second(), 0, 0, 0);
            case 3 -> new Registers(before.ramEnabled(), before.romLow(), data & 1, before.second(), 0, 0, 0);
            case 4, 5 -> new Registers(before.ramEnabled(), before.romLow(), before.romHigh(),
                    data & (rumble ? 0x07 : 0x0F), 0, 0, 0);
            default -> before;
        };
    }

    private static Registers enable(Registers before, int data) {
        return new Registers((data & 0x0F) == RAM_ENABLE_NIBBLE, before.romLow(), before.romHigh(), before.second(),
                before.mode(), 0, 0);
    }

    /** The ROM bank {@code address} (0000–7FFF) reads from now, already masked to the ROM's size. */
    public int romBankAt(int address) {
        int banks = romBanks();
        int bank = address < SWITCHABLE ? fixedBank() : switchableBank();
        return bank & (banks - 1);
    }

    private int fixedBank() {
        return controller == Controller.MBC1 && registers.mode() == 1 ? registers.second() << 5 : 0;
    }

    private int switchableBank() {
        return switch (controller) {
            case MBC1 -> registers.second() << 5 | oneIfZero(registers.romLow());
            case MBC3 -> oneIfZero(registers.romLow());
            case MBC5 -> registers.romHigh() << 8 | registers.romLow();
            default -> 1;
        };
    }

    private static int oneIfZero(int bank) {
        return bank == 0 ? 1 : bank;
    }

    /** How many 16 KB banks the ROM has. */
    public int romBanks() {
        return Math.max(2, romBytes / ROM_BANK_BYTES);
    }

    /** How many 8 KB banks the RAM has (0 when none). */
    public int ramBanks() {
        return Math.max(ramBytes > 0 ? 1 : 0, ramBytes / RAM_BANK_SIZE);
    }

    /** The RAM bank A000–BFFF reads from now, masked to the RAM's size. */
    public int ramBank() {
        if (ramBytes == 0) {
            return 0;
        }
        int selected = switch (controller) {
            case MBC1 -> registers.mode() == 1 ? registers.second() : 0;
            case MBC3, MBC5 -> registers.second();
            default -> 0;
        };
        return selected & (ramBanks() - 1);
    }

    public boolean ramEnabled() {
        return controller == Controller.NONE ? ramBytes > 0 : registers.ramEnabled();
    }

    /** MBC3 with a clock register ($08–$0C) selected: the clock is not built, it reads FF. */
    public boolean rtcSelected() {
        return controller == Controller.MBC3 && registers.second() >= FIRST_CLOCK_SELECT
                && registers.second() <= LAST_CLOCK_SELECT;
    }

    public Registers registers() {
        return registers;
    }

    /** What the face shows: where every bank is. */
    public Shown shown() {
        return new Shown(header, controller, registers, romBanks(), romBankAt(0), romBankAt(SWITCHABLE), ramBanks(),
                ramBank(), rtcSelected(), ramBytes);
    }

    /** Every register as at power on; the RAM keeps its bytes. */
    public void resetRegisters() {
        registers = new Registers(false, 0, 0, 0, 0, NO_WRITE, 0);
    }

    public State state() {
        return new State(registers, ram);
    }

    public void restore(State saved) {
        registers = saved.registers();
        ram = Arrays.copyOf(saved.ram(), ramBytes);
    }

    /** The RAM empty again (a restart of the simulation). */
    public void clearRam() {
        Arrays.fill(ram, (byte) 0);
    }
}
