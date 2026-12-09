package cl.almejo.vsim.ui.waveform;

import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;

import static org.assertj.core.api.Assertions.assertThat;

class RowClickTest {

    private static RowClick clickWith(int modifiers) {
        JLabel source = new JLabel();
        return RowClick.of(new MouseEvent(source, MouseEvent.MOUSE_PRESSED, 0,
                modifiers | InputEvent.BUTTON1_DOWN_MASK, 0, 0, 1, false, MouseEvent.BUTTON1));
    }

    @Test
    void theModifiersSayHowTheClickSelects() {
        assertThat(clickWith(0)).isEqualTo(RowClick.SINGLE);
        assertThat(clickWith(InputEvent.CTRL_DOWN_MASK)).isEqualTo(RowClick.TOGGLE);
        assertThat(clickWith(InputEvent.META_DOWN_MASK)).as("⌘ on macOS").isEqualTo(RowClick.TOGGLE);
        assertThat(clickWith(InputEvent.SHIFT_DOWN_MASK)).isEqualTo(RowClick.RANGE);
        assertThat(clickWith(InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK)).isEqualTo(RowClick.ADD_RANGE);
    }
}
