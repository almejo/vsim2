package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.TextRenderers;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import java.util.Optional;

/**
 * The pixel screen's «Paleta» box: it lists what goes with the bits chosen, names each as the spec does for them, and
 * is disabled (never hidden) with 16 bits, saying why. A palette set before the bits that go with it (a profile
 * chosen sets its values one by one) is listed until the bits follow.
 */
public final class PixelScreenPaletteBox extends JComboBox<String> {

    private int bits;

    public PixelScreenPaletteBox(int bits, String selected) {
        super(new DefaultComboBoxModel<>());
        setRenderer(TextRenderers.of((item, index) -> shownName(String.valueOf(item), index)));
        offerFor(bits, selected);
    }

    @Override
    public void setSelectedItem(Object item) {
        DefaultComboBoxModel<String> model = (DefaultComboBoxModel<String>) getModel();
        if (item instanceof String palette && PixelScreenTypes.PALETTES.contains(palette)
                && model.getIndexOf(palette) < 0) {
            model.addElement(palette);
        }
        super.setSelectedItem(item);
    }

    /**
     * Offers what goes with {@code newBits}. The palette chosen stays when it goes with them; otherwise another is
     * chosen ({@link PixelScreenPalettes#suiting}) and the one given up is returned.
     */
    public Optional<String> follow(int newBits) {
        String before = String.valueOf(getSelectedItem());
        String after = PixelScreenPalettes.suiting(before, newBits);
        offerFor(newBits, after);
        return before.equals(after) ? Optional.empty() : Optional.of(before);
    }

    private void offerFor(int newBits, String selected) {
        bits = newBits;
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>(
                PixelScreenTypes.palettesFor(newBits).toArray(String[]::new));
        if (model.getIndexOf(selected) < 0) {
            model.addElement(selected);
        }
        model.setSelectedItem(selected);
        setModel(model);
        boolean direct = newBits == PixelFormat.DIRECT_BITS;
        setEnabled(!direct);
        setToolTipText(direct ? Messages.text("pixelScreen.paletteDirect") : null);
    }

    private String shownName(String palette, int index) {
        if (index < 0 && bits == PixelFormat.DIRECT_BITS) {
            return Messages.text("pixelScreen.paletteDirectShown");
        }
        return PixelScreenPalettes.name(palette, bits);
    }
}
