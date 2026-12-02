package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysCommand;
import cl.almejo.vsim.core.io.verilog.YosysFailure;
import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.util.Optional;
import java.util.concurrent.Executor;

/**
 * «Cambiar…» in the import window: the command that runs Yosys, with «Probar» (runs {@code -V} off the event thread
 * and says the version or why it did not work). Empty means VSim looks for {@code yosys}, then {@code yowasp-yosys}.
 */
final class YosysCommandPanel extends JPanel {

    static final String FIELD_NAME = "verilog.command";
    static final String TEST_NAME = "verilog.command.test";
    static final String RESULT_NAME = "verilog.command.result";

    private static final int FIELD_COLUMNS = 36;

    private final YosysProbe probe;
    private final Executor worker;
    private final Executor eventThread;
    private final JTextField field = new JTextField(FIELD_COLUMNS);
    private final JButton test = new JButton(Messages.text(VerilogImportTexts.COMMAND_TEST));
    private final StatusLabel result = new StatusLabel();
    /** Counts the tests so a slow answer to an old text never replaces a newer one. */
    private int testNumber;

    YosysCommandPanel(YosysProbe probe, String current, Executor worker, Executor eventThread) {
        super(new MigLayout("insets 8, wrap 1, gapy 6", "[grow, fill]"));
        this.probe = probe;
        this.worker = worker;
        this.eventThread = eventThread;
        field.setName(FIELD_NAME);
        field.setText(current);
        test.setName(TEST_NAME);
        test.addActionListener(action -> runTest());
        result.setName(RESULT_NAME);
        add(new JLabel(Messages.text(VerilogImportTexts.COMMAND_LABEL)));
        add(field);
        JTextArea hint = new JTextArea(Messages.text(VerilogImportTexts.COMMAND_HINT));
        hint.setEditable(false);
        hint.setLineWrap(true);
        hint.setWrapStyleWord(true);
        hint.setOpaque(false);
        add(hint, "w 380!");
        JPanel testRow = new JPanel(new MigLayout("insets 0, gapx 8"));
        testRow.add(test);
        testRow.add(result);
        add(testRow);
    }

    private void runTest() {
        int number = ++testNumber;
        Optional<String> typed = text().isEmpty() ? Optional.empty() : Optional.of(text());
        result.say(StatusLabel.Tone.MUTED, Messages.text(VerilogImportTexts.COMMAND_TESTING));
        worker.execute(() -> tryOnTheWorker(number, typed));
    }

    /** Runs on the worker; the answer goes back to the event thread, where only the newest test is shown. */
    private void tryOnTheWorker(int number, Optional<String> typed) {
        Tried found = versionOf(typed);
        eventThread.execute(() -> showIfNewest(number, found));
    }

    private void showIfNewest(int number, Tried found) {
        if (number == testNumber) {
            show(found);
        }
    }

    /** What a test found: the version line when it {@code worked}, else why not. */
    private record Tried(boolean worked, String text) {
    }

    /** Runs on the worker. */
    private Tried versionOf(Optional<String> typed) {
        Optional<YosysCommand> command = probe.commandOf(typed);
        if (command.isEmpty()) {
            return new Tried(false, Messages.text(VerilogImportTexts.YOSYS_MISSING));
        }
        try {
            return new Tried(true, probe.runOf(command.get()).version());
        } catch (YosysFailure failure) {
            return new Tried(false, failure.getMessage());
        }
    }

    private void show(Tried tried) {
        if (tried.worked()) {
            result.say(StatusLabel.Tone.OK, Messages.format(VerilogImportTexts.COMMAND_WORKS, tried.text()));
        } else {
            result.say(StatusLabel.Tone.PROBLEM, Messages.format(VerilogImportTexts.COMMAND_FAILS, tried.text()));
        }
    }

    /** What is typed, stripped; empty to look in the PATH. */
    String text() {
        return field.getText().strip();
    }

    JTextField field() {
        return field;
    }

    JButton testButton() {
        return test;
    }

    StatusLabel resultLine() {
        return result;
    }
}
