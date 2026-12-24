package cl.almejo.vsim.core.component.standard;

import java.util.Random;

/** The small programs of the DMG-CPU's tests, one per subject, written here by hand in the SM83's machine code. */
final class DmgCpuPrograms {

    /** Where the programs count what happened, for a test to see that they did what they are for. */
    static final int COUNTER = 0xC000;
    /** The second counter or the byte the program saw last. */
    static final int SEEN = 0xC001;
    /** The page of the work RAM the DMA programs fill with the complement of each address. */
    static final int FILLED_PAGE = 0xC1;
    /** The opcodes the SM83 does not have, and STOP: a random program would end at the first one. */
    private static final String ENDS_A_RANDOM_PROGRAM = "10 D3 DB DD E3 E4 EB EC ED F4 FC FD";
    private static final int CARTRIDGE_TYPE = 0x147;

    private DmgCpuPrograms() {
    }

    /** The timer at the rate of {@code control} (TAC) counts its interrupts; the loop reads and clears DIV. */
    static byte[] timer(String control) {
        return GameBoyProgram.main("31 00 D0  21 00 C0  36 00  3E F0 E0 06  3E F8 E0 05  3E " + control + " E0 07 "
                        + "3E 04 E0 FF  FB  C3 80 01")
                .at(0x0050, "34 D9")
                .at(0x0180, "F0 05 EA 01 C0  F0 0F EA 02 C0  F0 04 EA 03 C0  C3 80 01").image();
    }

    /** The same at the fastest rate, writing DIV, TIMA and TAC while it counts. */
    static byte[] timerWrittenWhileItCounts() {
        return GameBoyProgram.main("31 00 D0  21 00 C0  36 00  3E FD E0 06  3E 05 E0 07  3E 04 E0 FF  FB  C3 80 01")
                .at(0x0050, "34 D9")
                .at(0x0180, "E0 04  F0 05 E0 05  00 E0 04  3E 04 E0 07  00 00 3E 05 E0 07  F0 05 EA 01 C0 C3 80 01")
                .image();
    }

    /** Reads the two halves of the gamepad in turn and counts its interrupts. */
    static byte[] gamepad() {
        return GameBoyProgram.main("31 00 D0  21 00 C0  36 00  3E 10 E0 FF  FB  C3 80 01")
                .at(0x0060, "34 D9")
                .at(0x0180, "3E 10 E0 00 F0 00 EA 01 C0  3E 20 E0 00 F0 00 EA 02 C0  AF E0 00  C3 80 01").image();
    }

    /**
     * Copies page {@code source} (two hex digits) to the OAM again and again from a routine in the high RAM, which
     * waits {@code wait} × 4 cycles (a DMA takes 162): the work RAM's page C1 and the VRAM's page 80 are filled first
     * with the screen off. The byte 5 of page C1 changes every time, and the loop reads the OAM.
     */
    static byte[] directMemoryAccess(String source, String wait) {
        return GameBoyProgram.main("31 00 D0  AF E0 40  21 00 C1  7D 2F 22 7D FE A0 20 F8 "
                        + "21 00 80  7D 2F 22 7D FE A0 20 F8  3E 91 E0 40 "
                        + "21 00 03  0E 80  2A E2 0C 79 FE 90 20 F8  C3 00 02")
                .at(0x0200, "CD 80 FF  FA 05 FE EA 01 C0  21 05 C1 34  21 00 C0 34  C3 00 02")
                .at(0x0300, "3E " + source + " E0 46  3E " + wait + " 3D 20 FD  C9").image();
    }

    /** V-blank and line interrupts (LYC, modes 2 and 0), IF written by hand and a tile that scrolls with LY. */
    static byte[] interrupts() {
        return GameBoyProgram.main("31 00 D0  AF E0 40  EA 00 C0  EA 01 C0  21 00 80  7D 22 7D FE 40 20 F9 "
                        + "3E 05 E0 45  3E 68 E0 41  3E E4 E0 47  3E 91 E0 40  3E 03 E0 FF  FB  3E 02 E0 0F "
                        + "C3 00 02")
                .at(0x0040, "E5 21 00 C0 34 E1 D9").at(0x0048, "E5 21 01 C0 34 E1 D9")
                .at(0x0200, "F0 44 E0 43 EA 02 C0  F0 41 EA 03 C0  F0 0F EA 04 C0  C3 00 02").image();
    }

    /**
     * Asks for the timer's interrupt by writing IF: the routine at 0050 keeps B, which the instruction right after the
     * write would make 1, in the counter; the main program leaves 99 as seen when it is back.
     */
    static byte[] interruptAskedByWritingItsFlag() {
        return GameBoyProgram.main("31 00 D0  3E 04 E0 FF  06 00  FB  00  E0 0F  04  00  3E 99 EA 01 C0  18 FE")
                .at(0x0050, "78 EA 00 C0 D9").image();
    }

    /** The four channels with sweep, envelopes and lengths; the loop reads the chip and, now and then, clears DIV. */
    static byte[] sound() {
        return GameBoyProgram.main("3E 80 E0 26  3E 57 E0 24  3E FB E0 25  3E 17 E0 10  3E B8 E0 11  3E F3 E0 12 "
                        + "3E 83 E0 13  3E C3 E0 14  3E B0 E0 16  3E A2 E0 17  3E 40 E0 18  3E C6 E0 19 "
                        + "3E 5A E0 30  3E C3 E0 31  3E 80 E0 1A  3E F0 E0 1B  3E 20 E0 1C  3E 10 E0 1D  3E C5 E0 1E "
                        + "3E 3A E0 20  3E F2 E0 21  3E 33 E0 22  3E C0 E0 23  0E 09  C3 00 02")
                .at(0x0200, "F0 26 EA 00 C0  F0 30 EA 01 C0  06 F0 05 20 FD  0D 20 F0  0E 09  E0 04  C3 00 02")
                .image();
    }

    /**
     * HALT with the interrupts on (served), off (only wakes) and off with a request waiting (its bug), then STOP until
     * a button: C005 counts the rounds.
     */
    static byte[] haltAndStop() {
        return GameBoyProgram.main("31 00 D0  3E F0 E0 06  3E 05 E0 07  3E 14 E0 FF  21 00 C0  AF E0 00  C3 80 01")
                .at(0x0050, "34 D9")
                .at(0x0180, "FB 76 00  F3 76 04 76 04  AF E0 0F  10 00  AF E0 0F  21 01 C0 34 21 00 C0  C3 80 01")
                .image();
    }

    /** Writes the cartridge's registers and RAM and the work RAM, and reads them back. */
    static byte[] cartridgeRam() {
        return GameBoyProgram.main("3E 0A EA 00 00  21 00 A0  C3 80 01")
                .at(0x0180, "2C 7D 77 EA 01 C0 7E EA 00 C0 EA 00 E0 FA 00 E0 EA 02 C0  EA 00 20  C3 80 01").image();
    }

    /** A cartridge full of random bytes, all of them opcodes that go on. */
    static byte[] random(Random random) {
        byte[] image = new GameBoyProgram().image();
        for (int address = 0; address < image.length; address++) {
            int value;
            do {
                value = random.nextInt(0x100);
            } while (ENDS_A_RANDOM_PROGRAM.contains("%02X".formatted(value)));
            if (address != CARTRIDGE_TYPE && address != CARTRIDGE_TYPE + 1 && address != CARTRIDGE_TYPE + 2) {
                image[address] = (byte) value;
            }
        }
        return image;
    }
}
