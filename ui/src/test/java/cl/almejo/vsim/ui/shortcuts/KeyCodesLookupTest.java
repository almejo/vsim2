package cl.almejo.vsim.ui.shortcuts;

import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.KeyStroke;
import java.awt.event.KeyEvent;

import static org.assertj.core.api.Assertions.assertThat;

/** The strokes Swing looks an event up by: the extended key code first when the key has no {@code VK_} constant. */
class KeyCodesLookupTest {

    @Test
    void aKeyWithAConstantIsLookedUpByItsPlainStrokeOnly() {
        KeyEvent event = new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_A, 'a') {
            @Override
            public int getExtendedKeyCode() {
                return KeyEvent.VK_A; // the system sets it; the constructor does not
            }
        };

        assertThat(KeyCodes.lookupStrokes(event)).containsExactly(KeyStroke.getKeyStrokeForEvent(event));
    }

    @Test
    void aKeyKnownOnlyByItsExtendedCodeIsLookedUpByItFirst() {
        KeyEvent event = new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_UNDEFINED,
                KeyEvent.CHAR_UNDEFINED) {
            @Override
            public int getExtendedKeyCode() {
                return KeyCodes.EXTENDED_FLAG + 0xBA; // º on a Spanish layout on Linux
            }
        };

        assertThat(KeyCodes.lookupStrokes(event)).containsExactly(
                KeyStroke.getKeyStroke(KeyCodes.EXTENDED_FLAG + 0xBA, 0, false), KeyStroke.getKeyStrokeForEvent(event));
    }
}
