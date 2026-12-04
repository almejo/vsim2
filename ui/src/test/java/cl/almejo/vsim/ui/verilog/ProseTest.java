package cl.almejo.vsim.ui.verilog;

import com.formdev.flatlaf.util.UIScale;
import org.junit.jupiter.api.Test;

import javax.swing.JTextArea;

import static org.assertj.core.api.Assertions.assertThat;

class ProseTest {

    @Test
    void aParagraphIsReadOnlyWrapsAtWordsAndTakesThePanelsBackground() {
        JTextArea paragraph = Prose.block("texto largo");

        assertThat(paragraph.isEditable()).isFalse();
        assertThat(paragraph.getLineWrap()).isTrue();
        assertThat(paragraph.getWrapStyleWord()).isTrue();
        assertThat(paragraph.isOpaque()).isFalse();
        assertThat(paragraph.getText()).isEqualTo("texto largo");
    }

    @Test
    void theFixedWidthFollowsTheInterfaceSize() {
        assertThat(Prose.width()).isEqualTo("w " + UIScale.scale(Prose.UNSCALED_WIDTH) + "!");
    }
}
