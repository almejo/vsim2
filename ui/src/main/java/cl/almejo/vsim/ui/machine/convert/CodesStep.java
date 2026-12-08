package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.machine.convert.ConversionCost;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import cl.almejo.vsim.ui.machine.MachineDiagramViewer;
import cl.almejo.vsim.ui.paint.ColorScheme;
import net.miginfocom.swing.MigLayout;

import javax.swing.ButtonGroup;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Step 2 «Código de estados»: one card per code (binario, Gray, un flip-flop por estado) with the states' codes and
 * what the circuit costs, the cheapest marked, a code that cannot be built disabled with its reason; under them the
 * diagram and why the chosen code works as it does.
 */
final class CodesStep extends JPanel {

    private final ConversionAssistantModel model;
    private final Map<StateEncoding, JToggleButton> cards = new EnumMap<>(StateEncoding.class);
    private final Map<StateEncoding, String> codes = new EnumMap<>(StateEncoding.class);
    private final JTextArea why = Paragraphs.of("");

    CodesStep(ConversionAssistantModel model, Supplier<ColorScheme> scheme) {
        super(new MigLayout("insets 12, fill, wrap 1", "[grow, fill]", "[][][grow, fill]"));
        this.model = model;
        add(Paragraphs.of(Messages.text("machine.convert.codes.help")), Paragraphs.WRAP);
        JPanel row = new JPanel(new MigLayout("insets 0, fillx", "[grow, fill, sg card][grow, fill, sg card]"
                + "[grow, fill, sg card]"));
        ButtonGroup group = new ButtonGroup();
        for (StateEncoding encoding : StateEncoding.values()) {
            codes.put(encoding, ConversionTexts.codes(MachineConversion.codes(model.machine(), encoding),
                    model.machine()));
            JToggleButton card = new JToggleButton();
            card.setHorizontalAlignment(SwingConstants.LEFT);
            card.setVerticalAlignment(SwingConstants.TOP);
            card.addActionListener(event -> model.chooseEncoding(encoding));
            group.add(card);
            cards.put(encoding, card);
            row.add(card, Paragraphs.WRAP);
        }
        add(row);
        JPanel below = new JPanel(new MigLayout("insets 0, fill", "[grow, fill][360!, fill]", "[grow, fill]"));
        below.add(new MachineDiagramViewer(scheme, model.machine()));
        below.add(why, "aligny top, " + Paragraphs.WRAP);
        add(below);
        refresh();
    }

    void refresh() {
        Optional<Map<StateEncoding, ConversionCost>> costs = model.preview()
                .map(ConversionAssistantModel.Preview::costs);
        Optional<StateEncoding> cheapest = costs.map(ConversionTexts::cheapest);
        for (StateEncoding encoding : StateEncoding.values()) {
            JToggleButton card = cards.get(encoding);
            Optional<ConversionCost> cost = costs.map(all -> all.get(encoding));
            String costText = cost.map(ConversionTexts::cost).orElseGet(() -> Messages.text(
                    "machine.convert.working"));
            boolean best = cheapest.filter(encoding::equals).isPresent();
            card.setText(html(ConversionTexts.encodingName(encoding), best, codes.get(encoding), costText));
            boolean available = cost.map(ConversionCost::available).orElse(true);
            card.setEnabled(available);
            card.setToolTipText(available ? null : costText);
            card.setSelected(model.options().encoding() == encoding);
        }
        why.setText(ConversionTexts.encodingWhy(model.options().encoding(), model.machine()));
    }

    private static String html(String name, boolean best, String codes, String cost) {
        String mark = best ? " — " + escaped(Messages.text("machine.convert.encoding.cheapest")) : "";
        return "<html><b>" + escaped(name) + "</b>" + mark + "<br>" + escaped(codes) + "<br>" + escaped(cost)
                + "</html>";
    }

    private static String escaped(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** The card of {@code encoding} (tests). */
    JToggleButton card(StateEncoding encoding) {
        return cards.get(encoding);
    }

    String whyText() {
        return why.getText();
    }
}
