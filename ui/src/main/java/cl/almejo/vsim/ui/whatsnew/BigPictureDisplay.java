package cl.almejo.vsim.ui.whatsnew;

import java.awt.Component;
import java.awt.image.BufferedImage;

/**
 * Where a tutorial page's picture is shown large when the user clicks it: a plain window over the editor in the
 * application ({@link BigPictureWindow}), a fake in tests.
 */
interface BigPictureDisplay {

    /**
     * Shows {@code picture} at up to its real size, fitted to the window of {@code over}; {@code name} is its name for a
     * screen reader. A picture already shown gives way to this one.
     */
    void show(BufferedImage picture, String name, Component over);

    /** Closes the picture (nothing when none shows). */
    void close();
}
