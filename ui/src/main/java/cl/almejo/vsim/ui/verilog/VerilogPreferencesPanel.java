package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.ProcessLauncher;
import cl.almejo.vsim.core.io.verilog.YosysCommand;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.DaemonThreads;
import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * The «Verilog» page of Preferencias: the command that runs Yosys (the same panel as «Cambiar…» in the import window,
 * with «Probar») and the level the import draws at by default. Changes are saved as they are typed or chosen, like the
 * rest of the dialog; the import window notices a new command because the extension watches the preference.
 */
public final class VerilogPreferencesPanel extends JPanel {

    private static final String PROBE_THREAD = "yosys-preferences-test";
    /** One thread for every opening of Preferencias (it starts at the first «Probar»), not one per opening. */
    private static final Executor PROBE_WORKER = DaemonThreads.single(PROBE_THREAD);

    private final VerilogLevelRow levelRow;
    private final YosysCommandPanel commandPanel;

    /** With the system's Yosys: real processes, the real PATH and a thread of its own for «Probar». */
    public VerilogPreferencesPanel(AppPreferences preferences) {
        this(preferences, PROBE_WORKER);
    }

    private VerilogPreferencesPanel(AppPreferences preferences, Executor worker) {
        this(preferences, new YosysProbe(YosysCommand.systemPath(), ProcessLauncher.system(), worker,
                SwingUtilities::invokeLater), worker, SwingUtilities::invokeLater);
    }

    VerilogPreferencesPanel(AppPreferences preferences, YosysProbe probe, Executor worker, Executor eventThread) {
        super(new MigLayout("insets dialog, wrap 1, gapy unrelated", "[grow, fill]"));
        levelRow = new VerilogLevelRow(preferences, level -> { });
        commandPanel = YosysCommandPanel.embedded(probe, preferences.yosysCommand().orElse(""), worker, eventThread);
        commandPanel.onEdited(preferences::setYosysCommand);
        add(Prose.block(Messages.text(VerilogImportTexts.PREFERENCES_INTRO)), "growx");
        add(new JSeparator());
        add(levelRow);
        add(new JSeparator());
        add(commandPanel);
    }

    /** The texts of the page's intro, labels, buttons and hint: what the preferences search looks at. */
    public List<String> searchTexts() {
        List<String> texts = new ArrayList<>(List.of(Messages.text(VerilogImportTexts.PREFERENCES_INTRO)));
        texts.addAll(levelRow.searchTexts());
        texts.addAll(commandPanel.searchTexts());
        return texts;
    }

    VerilogLevelRow levelRow() {
        return levelRow;
    }

    YosysCommandPanel commandPanel() {
        return commandPanel;
    }
}
