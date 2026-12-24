package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import cl.almejo.vsim.ui.panels.SectionHeader;
import net.miginfocom.swing.MigLayout;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.Insets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * What «Propiedades» shows for a «DMG-CPU» under its parameters: the «BIOS» it does not load yet, and the tabs
 * «Núcleo», «Video», «Sonido» and «Sistema», each with what the loose part of that block shows, made by the loose
 * part's own rows from that block's state.
 *
 * <p>The panel is built again after an edit made from it or on the part's face (silencing a channel, choosing a row),
 * so the tab chosen for each chip, and the video's viewer, are remembered here.
 */
public final class DmgCpuRows implements PropertiesPanel.ComponentRows {

    /** The names of the tabs, of «BIOS», and of a tab's contents (this and the block), for tests. */
    public static final String TABS_NAME = "dmgCpu.tabs";
    public static final String BIOS_NAME = "dmgCpu.bios";
    public static final String TAB_PREFIX = "dmgCpu.tab.";

    private static final List<String> BLOCKS = List.of(DmgCpuTypes.BLOCK_CORE, DmgCpuTypes.BLOCK_VIDEO,
            DmgCpuTypes.BLOCK_SOUND, DmgCpuTypes.BLOCK_SYSTEM);

    private final GameBoyRowSources sources;
    private final Map<ElementId, String> openBlocks = new HashMap<>();
    private final Map<ElementId, Integer> videoViewers = new HashMap<>();
    /** The tabs built last and the chip they show; null before the first chip. */
    private GameBoyInspectorTabs shownTabs;
    private ElementId shownChip;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public DmgCpuRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                      Function<OpenDocument, SimulationSnapshot> snapshots) {
        sources = new GameBoyRowSources(openDocument, scheme, snapshots);
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!StandardComponentTypes.DMG_CPU.equals(component.typeId())) {
            return;
        }
        rows.add(Messages.text("dmgCpu.bios"), bios());
        rows.addWide(tabs(component));
    }

    /**
     * Opens the tab of {@code block} ({@link DmgCpuTypes#BLOCK_CORE} and the others) for {@code chip}: at once when
     * its rows are the ones built, and otherwise when they are.
     */
    public void open(ElementId chip, String block) {
        if (!BLOCKS.contains(block)) {
            throw new IllegalArgumentException("unknown block: " + block);
        }
        openBlocks.put(chip, block);
        if (chip.equals(shownChip)) {
            shownTabs.open(TAB_PREFIX + block);
        }
    }

    /** «BIOS»: only the choice there is, out of reach until the chip can load one. Nothing of it is a parameter. */
    private static JComboBox<String> bios() {
        JComboBox<String> bios = new JComboBox<>(new String[] {Messages.text("dmgCpu.bios.none")});
        bios.setName(BIOS_NAME);
        bios.setEnabled(false);
        bios.setToolTipText(Messages.text("dmgCpu.bios.notYet"));
        bios.getAccessibleContext().setAccessibleName(Messages.text("dmgCpu.bios"));
        bios.getAccessibleContext().setAccessibleDescription(Messages.text("dmgCpu.bios.notYet"));
        return bios;
    }

    private GameBoyInspectorTabs tabs(Component chip) {
        GameBoyInspectorTabs tabs = new GameBoyInspectorTabs();
        tabs.setName(TABS_NAME);
        inOneRow(tabs);
        for (String block : BLOCKS) {
            Column column = new Column(TAB_PREFIX + block);
            addBlock(chip, block, column);
            tabs.addTab(Messages.choiceName(DmgCpuTypes.OPEN_BLOCK, block), column.panel);
        }
        ElementId id = chip.id();
        tabs.open(TAB_PREFIX + openBlocks.getOrDefault(id, DmgCpuTypes.BLOCK_CORE));
        tabs.addChangeListener(event -> openBlocks.put(id,
                tabs.getSelectedComponent().getName().substring(TAB_PREFIX.length())));
        rememberVideoViewer(tabs, id);
        shownTabs = tabs;
        shownChip = id;
        return tabs;
    }

    private void addBlock(Component chip, String block, Column column) {
        switch (block) {
            case DmgCpuTypes.BLOCK_CORE -> new GameBoyCoreRows(of(DmgCpuState::core)).addContent(chip, column, true);
            case DmgCpuTypes.BLOCK_VIDEO -> new GameBoyVideoRows(of(DmgCpuState::video)).addContent(chip, column);
            case DmgCpuTypes.BLOCK_SOUND -> new GameBoySoundRows(of(DmgCpuState::sound)).addContent(chip, column);
            default -> new GameBoySystemRows(of(DmgCpuState::system)).addContent(chip, column,
                    () -> GameBoyInterruptEnableLines.live(() -> of(DmgCpuState::core).stateOf(chip.id())));
        }
    }

    /** Sources for the rows of one block: its state, or none while nobody simulates the chip. */
    private GameBoyRowSources of(Function<DmgCpuState, VisibleState> block) {
        UnaryOperator<VisibleState> ofTheBlock = state -> state instanceof DmgCpuState chip
                ? block.apply(chip) : VisibleState.NONE;
        return sources.showing(ofTheBlock);
    }

    /** Four tabs in one row of a panel of the usual width: FlatLaf's least width and insets would wrap them. */
    private static void inOneRow(JTabbedPane tabs) {
        tabs.putClientProperty("JTabbedPane.minimumTabWidth", 0);
        tabs.putClientProperty("JTabbedPane.tabInsets", new Insets(4, 6, 4, 6));
    }

    /** The viewer chosen under «Video» («Registros», «Fichas»…) stays when the rows are built again. */
    private void rememberVideoViewer(JTabbedPane tabs, ElementId id) {
        JPanel video = (JPanel) tabs.getComponentAt(BLOCKS.indexOf(DmgCpuTypes.BLOCK_VIDEO));
        for (java.awt.Component child : video.getComponents()) {
            if (child instanceof JTabbedPane viewers) {
                inOneRow(viewers);
                viewers.setSelectedIndex(videoViewers.getOrDefault(id, 0));
                viewers.addChangeListener(event -> videoViewers.put(id, viewers.getSelectedIndex()));
            }
        }
    }

    /** One tab's contents: the rows of a loose part, one under another and as wide as the tab. */
    private static final class Column implements PropertiesPanel.Rows {

        private final JPanel panel = new JPanel(new MigLayout("insets 4 2 2 2, wrap 1, fillx", "[grow, fill, 0::]"));

        Column(String name) {
            panel.setName(name);
            panel.setOpaque(false);
        }

        @Override
        public void add(String caption, java.awt.Component editor) {
            panel.add(new JLabel(caption));
            panel.add(editor, "wmin 0");
        }

        @Override
        public void addWide(java.awt.Component content) {
            // never held at a height it had before: a face view is shorter once it knows how narrow the tab is
            panel.add(content, "wmin 0, hmin 0");
        }

        @Override
        public void addSection(String title) {
            panel.add(new SectionHeader(title), "wmin 0, gaptop 6");
        }
    }
}
