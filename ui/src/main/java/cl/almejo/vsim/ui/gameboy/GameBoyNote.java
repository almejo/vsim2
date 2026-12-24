package cl.almejo.vsim.ui.gameboy;

import javax.swing.JTextArea;
import javax.swing.UIManager;

/** A short explanation that wraps to the width it is given, looking like a label. */
final class GameBoyNote extends JTextArea {

    GameBoyNote(String text) {
        super(text);
        setLineWrap(true);
        setWrapStyleWord(true);
        setEditable(false);
        setFocusable(false);
        setOpaque(false);
        setBorder(null);
        setFont(UIManager.getFont("Label.font"));
    }
}
