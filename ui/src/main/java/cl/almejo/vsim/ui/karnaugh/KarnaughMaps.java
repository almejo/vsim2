package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.GateCost;
import cl.almejo.vsim.core.logic.GroupExplanation;
import cl.almejo.vsim.core.logic.KarnaughLayout;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The Karnaugh map of one equation of another assistant («Convertir a circuito», step 4), read-only; with 5 variables,
 * two 4×4 maps side by side, one for each value of the first variable («Q2 = 0», «Q2 = 1»), the textbook layout, where
 * a group that does not depend on it is on both maps, in the same colour and lit together. The equation's own terms
 * are drawn as groups in the palette colour of their index (no colours shared between equations), linked to the
 * rest of the card through a {@link HoverState} — hovering a group explains it, a click pins it, and whatever sets the
 * hover's group (a term, a line) lights the group here. {@link #why()} is the algebra of the explained group, like
 * «¿Por qué?» in the Karnaugh assistant.
 */
public final class KarnaughMaps extends JPanel {

    private final KarnaughModel model = new KarnaughModel();
    private final HoverState hover;
    private final List<KarnaughMapView> views = new ArrayList<>();
    private final List<String> titles = new ArrayList<>();

    /**
     * The map of output {@code output} of {@code minimization} (2..{@link KarnaughLayout#MAXIMUM_SPLIT_INPUTS}
     * inputs), sharing {@code hover} with the card; {@code animations} is Preferencias ▸ «Animaciones», asked by the
     * maps.
     */
    public KarnaughMaps(Minimization minimization, int output, HoverState hover, BooleanSupplier animations) {
        super(new MigLayout("insets 0, gap 16"));
        setOpaque(false);
        this.hover = hover;
        model.setOptions(model.options().withForm(minimization.form()).withShareTerms(false));
        model.show(oneOutput(minimization, output));
        if (model.inputCount() <= KarnaughLayout.MAXIMUM_INPUTS) {
            KarnaughMapView view = new KarnaughMapView(model, hover, 0, true, animations);
            views.add(view);
            add(view);
        } else {
            for (int half = 0; half <= 1; half++) {
                String title = Messages.format("karnaugh.maps.half", model.inputNames().getFirst(), half);
                KarnaughMapView view = new KarnaughMapView(model, hover, 0, true, animations, half);
                JLabel label = new JLabel(title);
                label.setFont(label.getFont().deriveFont(Font.BOLD));
                JPanel column = new JPanel(new MigLayout("insets 0, wrap 1", "[center]"));
                column.setOpaque(false);
                column.add(label);
                column.add(view);
                titles.add(title);
                views.add(view);
                add(column);
            }
        }
        hover.addListener(() -> views.forEach(KarnaughMapView::repaint));
    }

    /** Output {@code output} of {@code minimization} alone, with its terms as they are. */
    private static Minimization oneOutput(Minimization minimization, int output) {
        TruthTableSpec spec = minimization.spec();
        TruthTableSpec single = new TruthTableSpec(spec.title(), spec.inputNames(),
                List.of(spec.outputNames().get(output)), List.of(spec.outputs().get(output)));
        return new Minimization(single, minimization.form(), List.of(new Minimization.OutputExpression(0,
                minimization.outputs().get(output).terms())));
    }

    /** «3 AND, 2 OR, 1 NOT (6 compuertas)» for counts by gate key ({@code and2}, {@code not}). */
    public static String costText(GateCost cost) {
        return CostLine.text(cost.gatesByType());
    }

    public HoverState hover() {
        return hover;
    }

    /** How many maps there are. */
    public int mapCount() {
        return views.size();
    }

    /** The titles over the maps; none for a single map. */
    public List<String> titles() {
        return List.copyOf(titles);
    }

    /** The group drawn stronger (the one explained), or -1 for none. */
    public int explainedGroup() {
        List<Term> terms = terms();
        return hover.group() >= 0 && hover.group() < terms.size() ? hover.group() : -1;
    }

    /** The lines of «¿Por qué?» for the explained group; empty when none is. */
    public List<String> why() {
        int group = explainedGroup();
        if (group < 0) {
            return List.of();
        }
        Minimization minimization = model.minimization();
        TruthTableSpec spec = minimization.spec();
        return KarnaughTexts.algebra(GroupExplanation.of(terms().get(group), spec, minimization.form(), 0),
                spec.inputNames());
    }

    private List<Term> terms() {
        return model.minimization().outputs().getFirst().terms();
    }

    KarnaughMapView view(int index) {
        return views.get(index);
    }
}
