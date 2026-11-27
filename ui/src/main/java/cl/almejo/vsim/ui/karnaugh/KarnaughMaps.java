package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.GateCost;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.TruthTableSpec;

import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Step 3 «Grupos» of the Karnaugh assistant for another assistant's table («Convertir a circuito», step 4): the map of
 * each column with its minimal groups explained, the legend and «¿Por qué?», read-only (no table to edit, no
 * practice). The assistant's model takes at most {@link KarnaughModel#MAXIMUM_OUTPUTS} outputs, so a wider table is
 * shown in tabs of that many columns.
 */
public final class KarnaughMaps {

    private KarnaughMaps() {
    }

    /**
     * The groups of {@code spec} (2..4 inputs) minimized in {@code form}; {@code animations} is Preferencias ▸
     * «Animaciones», asked by the maps.
     */
    public static JComponent of(TruthTableSpec spec, Minimization.Form form, BooleanSupplier animations) {
        List<TruthTableSpec> parts = parts(spec);
        if (parts.size() == 1) {
            return groups(parts.getFirst(), form, animations);
        }
        JTabbedPane tabs = new JTabbedPane();
        for (TruthTableSpec part : parts) {
            tabs.addTab(String.join(", ", part.outputNames()), groups(part, form, animations));
        }
        return tabs;
    }

    /** «3 AND, 2 OR, 1 NOT (6 compuertas)» for counts by gate key ({@code and2}, {@code not}). */
    public static String costText(GateCost cost) {
        return CostLine.text(cost.gatesByType());
    }

    /** {@code spec}'s columns in groups of at most {@link KarnaughModel#MAXIMUM_OUTPUTS}. */
    static List<TruthTableSpec> parts(TruthTableSpec spec) {
        List<TruthTableSpec> parts = new ArrayList<>();
        int count = spec.outputCount();
        for (int first = 0; first < count; first += KarnaughModel.MAXIMUM_OUTPUTS) {
            int end = Math.min(count, first + KarnaughModel.MAXIMUM_OUTPUTS);
            parts.add(new TruthTableSpec(spec.title(), spec.inputNames(), spec.outputNames().subList(first, end),
                    spec.outputs().subList(first, end)));
        }
        return parts;
    }

    private static GroupsPanel groups(TruthTableSpec part, Minimization.Form form, BooleanSupplier animations) {
        KarnaughModel model = new KarnaughModel();
        model.setOptions(model.options().withForm(form));
        model.load(part);
        GroupsPanel panel = new GroupsPanel(model, new HoverState(), animations);
        panel.refresh();
        return panel;
    }
}
