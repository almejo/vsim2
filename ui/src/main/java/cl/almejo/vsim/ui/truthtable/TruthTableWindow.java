package cl.almejo.vsim.ui.truthtable;

import cl.almejo.vsim.core.truthtable.TruthTable;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.panels.WindowEvents;
import cl.almejo.vsim.ui.window.EditorView;

import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.Dimension;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The non-modal «Tabla de verdad — …» window (spec §5.1) around its {@link TruthTablePanel}: it sizes itself to the
 * first table and grows when a button or the hint arrives. Never created in tests: the feature talks to
 * {@link TruthTableDisplay}.
 */
final class TruthTableWindow extends JDialog implements TruthTableDisplay {

    private final EditorView view;
    private final TruthTablePanel content;
    private boolean closing;
    private boolean packed;

    private TruthTableWindow(EditorView view, String title, Controls controls) {
        super(SwingUtilities.getWindowAncestor(view), title, ModalityType.MODELESS);
        this.view = view;
        this.content = new TruthTablePanel(controls, this::exportTable, this::dispose);
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setContentPane(content);
        getRootPane().setDefaultButton(content.closeButton());
        ModalDialogs.closeOnEscape(getRootPane(), this::dispose);
        addWindowListener(WindowEvents.onClosed(() -> closedOnce(controls)));
    }

    private void closedOnce(Controls controls) {
        if (!closing) {
            closing = true;
            controls.closed();
        }
    }

    /** The {@link TruthTableDisplay.Factory} of the application. */
    static TruthTableDisplay open(EditorView view, String title, Controls controls) {
        TruthTableWindow window = new TruthTableWindow(view, title, controls);
        window.pack();
        window.setLocationRelativeTo(view);
        window.setVisible(true);
        return window;
    }

    @Override
    public void showProgress(int percent) {
        content.showProgress(percent);
    }

    @Override
    public void showTable(TruthTable table) {
        content.showTable(table);
        if (!packed) {
            packed = true; // the first table sizes the window; «Recalcular» keeps what the user chose
            pack();
        }
    }

    @Override
    public void showMessage(String message) {
        content.showMessage(message);
    }

    @Override
    public void showCurrentRow(OptionalInt row) {
        content.showCurrentRow(row);
    }

    @Override
    public void allowTryingRows(boolean allowed) {
        content.allowTryingRows(allowed);
        growToFit();
    }

    @Override
    public void offerWizard(Optional<String> refusal) {
        content.offerWizard(refusal);
        growToFit(); // the button arrives after the table sized the window: without this it is cut off
    }

    /** Widens or heightens the window up to what its content asks for; never shrinks a size the user chose. */
    private void growToFit() {
        if (!packed) {
            return; // the first table packs the window anyway
        }
        Dimension preferred = getPreferredSize();
        Dimension size = getSize();
        if (preferred.width > size.width || preferred.height > size.height) {
            setSize(Math.max(preferred.width, size.width), Math.max(preferred.height, size.height));
        }
    }

    @Override
    public void close() {
        closing = true;
        dispose();
    }

    private void exportTable() {
        Path directory = view.openDocument().startDirectory(Optional.empty());
        TruthTableExport.choose(this, directory, view.openDocument().displayName()).ifPresent(this::writeExport);
    }

    private void writeExport(Path target) {
        try {
            TruthTableExport.write(target, content.shown());
        } catch (IOException exception) {
            JOptionPane.showMessageDialog(this, Messages.format("truthTable.exportFailed", target.getFileName(),
                    exception.getMessage()), getTitle(), JOptionPane.ERROR_MESSAGE);
        }
    }
}
