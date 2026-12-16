package cl.almejo.vsim.ui.importreport;

import cl.almejo.vsim.ui.app.FileProblemDialog;
import cl.almejo.vsim.ui.app.SwingFileProblemDialog;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.panels.DialogButtons;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Window;

/**
 * The real dialogs: the file problem as everywhere else, a report that sizes to its content, scrolls and resizes, a
 * small progress window.
 */
public final class SwingImportDialogs implements ImportDialogs {

    private static final Dimension MINIMUM_REPORT_SIZE = new Dimension(360, 160);

    private final FileProblemDialog problemDialog = new SwingFileProblemDialog();
    private final String progressTextKey;

    /** {@code progressTextKey} is the bundle key of the line the progress window shows (it names the format). */
    public SwingImportDialogs(String progressTextKey) {
        this.progressTextKey = progressTextKey;
    }

    @Override
    public void problem(Component parent, String title, String message, String details) {
        problemDialog.show(parent, title, message, details);
    }

    @Override
    public void report(Component parent, String title, String summary, ImportReport report, ReportHost host) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(true);
        JButton close = new JButton(Messages.text(ImportReportTexts.CLOSE));
        close.addActionListener(action -> dialog.dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(0, 12, 10, 12));
        buttons.add(close);
        dialog.add(new ImportReportPanel(summary, report, host), BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        dialog.getRootPane().setDefaultButton(close);
        ModalDialogs.closeOnEscape(dialog.getRootPane(), dialog::dispose);
        dialog.setMinimumSize(MINIMUM_REPORT_SIZE);
        dialog.pack(); // the size of what it says, not a remembered or fixed one
        DialogButtons.fitToScreen(dialog);
        dialog.setLocationRelativeTo(owner);
        DialogButtons.fitToScreen(dialog); // centred on its owner it can reach past the screen's edge
        dialog.setVisible(true);
    }

    @Override
    public void notice(EditorView view, String text) {
        view.showNotice(text);
    }

    @Override
    public ImportJob.Progress progress(Component parent) {
        return progress(parent, Messages.text(progressTextKey));
    }

    @Override
    public ImportJob.Progress progress(Component parent, String text) {
        return new ImportJob.Progress() {
            private JDialog dialog;
            private JPanel lines;

            @Override
            public void show(Runnable cancel) {
                dialog = new JDialog(SwingUtilities.getWindowAncestor(parent),
                        Messages.text(ImportReportTexts.PROGRESS_TITLE));
                dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
                JProgressBar bar = new JProgressBar();
                bar.setIndeterminate(true);
                JButton cancelButton = new JButton(Messages.text(ImportReportTexts.PROGRESS_CANCEL));
                cancelButton.addActionListener(action -> cancel.run());
                JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
                buttons.add(cancelButton);
                lines = new JPanel(new GridLayout(0, 1, 0, 4));
                lines.add(new JLabel(text));
                JPanel content = new JPanel(new BorderLayout(0, 10));
                content.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
                content.add(lines, BorderLayout.NORTH);
                content.add(bar, BorderLayout.CENTER);
                content.add(buttons, BorderLayout.SOUTH);
                dialog.setContentPane(content);
                ModalDialogs.closeOnEscape(dialog.getRootPane(), cancel);
                dialog.pack();
                dialog.setLocationRelativeTo(parent);
                dialog.setVisible(true); // not modal: the editor stays responsive and the import goes on
            }

            @Override
            public void note(String line) {
                if (dialog != null) {
                    lines.add(new JLabel(line));
                    dialog.pack();
                }
            }

            @Override
            public void hide() {
                if (dialog != null) {
                    dialog.dispose();
                    dialog = null;
                }
            }
        };
    }
}
