package cl.almejo.vsim.ui.gameboy;

/** Reads the texts of the Game Boy rows for a test: the words, without the HTML that says how wide they wrap. */
final class WrappedTexts {

    private WrappedTexts() {
    }

    /** {@code text} as the user reads it when {@link GameBoyWrappedText} wrapped it; any other text as it is. */
    static String words(String text) {
        return text == null ? null : text.replaceFirst("^<html><body style='width: \\d+px'>", "");
    }
}
