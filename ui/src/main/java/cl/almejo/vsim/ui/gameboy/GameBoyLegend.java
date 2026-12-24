package cl.almejo.vsim.ui.gameboy;

import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.util.function.Function;

/** The legend of the colours a Game Boy part's face uses: a little square and what it says, one a row. */
public final class GameBoyLegend {

    private GameBoyLegend() {
    }

    /**
     * The legend named {@code name} with a row per meaning; {@code color} is asked each time a square is painted,
     * {@code text} once.
     */
    public static <M> JPanel of(String name, M[] meanings, Function<M, Color> color, Function<M, String> text) {
        JPanel legend = new JPanel(new MigLayout("insets 0, gap 6 2, wrap 2", "[][grow]"));
        legend.setOpaque(false);
        legend.setName(name);
        for (M meaning : meanings) {
            legend.add(new ColourSwatch(() -> color.apply(meaning)));
            legend.add(new JLabel(text.apply(meaning)));
        }
        return legend;
    }
}
