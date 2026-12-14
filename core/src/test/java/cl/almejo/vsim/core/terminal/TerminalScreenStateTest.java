package cl.almejo.vsim.core.terminal;

import org.junit.jupiter.api.Test;

import java.util.List;

import static cl.almejo.vsim.core.terminal.ScreenWriter.rows;
import static cl.almejo.vsim.core.terminal.ScreenWriter.vt;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The saved state of a Terminal screen and of a typing queue («volver atrás», spec §4.2, §4.9): cells, scrollback,
 * transcript, byte log, half-received characters and sequences come back; versions and byte-log epochs never go back.
 */
class TerminalScreenStateTest {

    private static TerminalSettings withScrollback(int rows, int scrollbackLines) {
        return new TerminalSettings(TerminalMode.VT, rows, 10, scrollbackLines, true, 8, TerminalEncoding.UTF8,
                true, false, true, 8);
    }

    /** Writes the ASCII {@code text} from simulation time {@code time}, one byte per time unit. */
    private static void write(TerminalScreen screen, String text, long time) {
        for (int index = 0; index < text.length(); index++) {
            screen.write(text.charAt(index), time + index);
        }
    }

    private static List<String> historyText(TerminalScreen screen) {
        return screen.history(100).stream().map(row -> new TerminalFrameRows(row).text()).toList();
    }

    /** One history row as text, trailing spaces trimmed. */
    private record TerminalFrameRows(TerminalCell[] row) {
        String text() {
            StringBuilder text = new StringBuilder();
            for (TerminalCell cell : row) {
                text.appendCodePoint(cell.codePoint());
            }
            return text.toString().stripTrailing();
        }
    }

    @Test
    void aRestoredScreenGetsBackItsCellsScrollbackTranscriptAndCursor() {
        TerminalScreen screen = new TerminalScreen(withScrollback(2, 50));
        write(screen, "uno\ndos\ntres\n", 0);
        TerminalScreen.State saved = screen.saveState();
        List<String> rowsThen = rows(screen);
        List<String> historyThen = historyText(screen);
        String transcriptThen = screen.transcript();
        int cursorRowThen = screen.frame().cursorRow();

        write(screen, "cuatro\ncinco\nseis", 100);
        screen.restoreState(saved);

        assertThat(rows(screen)).isEqualTo(rowsThen);
        assertThat(historyText(screen)).isEqualTo(historyThen).containsExactly("uno", "dos");
        assertThat(screen.transcript()).isEqualTo(transcriptThen);
        assertThat(screen.frame().cursorRow()).isEqualTo(cursorRowThen);
        assertThat(screen.saveState()).isEqualTo(saved);
    }

    @Test
    void aRestoredScreenStartsANewByteLogEpochWithTheSavedBytes() {
        TerminalScreen screen = vt(2, 10);
        write(screen, "ab", 0);
        TerminalScreen.State saved = screen.saveState();
        long epochBefore = screen.byteLog().epoch();
        List<ByteLog.Entry> bytesThen = screen.byteLog().since(0);

        write(screen, "cd", 10);
        screen.restoreState(saved);

        assertThat(screen.byteLog().epoch()).isNotEqualTo(epochBefore);
        assertThat(screen.byteLog().lastSequence()).isEqualTo(2);
        assertThat(screen.byteLog().since(0)).isEqualTo(bytesThen);
    }

    @Test
    void theVersionNeverGoesBackSoReadersSeeTheChange() {
        TerminalScreen screen = vt(2, 10);
        write(screen, "a", 0);
        TerminalScreen.State saved = screen.saveState();
        write(screen, "bcd", 10);
        long versionBefore = screen.version();

        screen.restoreState(saved);

        assertThat(screen.version()).isGreaterThan(versionBefore);
        assertThat(screen.frame().version()).isEqualTo(screen.version());
        assertThat(rows(screen).get(0)).isEqualTo("a");
    }

    @Test
    void halfACharacterComesBackAndFinishesAfterTheRestore() {
        TerminalScreen screen = vt(1, 10);
        screen.write(0xC3, 0);
        TerminalScreen.State saved = screen.saveState();
        write(screen, "xy", 1);

        screen.restoreState(saved);
        screen.write(0xB1, 5);

        assertThat(rows(screen)).containsExactly("ñ");
    }

    @Test
    void halfAControlSequenceComesBackAndFinishesAfterTheRestore() {
        TerminalScreen screen = vt(1, 10);
        write(screen, "\u001b[3", 0);
        TerminalScreen.State saved = screen.saveState();
        write(screen, "mzz", 5);

        screen.restoreState(saved);
        write(screen, "Cx", 10);

        assertThat(rows(screen)).containsExactly("   x");
    }

    @Test
    void anUnchangedScreenGivesTheSamePhoto() {
        TerminalScreen screen = new TerminalScreen(withScrollback(2, 50));
        write(screen, "uno\ndos\ntres\n", 0);

        TerminalScreen.State first = screen.saveState();

        assertThat(screen.saveState()).isSameAs(first);
    }

    @Test
    void writingAfterAPhotoLeavesThePhotoAsItWas() {
        TerminalScreen screen = vt(2, 10);
        write(screen, "ab", 0);
        TerminalScreen.State saved = screen.saveState();
        TerminalScreen other = vt(2, 10);
        other.restoreState(saved);

        write(screen, "cd", 10);

        assertThat(other.saveState()).isEqualTo(saved);
        assertThat(rows(other).get(0)).isEqualTo("ab");
    }

    @Test
    void aTypingQueueComesBackWithItsCursorAndANewerVersion() {
        KeyQueue queue = new KeyQueue(8);
        queue.insert(new byte[]{'a'});
        queue.insert(new byte[]{'b'});
        queue.edit(TypingEdit.CURSOR_LEFT);
        KeyQueue.State saved = queue.state();
        queue.insert(new byte[]{'x'});
        queue.pop();
        long versionBefore = queue.version();

        KeyQueue restored = queue.restoredFrom(saved);

        assertThat(restored.head(8)).containsExactly((int) 'a', (int) 'b');
        assertThat(restored.cursor()).isEqualTo(1);
        assertThat(restored.capacity()).isEqualTo(8);
        assertThat(restored.version()).isGreaterThan(versionBefore);
        assertThat(restored.state()).isEqualTo(saved);
    }
}
