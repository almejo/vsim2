package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import cl.almejo.vsim.ui.machine.MachineDiagramViewer;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.panels.VerticalScrollPanel;
import cl.almejo.vsim.ui.theme.ReadableColors;
import net.miginfocom.swing.MigLayout;

import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Step 1 «Diagrama»: the machine to convert, what it has (inputs, outputs and their kind, the clock's edge, RST), why
 * converting is three questions, and its warnings, which never block.
 */
final class DiagramStep extends JPanel {

    private final List<String> texts = new ArrayList<>();

    DiagramStep(StateMachine machine, Supplier<ColorScheme> scheme) {
        super(new MigLayout("insets 12, fill", "[grow, fill][360!, fill]", "[grow, fill]"));
        JPanel side = new JPanel(new MigLayout("insets 0, fill, wrap 1", "[grow, fill]"));
        add(Messages.text("machine.convert.diagram.help"), side, Font.PLAIN);
        ConversionTexts.machineSummary(machine).forEach(line -> add(line, side, Font.BOLD));
        add(Messages.text("machine.convert.diagram.why"), side, Font.PLAIN);
        List<String> warnings = ConversionTexts.warnings(machine, MachineChecks.check(machine));
        if (!warnings.isEmpty()) {
            add(Messages.text("machine.convert.diagram.warnings"), side, Font.BOLD);
            // a machine can have dozens of warnings: they are a list by nature and scroll in their own area
            VerticalScrollPanel list = new VerticalScrollPanel(new MigLayout("insets 0, fillx, wrap 1", "[grow, fill]"),
                    false);
            warnings.forEach(warning -> list.add(Paragraphs.colored(warning, ReadableColors::warningText),
                    Paragraphs.WRAP));
            JScrollPane scroll = list.inScrollPane();
            side.add(scroll, "grow, push, hmin 60, " + Paragraphs.WRAP);
            texts.addAll(warnings);
        }
        add(new MachineDiagramViewer(scheme, machine));
        add(side, "aligny top");
    }

    private void add(String text, JPanel side, int style) {
        texts.add(text);
        side.add(Paragraphs.of(text, style), Paragraphs.WRAP + ", gaptop 4");
    }

    /** Every text the step shows, in order (tests). */
    List<String> texts() {
        return List.copyOf(texts);
    }
}
