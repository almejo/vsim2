package cl.almejo.vsim.core.computer.gameboy;

import java.util.List;
import java.util.Objects;

/**
 * Who answers each address of the Game Boy's bus (spec 2026-12-21-video-y-sistema §4): one table used by the parts that
 * decode their own addresses, by the docs and by the AI. A new part is a new row (spec §11). An address in no row is
 * answered by nobody (the core's «Lectura sin respuesta» decides what it reads); only the BIOS row overlaps another.
 */
public final class GameBoyMap {

    /** Who answers a row. */
    public enum Owner {
        /** The BIOS ROM, outside, while the system's BIOS pin is 1. */
        BIOS,
        /** The «Cartucho Game Boy»: its ROM and its RAM. */
        CARTRIDGE,
        /** The «Video Game Boy». */
        VIDEO,
        /** The work RAM, outside. */
        WORK_RAM,
        /** The «Sistema Game Boy». */
        SYSTEM,
        /** The core itself, with «RAM alta interna». */
        CORE,
        /** The «Sonido Game Boy». */
        SOUND,
        /** Nobody in M3: a read gives FF (the core's «Leer FF»). */
        NOBODY
    }

    /** How the row is found on the bus. */
    public enum Decoding {
        /** The example's small decoder drives the memory's CS. */
        OUTSIDE_DECODER,
        /** The part looks at A itself (it has no CS). */
        SELF_DECODED,
        /** The core serves it without the bus. */
        INSIDE_THE_CORE,
        /** Nobody answers: the core reads FF. */
        READS_FF
    }

    /** What the addresses of a row are. */
    public enum Area {
        BIOS_ROM, CARTRIDGE_ROM, VRAM, CARTRIDGE_RAM, WORK_RAM, ECHO_RAM, OAM, UNUSABLE, JOYPAD, TIMER,
        INTERRUPT_FLAGS, SOUND, VIDEO_REGISTERS, BIOS_OFF, HIGH_RAM, INTERRUPT_ENABLE
    }

    /** The addresses {@code first} to {@code last}, both included, and who answers them. */
    public record Row(int first, int last, Owner owner, Area area, Decoding decoding) {

        public Row {
            if (first < 0 || last > LAST_ADDRESS || first > last) {
                throw new IllegalArgumentException("not a range of the bus: " + first + "–" + last);
            }
            Objects.requireNonNull(owner, "owner");
            Objects.requireNonNull(area, "area");
            Objects.requireNonNull(decoding, "decoding");
        }

        public boolean contains(int address) {
            return address >= first && address <= last;
        }
    }

    private static final int LAST_ADDRESS = 0xFFFF;

    /** The table of spec §4, by first address. */
    public static final List<Row> ROWS = List.of(
            new Row(0x0000, 0x00FF, Owner.BIOS, Area.BIOS_ROM, Decoding.OUTSIDE_DECODER),
            new Row(0x0000, 0x7FFF, Owner.CARTRIDGE, Area.CARTRIDGE_ROM, Decoding.SELF_DECODED),
            new Row(0x8000, 0x9FFF, Owner.VIDEO, Area.VRAM, Decoding.SELF_DECODED),
            new Row(0xA000, 0xBFFF, Owner.CARTRIDGE, Area.CARTRIDGE_RAM, Decoding.SELF_DECODED),
            new Row(0xC000, 0xDFFF, Owner.WORK_RAM, Area.WORK_RAM, Decoding.OUTSIDE_DECODER),
            new Row(0xE000, 0xFDFF, Owner.NOBODY, Area.ECHO_RAM, Decoding.READS_FF),
            new Row(0xFE00, 0xFE9F, Owner.VIDEO, Area.OAM, Decoding.SELF_DECODED),
            new Row(0xFEA0, 0xFEFF, Owner.NOBODY, Area.UNUSABLE, Decoding.READS_FF),
            new Row(0xFF00, 0xFF00, Owner.SYSTEM, Area.JOYPAD, Decoding.SELF_DECODED),
            new Row(0xFF04, 0xFF07, Owner.SYSTEM, Area.TIMER, Decoding.SELF_DECODED),
            new Row(0xFF0F, 0xFF0F, Owner.SYSTEM, Area.INTERRUPT_FLAGS, Decoding.SELF_DECODED),
            new Row(0xFF10, 0xFF3F, Owner.SOUND, Area.SOUND, Decoding.SELF_DECODED),
            new Row(0xFF40, 0xFF4B, Owner.VIDEO, Area.VIDEO_REGISTERS, Decoding.SELF_DECODED),
            new Row(0xFF50, 0xFF50, Owner.SYSTEM, Area.BIOS_OFF, Decoding.SELF_DECODED),
            new Row(0xFF80, 0xFFFE, Owner.CORE, Area.HIGH_RAM, Decoding.INSIDE_THE_CORE),
            new Row(0xFFFF, 0xFFFF, Owner.CORE, Area.INTERRUPT_ENABLE, Decoding.INSIDE_THE_CORE));

    /**
     * The owners of each address as a mask of {@link Owner} ordinals, worked out once from {@link #ROWS}: the parts ask
     * on every change of A, so a lookup is one array read instead of a walk through the rows.
     */
    private static final byte[] OWNERS = ownersByAddress();

    private GameBoyMap() {
    }

    private static byte[] ownersByAddress() {
        byte[] owners = new byte[LAST_ADDRESS + 1];
        for (Row row : ROWS) {
            for (int address = row.first(); address <= row.last(); address++) {
                owners[address] |= (byte) (1 << row.owner().ordinal());
            }
        }
        return owners;
    }

    /** The rows holding {@code address}, in order: two for 0000–00FF (BIOS, cartridge), else one or none. */
    public static List<Row> rowsAt(int address) {
        return ROWS.stream().filter(row -> row.contains(address)).toList();
    }

    /** Whether the «Video Game Boy» answers {@code address}: its VRAM, its OAM or its registers. */
    public static boolean isVideo(int address) {
        return isOwnedBy(address, Owner.VIDEO);
    }

    /** Whether the «Sistema Game Boy» answers {@code address}. */
    public static boolean isSystem(int address) {
        return isOwnedBy(address, Owner.SYSTEM);
    }

    /** Whether the «Cartucho Game Boy» answers {@code address}: its ROM or its RAM. */
    public static boolean isCartridge(int address) {
        return isOwnedBy(address, Owner.CARTRIDGE);
    }

    /** Whether the «Sonido Game Boy» answers {@code address}: the sound registers and the wave RAM. */
    public static boolean isSound(int address) {
        return isOwnedBy(address, Owner.SOUND);
    }

    /** Whether the work RAM answers {@code address}. */
    public static boolean isWorkRam(int address) {
        return isOwnedBy(address, Owner.WORK_RAM);
    }

    /**
     * Whether a part outside the DMG-CPU chip answers {@code address}: the cartridge or the work RAM. Every other
     * address is the chip's own or nobody's.
     */
    public static boolean isOutsideTheChip(int address) {
        return isCartridge(address) || isWorkRam(address);
    }

    private static boolean isOwnedBy(int address, Owner owner) {
        return address >= 0 && address <= LAST_ADDRESS && (OWNERS[address] >> owner.ordinal() & 1) != 0;
    }
}
