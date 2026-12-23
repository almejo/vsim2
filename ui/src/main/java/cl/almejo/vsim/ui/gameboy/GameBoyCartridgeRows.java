package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Controller;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Shown;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.memory.MemoryLinkPaths;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.theme.WrappedErrorText;
import cl.almejo.vsim.ui.memory.LinkedMemoryWatcher;
import cl.almejo.vsim.ui.memory.MemoryLinkActions;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyCartridgeInspectorFace;
import cl.almejo.vsim.ui.paint.GameBoyCartridgeInspectorFace.Meaning;
import cl.almejo.vsim.ui.paint.GameBoyCartridgeTexts;
import cl.almejo.vsim.ui.paint.GameBoyCartridgeTexts.RegisterRow;
import cl.almejo.vsim.ui.paint.GameBoyCoreTexts;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import cl.almejo.vsim.ui.window.EditorView;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Font;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What «Propiedades» shows for a «Cartucho Game Boy»: its label live (the lines the part draws, without the cartridge
 * around them), the file with the memories' own «Enlazar», «Desenlazar» and «Abrir en editor externo», the header's
 * facts, the controller's registers with their value and what each means now, and a legend of the colours.
 */
public final class GameBoyCartridgeRows implements PropertiesPanel.ComponentRows {

    /** The names of the face, the file line, the header, the registers' table and the legend, for tests. */
    public static final String FACE_NAME = "gameBoyCartridge.face";
    public static final String FILE_NAME = "gameBoyCartridge.file";
    public static final String HEADER_NAME = "gameBoyCartridge.header";
    public static final String REGISTERS_NAME = "gameBoyCartridge.registers";
    public static final String LEGEND_NAME = "gameBoyCartridge.legend";

    private static final int REFRESH_MILLISECONDS = 200;
    private static final String ACCESSIBLE_KEY_PREFIX = "gameBoyCartridge.inspector.";
    private static final String LEGEND_KEY = "gameBoyCartridge.legend.";
    private static final int NOTE_WIDTH = 220;
    private static final int MEANING_WIDTH = 200;
    private static final int BYTE_DIGITS = 2;
    private static final float VALUE_FONT_SIZE = 12f;
    private static final float MEANING_FONT_SHARE = 0.92f;
    private static final String NO_VALUE_TEXT = "--";

    private final GameBoyRowSources sources;
    private final EditorView view;
    private final MemoryLinkActions links;
    private final Optional<LinkedMemoryWatcher> watcher;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test); {@code links} the memories' own file actions, which act on {@code view}.
     */
    public GameBoyCartridgeRows(EditorView view, OpenDocument openDocument, Supplier<ColorScheme> scheme,
                                Function<OpenDocument, SimulationSnapshot> snapshots, MemoryLinkActions links,
                                Optional<LinkedMemoryWatcher> watcher) {
        this.sources = new GameBoyRowSources(openDocument, scheme, snapshots);
        this.view = view;
        this.links = links;
        this.watcher = watcher;
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.GAME_BOY_CARTRIDGE)) {
            return;
        }
        ElementId id = component.id();
        rows.addSection(Messages.text("gameBoyCartridge.inspector.section"));
        rows.addWide(face(id));
        rows.addWide(note("gameBoyCartridge.inspector.note"));
        rows.addSection(Messages.text("gameBoyCartridge.inspector.file"));
        rows.addWide(fileLine(component));
        rows.addSection(Messages.text("gameBoyCartridge.inspector.header"));
        rows.addWide(new Facts(id));
        rows.addSection(Messages.text("gameBoyCartridge.inspector.registers"));
        rows.addWide(new Details(id));
        rows.addSection(Messages.text("gameBoyCartridge.inspector.legend"));
        rows.addWide(legend());
    }

    private static JLabel note(String key) {
        return new JLabel("<html><body style='width: " + UIScale.scale(NOTE_WIDTH) + "px'>" + Messages.text(key));
    }

    private String fileName(ElementId id) {
        return sources.openDocument().document().component(id).map(Component::parameters)
                .map(GameBoyCartridgeTexts::fileName).orElse("");
    }

    private VisibleState state(ElementId id) {
        return sources.stateOf(id);
    }

    private GameBoyInspectorFaceView face(ElementId id) {
        return new GameBoyInspectorFaceView(FACE_NAME, GameBoyCartridgeInspectorFace.size(),
                painter -> GameBoyCartridgeInspectorFace.paint(painter, state(id), fileName(id), sources.colors()),
                () -> GameBoyInspectorFaceView.accessibleName(sources.openDocument(), id,
                        StandardComponentTypes.GAME_BOY_CARTRIDGE, ACCESSIBLE_KEY_PREFIX,
                        GameBoyCartridgeInspectorFace.summary(state(id), fileName(id))));
    }

    /** Where the image comes from and the memories' three file actions; the watcher's problem when the file is lost. */
    private JPanel fileLine(Component component) {
        JPanel panel = new JPanel(new MigLayout("insets 0, wrap 1, gapy 4", "[grow, fill]"));
        panel.setOpaque(false);
        panel.setName(FILE_NAME);
        String link = MemoryLinkPaths.linkOf(component);
        String source = GameBoyCartridgeTexts.fileName(component.parameters());
        String where = !link.isBlank() ? Messages.format("memory.inspector.linked",
                MemoryLinkPaths.displayPath(link, sources.openDocument().path()))
                : !source.isBlank() ? Messages.format("memory.inspector.copyOf", source)
                : Messages.text("gameBoyCartridge.face.noFile");
        JLabel place = plainText(where);
        place.setToolTipText(where);
        place.setMinimumSize(new java.awt.Dimension(0, place.getPreferredSize().height));
        panel.add(place, "growx, wmin 0");
        // the problem names the linked file, which comes from the circuit: plain text, never HTML
        watcher.flatMap(found -> found.problem(component.id())).ifPresent(problem ->
                panel.add(new WrappedErrorText(problem), "growx, wmin 0"));
        ElementId id = component.id();
        panel.add(button("gameBoyCartridge.link", Messages.text("gameBoyCartridge.inspector.link"), true,
                () -> links.link(view, id)), "growx, wmin 0");
        panel.add(button("gameBoyCartridge.unlink", Messages.text("gameBoyCartridge.inspector.unlink"),
                !link.isBlank(), () -> links.unlink(view, id)), "growx, wmin 0");
        panel.add(button("gameBoyCartridge.external", Messages.text("memory.inspector.external"), !link.isBlank(),
                () -> links.openExternal(view, id)), "growx, wmin 0");
        return panel;
    }

    private static JButton button(String name, String text, boolean enabled, Runnable action) {
        JButton button = new JButton(text);
        button.setName(name);
        button.setEnabled(enabled);
        button.setToolTipText(text);
        button.addActionListener(event -> action.run());
        return button;
    }

    private JPanel legend() {
        JPanel legend = new JPanel(new MigLayout("insets 0, gap 6 2, wrap 2", "[][grow]"));
        legend.setOpaque(false);
        legend.setName(LEGEND_NAME);
        for (Meaning meaning : Meaning.values()) {
            legend.add(new ColourSwatch(() -> GameBoyCartridgeInspectorFace.color(meaning, sources.colors())));
            legend.add(new JLabel(Messages.text(LEGEND_KEY + meaning.name().toLowerCase(Locale.ROOT))));
        }
        return legend;
    }

    /** A panel that sets its texts from the latest state while it is on screen. */
    private abstract class Live extends JPanel {

        protected final transient ElementId componentId;

        Live(ElementId componentId, String name, String layout, String columns) {
            super(new MigLayout(layout, columns));
            this.componentId = componentId;
            setOpaque(false);
            setName(name);
        }

        /** Starts following the simulation; called once the panel is built. */
        final void start() {
            refresh();
            RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::refresh);
        }

        abstract void refresh();

        final Shown shown() {
            return GameBoyCartridgeInspectorFace.shownOf(state(componentId));
        }
    }

    /** The header's facts and the controller in use. */
    final class Facts extends Live {

        Facts(ElementId componentId) {
            super(componentId, HEADER_NAME, "insets 0, gap 8 2, wrap 2", "[][grow]");
            start();
        }

        @Override
        void refresh() {
            Shown shown = shown();
            removeAll();
            fact("gameBoyCartridge.inspector.header.title", GameBoyCartridgeTexts.title(shown, "—"));
            fact("gameBoyCartridge.inspector.header.type", shown.header().typeName());
            fact("gameBoyCartridge.inspector.header.rom", GameBoyCartridgeTexts.size(
                    shown.romBanks() * cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.ROM_BANK_BYTES));
            fact("gameBoyCartridge.inspector.header.ram", shown.ramBytes() == 0
                    ? Messages.text("gameBoyCartridge.inspector.header.ramNone")
                    : GameBoyCartridgeTexts.size(shown.ramBytes()));
            fact("gameBoyCartridge.inspector.header.controller", controllerInUse(shown));
            revalidate();
            repaint();
        }

        private void fact(String labelKey, String value) {
            add(new DimLabel(Messages.text(labelKey)));
            // the title comes from the ROM's header: plain text, never HTML
            add(plainText(value), "growx, wmin 0");
        }

        private static String controllerInUse(Shown shown) {
            return switch (shown.controller()) {
                case NONE -> Messages.text("gameBoyCartridge.controller.none");
                case UNSUPPORTED -> Messages.text("gameBoyCartridge.controller.unsupported");
                default -> shown.controller().name();
            };
        }
    }

    /** The controller's registers, each with its range, value and meaning now (or why it has none). */
    final class Details extends Live {

        Details(ElementId componentId) {
            super(componentId, REGISTERS_NAME, "insets 0, gap 8 0, wrap 3", "[][][grow]");
            start();
        }

        @Override
        void refresh() {
            Shown shown = shown();
            removeAll();
            if (shown.controller() == Controller.NONE || shown.controller() == Controller.UNSUPPORTED) {
                add(new JLabel("<html><body style='width: " + UIScale.scale(MEANING_WIDTH) + "px'>"
                        + GameBoyCartridgeTexts.noRegisters(shown)), "span 3");
            }
            Font monospaced = new Font(Font.MONOSPACED, Font.PLAIN, UIScale.scale(Math.round(VALUE_FONT_SIZE)));
            for (RegisterRow row : GameBoyCartridgeTexts.registerRows(shown)) {
                JLabel range = new DimLabel(row.range());
                range.setFont(monospaced);
                add(range, "gaptop 4");
                add(new JLabel(row.name()), "gaptop 4");
                JLabel value = new JLabel(row.value() == RegisterRow.NO_VALUE ? NO_VALUE_TEXT
                        : GameBoyCoreTexts.hex(row.value(), BYTE_DIGITS));
                value.setFont(monospaced.deriveFont(Font.BOLD));
                add(value, "gaptop 4");
                JLabel meaning = new DimLabel("<html><body style='width: " + UIScale.scale(MEANING_WIDTH) + "px'>"
                        + row.meaning());
                meaning.setFont(meaning.getFont().deriveFont(meaning.getFont().getSize2D() * MEANING_FONT_SHARE));
                add(meaning, "skip 1, span 2");
            }
            revalidate();
            repaint();
        }
    }

    /** A label that shows {@code text} as written, even when it starts with «<html>» (a file name, a ROM's title). */
    static JLabel plainText(String text) {
        JLabel label = new JLabel();
        // set before the text: a label reads «<html>» the moment its text is set
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setText(text);
        return label;
    }
}
