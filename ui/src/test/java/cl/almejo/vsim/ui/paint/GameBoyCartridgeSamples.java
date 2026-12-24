package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCartridgeState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;

import java.nio.charset.StandardCharsets;

/** States of the «Cartucho Game Boy» for the painter's and the inspector's tests: tiny images made here, no game. */
public final class GameBoyCartridgeSamples {

    private static final int BANK = 0x4000;

    private GameBoyCartridgeSamples() {
    }

    /** A 64 KB image titled {@code title} with a header of {@code typeCode} and RAM size code {@code ramCode}. */
    public static byte[] image(String title, int typeCode, int ramCode) {
        byte[] image = new byte[4 * BANK];
        byte[] name = title.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(name, 0, image, 0x134, name.length);
        image[0x147] = (byte) typeCode;
        image[0x148] = 1;
        image[0x149] = (byte) ramCode;
        return image;
    }

    /** The state after the cartridge took what the writes in {@code writes} (address, value pairs) said. */
    public static GameBoyCartridgeState after(byte[] image, GameBoyCartridge.Choice choice, int... writes) {
        GameBoyCartridge cartridge = new GameBoyCartridge(image, choice);
        for (int index = 0; index < writes.length; index += 2) {
            cartridge.write(writes[index], writes[index + 1]);
        }
        return new GameBoyCartridgeState(cartridge.shown(), false, false, false, false);
    }

    /** An MBC1 cartridge of 64 KB with 8 KB of RAM: bank 3 at 4000, the RAM enabled, the last write the RAM's. */
    public static GameBoyCartridgeState busy() {
        return after(image("TESTROM", 0x02, 2), GameBoyCartridge.Choice.HEADER, 0x2000, 0x03, 0x6000, 0x01,
                0x0000, 0x0A);
    }

    /** The same cartridge just reset: nothing written. */
    public static GameBoyCartridgeState resting() {
        return after(image("TESTROM", 0x02, 2), GameBoyCartridge.Choice.HEADER);
    }

    /** {@code state} with its notes set. */
    public static GameBoyCartridgeState withNotes(GameBoyCartridgeState state, boolean clock, boolean reset,
                                                  boolean access, boolean noImage) {
        return new GameBoyCartridgeState(state.shown(), clock, reset, access, noImage);
    }
}
