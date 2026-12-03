package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysCommand;
import cl.almejo.vsim.core.io.verilog.YosysFailure;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.TextChanges;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.Insets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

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
    private final JTextArea hint = Prose.block(Messages.text(VerilogImportTexts.COMMAND_HINT));
    /** Counts the tests so a slow answer to an old text never replaces a newer one. */
    private int testNumber;

    /** For its own dialog («Cambiar…»): with the dialog's margin. */
    YosysCommandPanel(YosysProbe probe, String current, Executor worker, Executor eventThread) {
        this(probe, current, worker, eventThread, "dialog", Prose.width());
    }

    /**
     * For a page that has its own margin (Preferencias): none of its own, and the hint as wide as the page, like the
     * page's other paragraphs.
     */
    static YosysCommandPanel embedded(YosysProbe probe, String current, Executor worker, Executor eventThread) {
        return new YosysCommandPanel(probe, current, worker, eventThread, "0", "growx");
    }

    private YosysCommandPanel(YosysProbe probe, String current, Executor worker, Executor eventThread,
                              String insets, String hintWidth) {
        super(new MigLayout("insets " + insets + ", wrap 1, gapy related", "[grow, fill]"));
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
        hint.setMargin(new Insets(0, 0, 0, 0)); // flush with the field above it
        add(hint, hintWidth);
        JPanel testRow = new JPanel(new MigLayout("insets 0, gapx related"));
        testRow.add(test);
        testRow.add(result);
        add(testRow);
    }

    /** Texts of the panel's label, hint and button: what the preferences search looks at. */
    List<String> searchTexts() {
        return List.of(Messages.text(VerilogImportTexts.COMMAND_LABEL), Messages.text(VerilogImportTexts.COMMAND_HINT),
                test.getText());
    }

    /** Runs {@code listener} with the stripped text after every edit of the field. */
    void onEdited(Consumer<String> listener) {
        TextChanges.onChange(field, () -> listener.accept(text()));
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

    /** What a test found: the version line, or the sentence that says why not. */
    private sealed interface Tried {
        record Worked(String version) implements Tried {
        }

        record Failed(String why) implements Tried {
        }
    }

    /** Runs on the worker. */
    private Tried versionOf(Optional<String> typed) {
        Optional<YosysCommand> command = probe.commandOf(typed);
        if (command.isEmpty()) {
            return new Tried.Failed(Messages.text(VerilogImportTexts.YOSYS_MISSING));
        }
        try {
            return new Tried.Worked(probe.runOf(command.get()).version());
        } catch (YosysFailure failure) {
            return new Tried.Failed(YosysFailureTexts.why(failure.reason()));
        }
    }

    private void show(Tried tried) {
        switch (tried) {
            case Tried.Worked worked -> {
                result.say(StatusLabel.Tone.OK,
                        Messages.format(VerilogImportTexts.COMMAND_WORKS, shortVersion(worked.version())));
                result.setToolTipText(worked.version());
            }
            case Tried.Failed failed -> {
                result.say(StatusLabel.Tone.PROBLEM, Messages.format(VerilogImportTexts.COMMAND_FAILS, failed.why()));
                result.setToolTipText(null);
            }
        }
    }

    /**
     * {@code Yosys 0.71} out of {@code Yosys 0.71 (git sha1 …, Clang …)}: the build details can be wider than the page,
     * so they stay in the line's tooltip.
     */
    static String shortVersion(String version) {
        int details = version.indexOf(" (");
        return details < 0 ? version : version.substring(0, details);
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

    JTextArea hint() {
        return hint;
    }

    StatusLabel resultLine() {
        return result;
    }
}
