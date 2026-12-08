package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.panels.MouseClicks;

import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.image.BufferedImage;

/**
 * A tutorial page's picture shown large: a plain non-modal window with no title bar, centred over the editor's window,
 * at up to the picture's real size and never bigger than nine tenths of that window. A click on it or Esc closes it.
 * A thin shell whose window is never created in tests (the tutorial talks to {@link BigPictureDisplay}).
 */
final class BigPictureWindow implements BigPictureDisplay {

    /** The most of the editor's window the picture takes, so the window still shows around it. */
    private static final double MOST_OF_THE_WINDOW = 0.9;

    private JDialog dialog;

    @Override
    public void show(BufferedImage picture, String name, Component over) {
        close();
        Window owner = SwingUtilities.getWindowAncestor(over);
        if (owner == null) {
            return;
        }
        JDialog shown = new JDialog(owner, name, Dialog.ModalityType.MODELESS);
        shown.setUndecorated(true);
        Picture content = new Picture(picture);
        content.getAccessibleContext().setAccessibleName(name);
        content.addMouseListener(MouseClicks.onClick(this::close));
        shown.setContentPane(content);
        ModalDialogs.closeOnEscape(shown.getRootPane(), this::close);
        shown.setSize(fitted(picture, owner.getBounds()));
        shown.setLocationRelativeTo(owner);
        dialog = shown;
        shown.setVisible(true);
        shown.requestFocus();
    }

    /** The picture's size, shrunk to nine tenths of {@code window} keeping its aspect when it is bigger. */
    private static Dimension fitted(BufferedImage picture, Rectangle window) {
        double shrink = Math.min(1, Math.min(window.width * MOST_OF_THE_WINDOW / picture.getWidth(),
                window.height * MOST_OF_THE_WINDOW / picture.getHeight()));
        return new Dimension((int) Math.round(picture.getWidth() * shrink),
                (int) Math.round(picture.getHeight() * shrink));
    }

    @Override
    public void close() {
        if (dialog != null) {
            dialog.dispose();
            dialog = null;
        }
    }

    /**
     * The picture drawn to the whole window, with the tutorial's border around it. A {@link JPanel}, not a bare
     * {@code JComponent}: that one has no accessible context to carry the picture's name.
     */
    static final class Picture extends JPanel {

        private final BufferedImage image;
        private final ScaledPicture scaled = new ScaledPicture();

        Picture(BufferedImage image) {
            this.image = image;
            setOpaque(true);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                scaled.paint(painter, image, getWidth(), getHeight());
                painter.setColor(TipPicture.borderColour());
                painter.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
            } finally {
                painter.dispose();
            }
        }
    }
}
