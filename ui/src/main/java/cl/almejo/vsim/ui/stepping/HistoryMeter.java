package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.ui.i18n.Messages;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import java.awt.Component;
import java.awt.Dimension;

/**
 * The status bar's meter of the circuit's history (spec 2026-12-14-volver-atras-design §1): «Historia», a thin bar
 * filled with the memory kept against the limit and «12 / 64 MB», the steps and the oldest time in its tooltip. Shown
 * only while the circuit keeps history (a status, not a tool), running or paused. The bar is a
 * {@link JProgressBar}: its colours are the theme's, read when it paints. EDT only.
 */
final class HistoryMeter extends JPanel {

    /** Thousandths: the bar moves smoothly however big the limit is. */
    private static final int BAR_MAXIMUM = 1_000;
    private static final int BAR_WIDTH = 48;
    private static final int BAR_HEIGHT = 6;

    private final JProgressBar bar = new JProgressBar(0, BAR_MAXIMUM);
    private final JLabel amount = new JLabel();

    HistoryMeter() {
        super(new MigLayout("insets 0, gap 4", "[][][]", "[center]"));
        setOpaque(false);
        bar.setPreferredSize(new Dimension(UIScale.scale(BAR_WIDTH), UIScale.scale(BAR_HEIGHT)));
        bar.setMinimumSize(bar.getPreferredSize()); // beside a long step text the meter keeps its size
        add(new JLabel(Messages.text("history.meter.label")));
        add(bar);
        add(amount);
        setVisible(false);
    }

    /** Follows {@code summary} when {@code shown}; hidden otherwise. Changes only what changed (it runs per frame). */
    void show(boolean shown, HistorySummary summary) {
        if (shown != isVisible()) {
            setVisible(shown);
        }
        if (!shown) {
            return;
        }
        String text = HistoryMeterText.amount(summary);
        if (!text.equals(amount.getText())) {
            amount.setText(text);
        }
        bar.setValue((int) Math.round(HistoryMeterText.fraction(summary) * BAR_MAXIMUM));
        String tooltip = HistoryMeterText.tooltip(summary);
        if (!tooltip.equals(getToolTipText())) {
            setToolTipText(tooltip);
            for (Component child : getComponents()) {
                ((JComponent) child).setToolTipText(tooltip);
            }
        }
    }

    JProgressBar bar() {
        return bar;
    }

    JLabel amount() {
        return amount;
    }
}
