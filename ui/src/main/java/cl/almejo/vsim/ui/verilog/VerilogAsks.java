package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysMessage;
import cl.almejo.vsim.ui.about.ClipboardTarget;
import cl.almejo.vsim.ui.app.FileDialogs;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.ModalDialogs;
import net.miginfocom.swing.MigLayout;

import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.awt.Dialog;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Everything the Verilog import asks the user through a window or a chooser; tests answer instead of showing
 * anything ({@link #swing()} is the real one).
 */
interface VerilogAsks {

    /** The Verilog files to read; empty when cancelled. */
    Optional<List<Path>> sources(Component parent, Path directory);

    /** The Yosys JSON to read; empty when cancelled. */
    Optional<Path> json(Component parent, Path directory);

    /** Which module to draw, {@code question} being the bundle key of the sentence; empty when cancelled. */
    Optional<String> module(Component parent, String question, List<String> modules, Optional<String> preselected);

    /** The errors Yosys gave the Verilog, and its whole output. */
    void errors(Component parent, List<YosysMessage> errors, String log);

    /**
     * Shows the import window over {@code parent} and returns when it is closed; {@code panelFor} builds its content
     * from what closes it.
     */
    void window(Component parent, Function<Runnable, VerilogImportPanel> panelFor);

    /** Lets the user edit the Yosys command in {@code panel}; whether they accepted. */
    boolean command(Component parent, YosysCommandPanel panel);

    void copy(String text);

    /** The real one. */
    static VerilogAsks swing() {
        return new VerilogAsks() {
            @Override
            public Optional<List<Path>> sources(Component parent, Path directory) {
                return FileDialogs.chooseOpenMany(parent, directory,
                        Messages.text(VerilogImportTexts.CHOOSE_SOURCES_TITLE),
                        new FileNameExtensionFilter(Messages.text(VerilogImportTexts.CHOOSE_SOURCES_FILTER), "v",
                                "sv"));
            }

            @Override
            public Optional<Path> json(Component parent, Path directory) {
                return FileDialogs.chooseOpen(parent, directory, Messages.text(VerilogImportTexts.CHOOSE_TITLE),
                        new FileNameExtensionFilter(Messages.text(VerilogImportTexts.CHOOSE_FILTER), "json"));
            }

            @Override
            public Optional<String> module(Component parent, String question, List<String> modules,
                                           Optional<String> preselected) {
                return pickModule(parent, question, modules, preselected);
            }

            @Override
            public void errors(Component parent, List<YosysMessage> errors, String log) {
                String close = Messages.text(VerilogImportTexts.ERRORS_CLOSE);
                JOptionPane.showOptionDialog(parent, new VerilogErrorsPanel(errors, log),
                        Messages.text(VerilogImportTexts.ERRORS_TITLE), JOptionPane.DEFAULT_OPTION,
                        JOptionPane.ERROR_MESSAGE, null, new Object[] {close}, close);
            }

            @Override
            public void window(Component parent, Function<Runnable, VerilogImportPanel> panelFor) {
                JDialog dialog = ModalDialogs.over(parent, Messages.text(VerilogImportTexts.WINDOW_TITLE),
                        Dialog.ModalityType.APPLICATION_MODAL, () -> { });
                Runnable close = dialog::dispose;
                ModalDialogs.closeOnEscape(dialog.getRootPane(), close);
                dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
                dialog.setContentPane(panelFor.apply(close));
                dialog.pack();
                dialog.setLocationRelativeTo(parent);
                dialog.setVisible(true);
            }

            @Override
            public boolean command(Component parent, YosysCommandPanel panel) {
                String save = Messages.text(VerilogImportTexts.COMMAND_SAVE);
                String cancel = Messages.text(VerilogImportTexts.WINDOW_CANCEL);
                return JOptionPane.showOptionDialog(parent, panel, Messages.text(VerilogImportTexts.COMMAND_TITLE),
                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null, new Object[] {save, cancel},
                        save) == 0;
            }

            @Override
            public void copy(String text) {
                ClipboardTarget.system().copy(text);
            }
        };
    }

    private static Optional<String> pickModule(Component parent, String question, List<String> modules,
                                               Optional<String> preselected) {
        JComboBox<String> choice = new JComboBox<>(modules.toArray(String[]::new));
        preselected.ifPresent(choice::setSelectedItem);
        JPanel content = new JPanel(new MigLayout("insets 0, wrap 1, gapy 8", "[grow, fill]"));
        content.add(new JLabel(Messages.text(question)));
        content.add(choice);
        if (question.equals(VerilogImportTexts.MODULE_QUESTION_SOURCES)) {
            StatusLabel note = new StatusLabel();
            note.say(StatusLabel.Tone.MUTED, Messages.text(VerilogImportTexts.MODULE_NOTE));
            content.add(note);
        }
        String choose = Messages.text(VerilogImportTexts.MODULE_IMPORT);
        String cancel = Messages.text(VerilogImportTexts.WINDOW_CANCEL);
        int answer = JOptionPane.showOptionDialog(parent, content, Messages.text(VerilogImportTexts.MODULE_TITLE),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE, null, new Object[] {choose, cancel},
                choose);
        return answer == 0 ? Optional.ofNullable((String) choice.getSelectedItem()) : Optional.empty();
    }
}
