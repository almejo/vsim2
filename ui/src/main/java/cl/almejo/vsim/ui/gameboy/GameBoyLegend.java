package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PanelMeaning;
import net.miginfocom.swing.MigLayout;

import javax.swing.JPanel;
import java.util.function.Supplier;

/** The legend of the colours a Game Boy part's face uses: a little square and what it says, one a row. */
public final class GameBoyLegend {

    private GameBoyLegend() {
    }

    /**
     * The legend named {@code name} with a row per meaning. Its line is the bundle text of the meaning's key under
     * {@code prefix}, read once; the colour of its square is asked of {@code scheme} each time it is painted.
     */
    public static <M extends PanelMeaning> JPanel of(String name, M[] meanings, String prefix,
                                                     Supplier<ColorScheme> scheme) {
        JPanel legend = new JPanel(new MigLayout("insets 0, gap 6 2, wrap 2", "[pref!][grow]"));
        legend.setOpaque(false);
        legend.setName(name);
        for (M meaning : meanings) {
            legend.add(new ColourSwatch(() -> meaning.panelColor().color(scheme.get())));
            legend.add(GameBoyWrappedText.fitted(Messages.text(meaning.legendKey(prefix))));
        }
        return legend;
    }
}
