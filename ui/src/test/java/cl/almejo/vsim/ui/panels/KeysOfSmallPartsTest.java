package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import static org.assertj.core.api.Assertions.assertThat;

/** The keys of the palette's tree and of the push-by-keys parts, bound where they were before they were moved. */
class KeysOfSmallPartsTest {

    @Test
    void enterAndSpaceRunTheActionOfAComponentThatPressesWithKeys() {
        JPanel part = new JPanel();
        boolean[] pressed = {false};

        Accessibles.pressWithKeys(part, () -> pressed[0] = true);

        Object enter = part.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0));
        Object space = part.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0));
        assertThat(enter).isNotNull().isEqualTo(space);
        part.getActionMap().get(enter).actionPerformed(null);
        assertThat(pressed[0]).isTrue();
    }

    @Test
    void theContextMenuKeysOpenThePalettesPopup() {
        PalettePanel palette = new PalettePanel(StandardComponentTypes.registry(), PainterRegistry.standard(),
                ColorScheme.LIGHT, type -> { });
        JTree tree = PalettePanelAccess.tree(palette);

        assertThat(tree.getInputMap().get(KeyStroke.getKeyStroke(KeyEvent.VK_F10, InputEvent.SHIFT_DOWN_MASK)))
                .isEqualTo("palette.contextMenu");
        assertThat(tree.getInputMap().get(KeyStroke.getKeyStroke(KeyEvent.VK_CONTEXT_MENU, 0)))
                .isEqualTo("palette.contextMenu");
        assertThat(tree.getActionMap().get("palette.contextMenu")).isNotNull();
    }
}
