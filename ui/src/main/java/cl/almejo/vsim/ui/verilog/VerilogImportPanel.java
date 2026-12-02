package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JRootPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Window;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The content of the «Importar Verilog» window (spec 2026-12-01 §2): says what the import does, lets the user choose
 * how to draw ({@code level}, remembered), and offers the two ways in: Verilog files that Yosys reads (enabled only
 * once Yosys answers) and a JSON the user already made. The Yosys line below the first button says which Yosys it
 * found, or in red that it found none, with how to install it and a way to change the command. A folded help holds the
 * commands that make the JSON by hand. A file chosen closes the window and hands a {@link Request} on.
 */
final class VerilogImportPanel extends JPanel {


    /** Which way in the user took. */
    enum Kind {
        /** Verilog files for Yosys to read. */
        SOURCES,
        /** A JSON Yosys already wrote. */
        JSON
    }

    /** What the user chose: the way in, how to draw it and the files. */
    record Request(Kind kind, VerilogLevel level, List<Path> files) {
    }

    /** What the window asks of the outside: choosers, the command editor and the clipboard. */
    interface Actions {
        Optional<List<Path>> chooseSources(Component parent);

        Optional<Path> chooseJson(Component parent);

        /** Lets the user edit the Yosys command; runs {@code afterwards} when it changed. */
        void changeYosys(Component parent, Runnable afterwards);

        void copy(String text);
    }

    static final String SOURCES_NAME = "verilog.sources";
    static final String JSON_NAME = "verilog.json";
    static final String BLOCKS_NAME = "verilog.blocks";
    static final String GATES_NAME = "verilog.gates";
    static final String STATUS_NAME = "verilog.status";
    static final String INSTALL_NAME = "verilog.install";
    static final String CHANGE_NAME = "verilog.change";
    static final String FOLD_NAME = "verilog.fold";
    static final String CANCEL_NAME = "verilog.cancel";

    /** Unscaled pixels at 100 %: the window's margin and the gap between its blocks. */
    private static final int MARGIN = 16;
    private static final int BLOCK_GAP = 12;
    private static final int LINK_GAP = 4;
    private static final String FOLD_CLOSED = "▸ ";
    private static final String FOLD_OPEN = "▾ ";
    private static final String SEPARATOR = "·";

    private final AppPreferences preferences;
    private final YosysProbe probe;
    private final Actions actions;
    private final Consumer<Request> start;
    private final Runnable close;
    private final JRadioButton blocks = new JRadioButton(Messages.text(VerilogImportTexts.WINDOW_BLOCKS));
    private final JRadioButton gates = new JRadioButton(Messages.text(VerilogImportTexts.WINDOW_GATES));
    private final JButton sources = new JButton(Messages.text(VerilogImportTexts.WINDOW_SOURCES));
    private final JButton json = new JButton(Messages.text(VerilogImportTexts.WINDOW_JSON));
    private final StatusLabel status = new StatusLabel();
    private final JButton install = new LinkButton(Messages.text(VerilogImportTexts.YOSYS_INSTALL), INSTALL_NAME);
    private final JButton change = new LinkButton(Messages.text(VerilogImportTexts.YOSYS_CHANGE), CHANGE_NAME);
    private final JLabel firstSeparator = new JLabel(SEPARATOR);
    private final JLabel secondSeparator = new JLabel(SEPARATOR);
    private final JTextArea installText = Prose.block(Messages.text(VerilogImportTexts.YOSYS_INSTALL_TEXT));
    private final JButton fold = new LinkButton(foldText(false), FOLD_NAME);
    private final VerilogHelpPanel help;
    private final JButton cancel = new JButton(Messages.text(VerilogImportTexts.WINDOW_CANCEL));

    VerilogImportPanel(AppPreferences preferences, YosysProbe probe, Actions actions, Consumer<Request> start,
                       Runnable close) {
        super(new BorderLayout());
        this.preferences = preferences;
        this.probe = probe;
        this.actions = actions;
        this.start = start;
        this.close = close;
        this.help = new VerilogHelpPanel(actions::copy, preferences.verilogLevel());
        JPanel form = new JPanel(new MigLayout("insets " + UIScale.scale(MARGIN) + ", wrap 1, gapy "
                + UIScale.scale(BLOCK_GAP) + ", hidemode 3", "[grow]"));
        form.add(Prose.block(Messages.text(VerilogImportTexts.WINDOW_INTRO)), Prose.width());
        form.add(levelRow());
        form.add(sourcesBlock());
        form.add(jsonBlock());
        form.add(foldBlock());
        add(DialogButtons.scrolling(form), BorderLayout.CENTER);
        add(cancelRow(), BorderLayout.SOUTH);
        addHierarchyListener(change -> markPrimaryButton());
        recheck();
    }

    private JPanel levelRow() {
        JPanel row = new JPanel(new MigLayout("insets 0, gapx 12"));
        row.add(new JLabel(Messages.text(VerilogImportTexts.WINDOW_LEVEL)));
        ButtonGroup group = new ButtonGroup();
        group.add(blocks);
        group.add(gates);
        blocks.setName(BLOCKS_NAME);
        gates.setName(GATES_NAME);
        VerilogLevel level = preferences.verilogLevel();
        blocks.setSelected(level == VerilogLevel.BLOCKS);
        gates.setSelected(level == VerilogLevel.BASIC_GATES);
        blocks.addActionListener(action -> chooseLevel(VerilogLevel.BLOCKS));
        gates.addActionListener(action -> chooseLevel(VerilogLevel.BASIC_GATES));
        row.add(blocks);
        row.add(gates);
        return row;
    }

    private void chooseLevel(VerilogLevel level) {
        preferences.setVerilogLevel(level);
        help.showLevel(level);
        repack();
    }

    private JPanel sourcesBlock() {
        JPanel block = new JPanel(new MigLayout("insets 0, wrap 1, gapy " + UIScale.scale(LINK_GAP)
                + ", hidemode 3", "[grow]"));
        sources.setName(SOURCES_NAME);
        sources.addActionListener(action -> actions.chooseSources(this).ifPresent(
                files -> begin(new Request(Kind.SOURCES, preferences.verilogLevel(), files))));
        block.add(sources, "align left");
        status.setName(STATUS_NAME);
        JPanel line = new JPanel(new MigLayout("insets 0, gapx " + UIScale.scale(LINK_GAP) + ", hidemode 3"));
        line.add(status);
        line.add(firstSeparator);
        line.add(install);
        line.add(secondSeparator);
        line.add(change);
        change.addActionListener(action -> actions.changeYosys(this, this::recheck));
        install.addActionListener(action -> {
            installText.setVisible(!installText.isVisible());
            repack();
        });
        block.add(line);
        installText.setVisible(false);
        block.add(installText, Prose.width());
        return block;
    }

    private JPanel jsonBlock() {
        JPanel block = new JPanel(new MigLayout("insets 0, wrap 1, gapy " + UIScale.scale(LINK_GAP)
                + ", hidemode 3", "[grow]"));
        json.setName(JSON_NAME);
        json.addActionListener(action -> actions.chooseJson(this).ifPresent(
                file -> begin(new Request(Kind.JSON, preferences.verilogLevel(), List.of(file)))));
        block.add(json, "align left");
        StatusLabel hint = new StatusLabel();
        hint.say(StatusLabel.Tone.MUTED, Messages.text(VerilogImportTexts.WINDOW_JSON_HINT));
        block.add(hint);
        return block;
    }

    private JPanel foldBlock() {
        JPanel block = new JPanel(new MigLayout("insets 0, wrap 1, gapy 0, hidemode 3", "[grow]"));
        help.setVisible(false);
        fold.addActionListener(action -> {
            help.setVisible(!help.isVisible());
            fold.setText(foldText(help.isVisible()));
            repack();
        });
        block.add(fold, "align left");
        block.add(help);
        return block;
    }

    private JPanel cancelRow() {
        cancel.setName(CANCEL_NAME);
        cancel.addActionListener(action -> close.run());
        return DialogButtons.row(cancel);
    }

    private void begin(Request request) {
        close.run();
        start.accept(request);
    }

    /** Asks the probe again (the Yosys command changed) and shows what it says, now and when it ends. */
    private void recheck() {
        probe.requestStatus(preferences, this::show);
    }

    private void show(YosysProbe.Status newStatus) {
        switch (newStatus) {
            case YosysProbe.Status.Searching searching ->
                    status.say(StatusLabel.Tone.MUTED, Messages.text(VerilogImportTexts.YOSYS_SEARCHING));
            case YosysProbe.Status.Ready ready ->
                    status.say(StatusLabel.Tone.OK, Messages.format(VerilogImportTexts.YOSYS_READY, ready.display()));
            case YosysProbe.Status.Missing missing -> status.say(StatusLabel.Tone.PROBLEM, missing.reason()
                    .map(reason -> Messages.format(VerilogImportTexts.YOSYS_FAILED, YosysFailureTexts.why(reason)))
                    .orElse(Messages.text(VerilogImportTexts.YOSYS_MISSING)));
        }
        arrange(newStatus);
        repack();
    }

    /** Enables the sources button when Yosys is ready and shows «Cómo instalarlo» only when it is missing. */
    private void arrange(YosysProbe.Status newStatus) {
        boolean missing = newStatus instanceof YosysProbe.Status.Missing;
        sources.setEnabled(newStatus instanceof YosysProbe.Status.Ready);
        install.setVisible(missing);
        firstSeparator.setVisible(missing);
        secondSeparator.setVisible(missing);
        change.setVisible(true);
        installText.setVisible(installText.isVisible() && missing);
        markPrimaryButton();
    }

    /**
     * The button that works first is the primary one: the window's default button, which the look and feel draws
     * apart and Enter presses.
     */
    private void markPrimaryButton() {
        JRootPane root = SwingUtilities.getRootPane(this);
        if (root != null) {
            root.setDefaultButton(sources.isEnabled() ? sources : json);
        }
    }

    private void repack() {
        revalidate();
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.pack();
            DialogButtons.fitToScreen(window);
        }
    }

    private static String foldText(boolean open) {
        return (open ? FOLD_OPEN : FOLD_CLOSED) + Messages.text(VerilogImportTexts.WINDOW_FOLD);
    }

    JButton sourcesButton() {
        return sources;
    }

    JButton jsonButton() {
        return json;
    }

    JRadioButton blocksRadio() {
        return blocks;
    }

    JRadioButton gatesRadio() {
        return gates;
    }

    StatusLabel statusLine() {
        return status;
    }

    JButton installLink() {
        return install;
    }

    JButton changeLink() {
        return change;
    }

    boolean installTextShown() {
        return installText.isVisible();
    }

    JButton foldToggle() {
        return fold;
    }

    VerilogHelpPanel helpPanel() {
        return help;
    }

    JButton cancelButton() {
        return cancel;
    }
}
