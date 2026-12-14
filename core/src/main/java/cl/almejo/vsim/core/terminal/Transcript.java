package cl.almejo.vsim.core.terminal;

/**
 * The text a Terminal received, as a person would read it on paper: printable characters and a {@code \n} per line
 * feed, with BS removing the last character of the line. Kept for «Detener al recibir» and «Salida esperada»; only
 * the last {@link #LIMIT} characters matter. Appending is amortised O(1): the buffer is trimmed only when it is twice
 * the limit.
 */
final class Transcript {

    /** The transcript at one instant («volver atrás»): the kept text and how much of it is kept. */
    record SavedState(String text, int keep) {
    }

    /** How many characters {@link #text()} returns at most. */
    static final int LIMIT = 4000;

    private final StringBuilder text = new StringBuilder();
    /** How many characters are kept: {@link #LIMIT}, or more when a longer suffix must still be matched. */
    private int keep = LIMIT;
    /** The last {@link #saved()} while nothing changed since; null once something did. */
    private SavedState saved;

    void append(int codePoint) {
        saved = null;
        text.appendCodePoint(codePoint);
        if (text.length() > 2 * keep) {
            text.delete(0, cutBefore(text.length() - keep));
        }
    }

    void newLine() {
        append('\n');
    }

    /** Removes the last character unless it is a line end: like Logisim's backspace, it never goes up a line. */
    void backspace() {
        int length = text.length();
        if (length == 0 || text.charAt(length - 1) == '\n') {
            return;
        }
        int last = text.offsetByCodePoints(length, -1);
        text.setLength(last);
        saved = null;
    }

    /** The last {@link #LIMIT} characters. */
    String text() {
        return text.substring(cutBefore(Math.max(0, text.length() - LIMIT)));
    }

    /** From now on keeps at least {@code characters} (for a suffix longer than {@link #LIMIT}); never keeps less. */
    void keepAtLeast(int characters) {
        if (characters > keep) {
            keep = characters;
            saved = null;
        }
    }

    /** Whether the text ends with {@code suffix}; costs the suffix's length, never a copy of the text. */
    boolean endsWith(String suffix) {
        int start = text.length() - suffix.length();
        if (start < 0) {
            return false;
        }
        for (int index = 0; index < suffix.length(); index++) {
            if (text.charAt(start + index) != suffix.charAt(index)) {
                return false;
            }
        }
        return true;
    }

    /** The transcript now; the same object while nothing changed, so two photos share it. */
    SavedState saved() {
        if (saved == null) {
            saved = new SavedState(text.toString(), keep);
        }
        return saved;
    }

    /** Puts back what {@link #saved()} gave. */
    void restore(SavedState state) {
        text.setLength(0);
        text.append(state.text());
        keep = state.keep();
        saved = state;
    }

    Transcript copy() {
        Transcript copy = new Transcript();
        copy.text.append(text);
        copy.keep = keep;
        return copy;
    }

    /** {@code index}, moved past a low surrogate so a character is never cut in half. */
    private int cutBefore(int index) {
        return index > 0 && Character.isLowSurrogate(text.charAt(index)) ? index + 1 : index;
    }
}
