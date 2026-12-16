package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysMessage;
import cl.almejo.vsim.ui.about.ClipboardTarget;
import cl.almejo.vsim.ui.app.FileDialogs;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;
import cl.almejo.vsim.ui.panels.ModalDialogs;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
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
                inform(parent, Messages.text(VerilogImportTexts.ERRORS_TITLE), new VerilogErrorsPanel(errors, log),
                        Messages.text(VerilogImportTexts.ERRORS_CLOSE));
            }

            @Override
            public void window(Component parent, Function<Runnable, VerilogImportPanel> panelFor) {
                JDialog dialog = fixedDialog(parent, Messages.text(VerilogImportTexts.WINDOW_TITLE));
                Runnable close = dialog::dispose;
                ModalDialogs.closeOnEscape(dialog.getRootPane(), close);
                dialog.setContentPane(panelFor.apply(close));
                dialog.pack();
                DialogButtons.fitToScreen(dialog);
                dialog.setLocationRelativeTo(parent);
                dialog.setVisible(true);
            }

            @Override
            public boolean command(Component parent, YosysCommandPanel panel) {
                return ask(parent, Messages.text(VerilogImportTexts.COMMAND_TITLE), panel,
                        Messages.text(VerilogImportTexts.COMMAND_SAVE));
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
        JPanel content = new JPanel(new MigLayout("insets dialog, wrap 1, gapy related", "[grow, fill]"));
        content.add(new JLabel(Messages.text(question)));
        content.add(choice);
        if (question.equals(VerilogImportTexts.MODULE_QUESTION_SOURCES)) {
            StatusLabel note = new StatusLabel();
            note.say(StatusLabel.Tone.MUTED, Messages.text(VerilogImportTexts.MODULE_NOTE));
            content.add(note);
        }
        boolean chosen = ask(parent, Messages.text(VerilogImportTexts.MODULE_TITLE), content,
                Messages.text(VerilogImportTexts.MODULE_IMPORT));
        return chosen ? Optional.ofNullable((String) choice.getSelectedItem()) : Optional.empty();
    }

    /**
     * A modal dialog that closes for good and keeps the size it is packed to: its paragraphs have a fixed width, so a
     * bigger window would only add empty space (on a small screen it is shrunk to fit and scrolls).
     */
    private static JDialog fixedDialog(Component parent, String title) {
        JDialog dialog = ModalDialogs.over(parent, title, Dialog.ModalityType.APPLICATION_MODAL, () -> { });
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        return dialog;
    }

    /**
     * A modal dialog with {@code content}, the action button {@code actionText} and «Cancelar»; whether the action was
     * taken.
     */
    private static boolean ask(Component parent, String title, JComponent content, String actionText) {
        JDialog dialog = fixedDialog(parent, title);
        JButton action = new JButton(actionText);
        JButton cancel = new JButton(Messages.text(VerilogImportTexts.WINDOW_CANCEL));
        boolean[] taken = {false};
        action.addActionListener(click -> {
            taken[0] = true;
            dialog.dispose();
        });
        cancel.addActionListener(click -> dialog.dispose());
        ModalDialogs.closeOnEscape(dialog.getRootPane(), dialog::dispose);
        DialogButtons.assemble(dialog, content, action, cancel);
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
        return taken[0];
    }

    /** A modal dialog with {@code content} and one button, {@code closeText}, that closes it. */
    private static void inform(Component parent, String title, JComponent content, String closeText) {
        JDialog dialog = fixedDialog(parent, title);
        JButton close = new JButton(closeText);
        close.addActionListener(click -> dialog.dispose());
        ModalDialogs.closeOnEscape(dialog.getRootPane(), dialog::dispose);
        dialog.getContentPane().setLayout(new BorderLayout());
        dialog.getContentPane().add(DialogButtons.scrolling(content), BorderLayout.CENTER);
        dialog.getContentPane().add(DialogButtons.row(close), BorderLayout.SOUTH);
        dialog.getRootPane().setDefaultButton(close);
        dialog.pack();
        DialogButtons.fitToScreen(dialog);
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
}
