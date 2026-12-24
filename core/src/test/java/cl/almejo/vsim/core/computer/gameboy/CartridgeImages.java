package cl.almejo.vsim.core.computer.gameboy;

import java.nio.charset.StandardCharsets;

/** Small synthetic cartridge images: bank N starts with the bytes N (low) and N / 256 (high). Never a real game. */
final class CartridgeImages {

    static final int BANK = 0x4000;

    private CartridgeImages() {
    }

    /** An image of {@code banks} 16 KB banks with a header of {@code typeCode}, ROM size code and RAM size code. */
    static byte[] image(int banks, int typeCode, int ramCode, String title) {
        byte[] image = new byte[banks * BANK];
        for (int bank = 0; bank < banks; bank++) {
            image[bank * BANK] = (byte) bank;
            image[bank * BANK + 1] = (byte) (bank >> 8);
        }
        byte[] name = title.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(name, 0, image, 0x134, Math.min(name.length, 16));
        image[0x147] = (byte) typeCode;
        image[0x148] = (byte) Integer.numberOfTrailingZeros(banks / 2);
        image[0x149] = (byte) ramCode;
        return image;
    }

    static byte[] image(int banks, int typeCode, int ramCode) {
        return image(banks, typeCode, ramCode, "TEST");
    }
}
