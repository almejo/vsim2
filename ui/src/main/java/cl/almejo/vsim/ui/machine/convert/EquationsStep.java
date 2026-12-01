package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.logic.KarnaughLayout;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.machine.convert.ConversionPlan;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.KarnaughMaps;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import cl.almejo.vsim.ui.panels.VerticalScrollPanel;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Step 4 «Ecuaciones»: with binary or Gray and a map that fits (decision 4 of hitos 5–7), the Karnaugh assistant's maps of
 * every next-state bit and output with their groups explained ({@link KarnaughMaps}); above, the minimized equations
 * with each term in words; with one flip-flop per state, the equations read from the arrows, each arrow in words.
 */
final class EquationsStep extends JPanel {

    private static final int EDGE = 4;
    private static final int SIDE = 12;

    private final ConversionAssistantModel model;
    private final BooleanSupplier animations;
    private final List<String> texts = new ArrayList<>();
    private final List<EquationCard> cards = new ArrayList<>();
    private ConversionPlan shown;

    EquationsStep(ConversionAssistantModel model, BooleanSupplier animations) {
        super(new BorderLayout());
        this.model = model;
        this.animations = animations;
        refresh();
    }

    void refresh() {
        Optional<ConversionPlan> plan = model.preview().map(ConversionAssistantModel.Preview::plan);
        if (plan.isEmpty() || plan.get() == shown) {
            return;
        }
        shown = plan.get();
        removeAll();
        texts.clear();
        cards.clear();
        Optional<Minimization> minimization = shown.minimization();
        if (minimization.isPresent() && shown.mapFits()) {
            JPanel maps = new JPanel(new BorderLayout());
            maps.add(paragraph(Messages.text("machine.convert.equations.help"), Font.PLAIN), BorderLayout.NORTH);
            maps.add(KarnaughMaps.of(minimization.get().spec(), minimization.get().form(), animations),
                    BorderLayout.CENTER);
            add(maps, BorderLayout.CENTER);
        } else if (minimization.isPresent()) {
            add(equations(Messages.format("machine.convert.equations.noMap", shown.table().variableCount(),
                    KarnaughLayout.MAXIMUM_INPUTS),
                    ConversionTexts.minimizedCards(shown, model.machine(), minimization.get())));
        } else {
            add(equations(Messages.text("machine.convert.equations.oneHot"),
                    ConversionTexts.readCards(shown, model.machine())));
        }
        revalidate();
        repaint();
    }

    private JScrollPane equations(String introduction, List<EquationCard> equations) {
        JPanel list = new VerticalScrollPanel(new MigLayout("insets 12, fillx, wrap 1", "[grow, fill]"), false);
        list.add(paragraph(introduction, Font.PLAIN), "wmin 100");
        cards.clear();
        for (EquationCard card : equations) {
            list.add(new JSeparator(), "gaptop 6, gapbottom 2");
            list.add(card, "wmin 100");
            cards.add(card);
            texts.add(card.title());
            card.lines().forEach(line -> texts.add(line.explanation()));
            texts.add(card.equation().text());
        }
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        return scroll;
    }

    private JTextArea paragraph(String text, int style) {
        texts.add(text);
        JTextArea paragraph = Paragraphs.of(text, style);
        paragraph.setBorder(BorderFactory.createEmptyBorder(UIScale.scale(EDGE), UIScale.scale(SIDE), UIScale.scale(EDGE),
                UIScale.scale(SIDE)));
        return paragraph;
    }

    /** Every text the step shows now, in order (tests; the maps' own texts are the Karnaugh assistant's). */
    List<String> texts() {
        return List.copyOf(texts);
    }

    /** The equation cards the step shows, without a map (tests). */
    List<EquationCard> equationCards() {
        return List.copyOf(cards);
    }

    /** Whether the step shows the Karnaugh maps (tests). */
    boolean showsMaps() {
        return shown != null && shown.minimization().isPresent() && shown.mapFits();
    }
}
