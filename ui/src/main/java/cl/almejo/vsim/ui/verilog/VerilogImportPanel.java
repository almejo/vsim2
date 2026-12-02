package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JRootPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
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

    private static final String TEXT_WIDTH = "w 400!";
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
    private final JTextArea installText = new JTextArea(Messages.text(VerilogImportTexts.YOSYS_INSTALL_TEXT));
    private final JButton fold = new LinkButton(foldText(false), FOLD_NAME);
    private final VerilogHelpPanel help;
    private final JButton cancel = new JButton(Messages.text(VerilogImportTexts.WINDOW_CANCEL));

    VerilogImportPanel(AppPreferences preferences, YosysProbe probe, Actions actions, Consumer<Request> start,
                       Runnable close) {
        super(new MigLayout("insets 16, wrap 1, gapy 12, hidemode 3", "[grow]"));
        this.preferences = preferences;
        this.probe = probe;
        this.actions = actions;
        this.start = start;
        this.close = close;
        this.help = new VerilogHelpPanel(actions::copy, preferences.verilogLevel());
        add(prose(Messages.text(VerilogImportTexts.WINDOW_INTRO)), TEXT_WIDTH);
        add(levelRow());
        add(sourcesBlock());
        add(jsonBlock());
        add(foldBlock());
        add(cancelRow(), "align right");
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
        JPanel block = new JPanel(new MigLayout("insets 0, wrap 1, gapy 4, hidemode 3", "[grow]"));
        sources.setName(SOURCES_NAME);
        sources.addActionListener(action -> actions.chooseSources(this).ifPresent(
                files -> begin(new Request(Kind.SOURCES, preferences.verilogLevel(), files))));
        block.add(sources, "align left");
        status.setName(STATUS_NAME);
        JPanel line = new JPanel(new MigLayout("insets 0, gapx 4, hidemode 3"));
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
        installText.setEditable(false);
        installText.setLineWrap(true);
        installText.setWrapStyleWord(true);
        installText.setOpaque(false);
        installText.setVisible(false);
        block.add(installText, TEXT_WIDTH);
        return block;
    }

    private JPanel jsonBlock() {
        JPanel block = new JPanel(new MigLayout("insets 0, wrap 1, gapy 4, hidemode 3", "[grow]"));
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
        JPanel row = new JPanel(new MigLayout("insets 0"));
        cancel.setName(CANCEL_NAME);
        cancel.addActionListener(action -> close.run());
        row.add(cancel);
        return row;
    }

    private void begin(Request request) {
        close.run();
        start.accept(request);
    }

    /** Asks the probe again (the Yosys command changed) and shows what it says, now and when it ends. */
    private void recheck() {
        probe.check(preferences, this::show);
    }

    private void show(YosysProbe.Status newStatus) {
        switch (newStatus) {
            case YosysProbe.Status.Searching searching -> say(StatusLabel.Tone.MUTED, VerilogImportTexts.YOSYS_SEARCHING,
                    false, false);
            case YosysProbe.Status.Ready ready -> {
                status.say(StatusLabel.Tone.OK, Messages.format(VerilogImportTexts.YOSYS_READY, ready.display()));
                arrange(true, false);
            }
            case YosysProbe.Status.Missing missing -> {
                status.say(StatusLabel.Tone.PROBLEM, missing.problem()
                        .map(problem -> Messages.format(VerilogImportTexts.YOSYS_FAILED, problem))
                        .orElse(Messages.text(VerilogImportTexts.YOSYS_MISSING)));
                arrange(false, true);
            }
        }
        repack();
    }

    private void say(StatusLabel.Tone tone, String key, boolean canImport, boolean missing) {
        status.say(tone, Messages.text(key));
        arrange(canImport, missing);
    }

    /** Enables the sources button when Yosys is ready and shows «Cómo instalarlo» only when it is missing. */
    private void arrange(boolean canImport, boolean missing) {
        sources.setEnabled(canImport);
        install.setVisible(missing);
        firstSeparator.setVisible(missing);
        secondSeparator.setVisible(missing);
        change.setVisible(true);
        installText.setVisible(installText.isVisible() && missing);
        updateDefaultButton();
    }

    /** The first button that works is the one Enter presses. */
    private void updateDefaultButton() {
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
        }
    }

    @Override
    public void addNotify() {
        super.addNotify();
        updateDefaultButton();
    }

    private static String foldText(boolean open) {
        return (open ? FOLD_OPEN : FOLD_CLOSED) + Messages.text(VerilogImportTexts.WINDOW_FOLD);
    }

    private static JTextArea prose(String text) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        return area;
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
