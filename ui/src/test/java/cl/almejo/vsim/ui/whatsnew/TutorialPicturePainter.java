package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.truthtable.Column;
import cl.almejo.vsim.core.truthtable.Row;
import cl.almejo.vsim.core.truthtable.TruthTable;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.Application;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitBounds;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.capture.CaptureKind;
import cl.almejo.vsim.ui.capture.WindowCapture;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.library.SwingLibraryDialogs;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import cl.almejo.vsim.ui.theme.ThemeManager;
import cl.almejo.vsim.ui.truthtable.TruthTableContents;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowMenu;
import cl.almejo.vsim.ui.window.WindowTabs;
import cl.almejo.vsim.ui.window.tabs.GroupColors;
import cl.almejo.vsim.ui.window.panes.SplitLayoutStore;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRootPane;
import javax.swing.JTree;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.tree.TreeCellRenderer;
import javax.swing.tree.TreePath;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.layOut;
import static cl.almejo.vsim.ui.UiTestSupport.onEditor;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;

/**
 * Paints the pictures of «Primeros pasos» from VSim's real window, headless: the production extensions on a window's
 * tabs in a bare root pane of {@link #WINDOW_WIDTH} × {@link #WINDOW_HEIGHT}, under real FlatLaf light or dark and in
 * Spanish or English, with the orange ring of the page drawn in. Pages 2 and 3 are a crop of the canvas at twice the
 * scale (as sharp as the window pictures when the tutorial shows them about 560 pixels wide); the others are the
 * whole window. Every picture puts the look and feel and the language back afterwards.
 */
final class TutorialPicturePainter {

    /** The window of the pictures: VSim's default 1280 pixels wide, with the tutorial's aspect (1280:784). */
    static final int WINDOW_WIDTH = 1280;
    static final int WINDOW_HEIGHT = 784;
    /** The crops of pages 2 and 3: 560 × 343 pixels of the canvas painted at {@link #CROP_SCALE}. */
    static final int CROP_WIDTH = 1120;
    static final int CROP_HEIGHT = 686;
    private static final double CROP_SCALE = 2.0;
    /** The canvas zoom of every picture: the parts big enough to read on a page 560 pixels wide. */
    private static final double CANVAS_ZOOM = 1.56;
    private static final List<String> LANGUAGES = List.of("es", "en");
    private static final int PAGES = 5;
    /** Simulated time after which the circuit has settled (the AND has a delay of 1) and the LED shows Y. */
    private static final long SETTLING_TIME = 20;

    /** The ring that points at the page's target, in the live ring's orange ({@link TutorialRing#ORANGE}). */
    private static final float RING_WIDTH = 3f;
    private static final int RING_ARC = 12;
    /** Room between the ring and what it surrounds. */
    private static final int RING_PADDING = 6;
    /** Room between the parts and their ring: wide enough for the labels above the switches and the LED. */
    private static final int PARTS_PADDING = 14;

    /** The truth table window of page 4: its size, its title bar and where it stands on the editor window. */
    private static final int TABLE_WIDTH = 680;
    private static final int TABLE_HEIGHT = 440;
    private static final int TITLE_BAR_HEIGHT = 32;
    private static final int TABLE_RIGHT_MARGIN = 70;
    private static final int TABLE_TOP = 120;
    private static final int SHADOW_OFFSET = 4;
    private static final Color SHADOW = new Color(0, 0, 0, 60);
    private static final int TABLE_CURRENT_ROW = 3;

    /** A picture: its language ({@code es} or {@code en}), theme and page (1 to 5, or 0 for the welcome's). */
    record Picture(String language, boolean dark, int page) {

        /** The resource name, {@code es-light-1.png}. */
        String fileName() {
            TutorialPictures.Theme theme = dark ? TutorialPictures.Theme.DARK : TutorialPictures.Theme.LIGHT;
            return TutorialPictures.fileName(language, theme, page);
        }

        boolean isCrop() {
            return page == 2 || page == 3;
        }

        int width() {
            return isCrop() ? CROP_WIDTH : WINDOW_WIDTH;
        }

        int height() {
            return isCrop() ? CROP_HEIGHT : WINDOW_HEIGHT;
        }

        Locale locale() {
            return "en".equals(language) ? Locale.ENGLISH : Messages.SPANISH;
        }
    }

    /** What is done with each painted picture. */
    @FunctionalInterface
    interface Sink {
        void accept(Picture picture, BufferedImage image) throws IOException;
    }

    private TutorialPicturePainter() {
    }

    /** Every picture: Spanish then English, light then dark, pages 1 to 5; then the four of the welcome. */
    static List<Picture> pictures() {
        List<Picture> pictures = new ArrayList<>();
        for (String language : LANGUAGES) {
            for (boolean dark : List.of(false, true)) {
                for (int page = 1; page <= PAGES; page++) {
                    pictures.add(new Picture(language, dark, page));
                }
            }
        }
        for (String language : LANGUAGES) {
            for (boolean dark : List.of(false, true)) {
                pictures.add(new Picture(language, dark, TutorialPictures.WELCOME));
            }
        }
        return pictures;
    }

    /** Paints every picture and hands it to {@code sink}. */
    static void paintEach(Sink sink) throws Exception {
        for (Picture picture : pictures()) {
            sink.accept(picture, paint(picture));
        }
    }

    /** Paints {@code picture} under its look and language, and puts the current ones back. */
    static BufferedImage paint(Picture picture) throws Exception {
        LookAndFeel originalLook = UIManager.getLookAndFeel();
        Locale originalLanguage = Messages.locale();
        try {
            Messages.initialize(picture.locale());
            onEditor(() -> {
                UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", picture.dark()));
                return null;
            });
            return paintInTheirLook(picture);
        } finally {
            onEditor(() -> {
                UIManager.setLookAndFeel(originalLook);
                return null;
            });
            Messages.initialize(originalLanguage);
        }
    }

    private static BufferedImage paintInTheirLook(Picture picture) throws Exception {
        Path libraryDirectory = Files.createTempDirectory("vsim-tutorial-library");
        Scene scene = new Scene(picture, libraryDirectory);
        try {
            scene.open();
            return onEditor(scene::paint);
        } finally {
            scene.dispose();
            deleteTree(libraryDirectory);
        }
    }

    /**
     * The circuit of the page, named from the bundle: page 1 unwired, page 2 wired and off, then A = B = 1 (the
     * welcome's too).
     */
    private static CircuitDocument circuitOf(int page) {
        String name = Messages.text("tutorial.circuitName");
        return switch (page) {
            case 1 -> TutorialScenes.parts(name);
            case 2 -> TutorialScenes.wired(name, false);
            default -> TutorialScenes.wired(name, true);
        };
    }

    /** The AND's table with A = B = 1 current, as the truth table window shows it for the scene. */
    private static TruthTable andTable() {
        return new TruthTable(
                List.of(new Column("A", "c1", 1), new Column("B", "c2", 1)),
                List.of(new Column("Y", "c4", 1)),
                List.of(row(Value.ZERO, Value.ZERO, Value.ZERO), row(Value.ZERO, Value.ONE, Value.ZERO),
                        row(Value.ONE, Value.ZERO, Value.ZERO), row(Value.ONE, Value.ONE, Value.ONE)),
                false);
    }

    private static Row row(Value first, Value second, Value output) {
        return new Row(List.of(first, second), List.of(output), true);
    }

    /** The editor window of one picture: built, painted and closed. */
    private static final class Scene {

        private final Picture picture;
        private final AppPreferences preferences = AppPreferences.inMemory();
        private final ComponentLibrary components = new ComponentLibrary();
        private final LibraryService library;
        private final OpenDocument document;
        private final Host host = new Host();
        private WindowTabs tabs;
        private EditorView view;
        private JRootPane root;

        Scene(Picture picture, Path libraryDirectory) {
            this.picture = picture;
            preferences.setLibraryDirectory(Optional.of(libraryDirectory));
            library = new LibraryService(preferences, components, StandardComponentTypes.registry(),
                    Runnable::run);
            document = new OpenDocument(circuitOf(picture.page()), StandardComponentTypes.registry(), null, false);
            // the colour of a user's first circuit, whatever was opened before in this run
            GroupColors.adopt(document, 0);
        }

        /** Builds the window on the Swing thread and shows the simulation once it has settled the circuit. */
        void open() throws Exception {
            onEditor(() -> {
                build();
                return null;
            });
            awaitSimulation(document);
            waitUntil(() -> document.latestSnapshot().time() >= SETTLING_TIME);
            onEditor(() -> {
                view.canvas().refreshSnapshot();
                return null;
            });
        }

        private void build() {
            Appearance appearance = new Appearance(ThemeManager.schemeFor(Optional.empty(), picture.dark()));
            EditorServices services = new EditorServices(PainterRegistry.standard(), appearance, preferences,
                    components, Application.editorExtensions(library, SwingLibraryDialogs.INSTANCE));
            tabs = new WindowTabs(host, place -> new EditorView(place, services, NO_WINDOW),
                    new SplitLayoutStore(preferences), () -> false);
            view = tabs.addTab(document, Optional.empty());
            root = new JRootPane();
            root.setJMenuBar(host.menuBar);
            root.setContentPane(tabs);
            root.setSize(WINDOW_WIDTH, WINDOW_HEIGHT);
            layOutTreeRows(root);
            layOut(root);
            showTheCircuit();
        }

        /** The circuit at {@link #CANVAS_ZOOM}, centred; on page 4 in the part of the canvas the table leaves free. */
        private void showTheCircuit() {
            CircuitCanvas canvas = view.canvas();
            Bounds bounds = CircuitBounds.of(document.document(), document.registry()).orElseThrow();
            double centerX = bounds.x() + bounds.width() / 2.0;
            double centerY = bounds.y() + bounds.height() / 2.0;
            canvas.applyViewState(new ViewState(CANVAS_ZOOM, centerX, centerY));
            if (picture.page() == 4) {
                int canvasLeft = SwingUtilities.convertPoint(canvas, 0, 0, root).x;
                int freeMiddle = (canvasLeft + tableBounds().x) / 2;
                int canvasMiddle = canvasLeft + canvas.getWidth() / 2;
                double shift = (canvasMiddle - freeMiddle) / canvas.viewport().pixelsPerUnit();
                canvas.applyViewState(new ViewState(CANVAS_ZOOM, centerX + shift, centerY));
            }
        }

        BufferedImage paint() {
            if (picture.isCrop()) {
                return canvasCrop();
            }
            if (picture.page() == 5) {
                fileMenu().setSelected(true);
            }
            // the simulation runs on: the status bar says the time it settled at and no measured speed, so every run
            // paints the same
            view.statusBar().showSnapshot(atSettlingTime(document.latestSnapshot()));
            view.statusBar().showSpeed(0);
            forgetSizes(root);
            layOut(root);
            BufferedImage image = WindowCapture.paintWindow(root, List.of(), 1.0);
            Graphics2D graphics = image.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                switch (picture.page()) {
                    case TutorialPictures.WELCOME -> { } // the whole window, no ring
                    case 1 -> {
                        ring(graphics, paletteEntry(StandardComponentTypes.AND));
                        ring(graphics, grow(partsBounds(), PARTS_PADDING));
                    }
                    case 4 -> paintTruthTable(graphics);
                    default -> paintFileMenu(graphics);
                }
            } finally {
                graphics.dispose();
            }
            return image;
        }

        private static SimulationSnapshot atSettlingTime(SimulationSnapshot latest) {
            return new SimulationSnapshot(latest.revision(), latest.token(), SETTLING_TIME, latest.running(),
                    latest.netValues(), latest.componentStates(), latest.problems(), latest.failure());
        }

        /** The canvas painted at {@link #CROP_SCALE}, cut around the circuit. */
        private BufferedImage canvasCrop() {
            BufferedImage panes = WindowCapture.paint(view, CaptureKind.VISIBLE_CIRCUIT, CROP_SCALE);
            Rectangle parts = SwingUtilities.convertRectangle(root, partsBounds(), view.canvasPanes());
            int left = (int) Math.round(parts.getCenterX() * CROP_SCALE) - CROP_WIDTH / 2;
            int top = (int) Math.round(parts.getCenterY() * CROP_SCALE) - CROP_HEIGHT / 2;
            left = Math.clamp(left, 0, panes.getWidth() - CROP_WIDTH);
            top = Math.clamp(top, 0, panes.getHeight() - CROP_HEIGHT);
            BufferedImage crop = new BufferedImage(CROP_WIDTH, CROP_HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = crop.createGraphics();
            try {
                graphics.drawImage(panes.getSubimage(left, top, CROP_WIDTH, CROP_HEIGHT), 0, 0, null);
            } finally {
                graphics.dispose();
            }
            return crop;
        }

        /** The parts on the canvas, in the root pane's pixels. */
        private Rectangle partsBounds() {
            CircuitCanvas canvas = view.canvas();
            Bounds bounds = CircuitBounds.of(document.document(), document.registry()).orElseThrow();
            Point2D topLeft = canvas.viewport().gridToScreen(bounds.x(), bounds.y());
            Point2D bottomRight = canvas.viewport().gridToScreen(bounds.x() + bounds.width(),
                    bounds.y() + bounds.height());
            Rectangle onCanvas = new Rectangle((int) topLeft.getX(), (int) topLeft.getY(),
                    (int) Math.ceil(bottomRight.getX() - topLeft.getX()),
                    (int) Math.ceil(bottomRight.getY() - topLeft.getY()));
            return SwingUtilities.convertRectangle(canvas, onCanvas, root);
        }

        /** The palette row of {@code typeId} («Compuertas ▸ AND»): its icon and name, in the root pane's pixels. */
        private Rectangle paletteEntry(String typeId) {
            JTree tree = descendant(view.palette(), JTree.class).orElseThrow();
            String name = Messages.componentName(typeId);
            for (int row = 0; row < tree.getRowCount(); row++) {
                TreePath path = tree.getPathForRow(row);
                Component shown = tree.getCellRenderer().getTreeCellRendererComponent(tree,
                        path.getLastPathComponent(), false, tree.isExpanded(row),
                        tree.getModel().isLeaf(path.getLastPathComponent()), row, false);
                if (descendant(shown, JLabel.class).filter(label -> name.equals(label.getText())).isPresent()) {
                    return grow(SwingUtilities.convertRectangle(tree, tree.getRowBounds(row), root), 2);
                }
            }
            throw new IllegalStateException("no palette row named " + name);
        }

        /** The truth table window, its content and a drawn title bar, over the editor window. */
        private void paintTruthTable(Graphics2D graphics) {
            Rectangle window = tableBounds();
            JComponent content = TruthTableContents.showing(andTable(), TABLE_CURRENT_ROW);
            content.setSize(Math.max(window.width, content.getPreferredSize().width),
                    window.height - TITLE_BAR_HEIGHT);
            layOut(content);
            graphics.setColor(SHADOW);
            graphics.fillRect(window.x + SHADOW_OFFSET, window.y + SHADOW_OFFSET, window.width, window.height);
            paintTitleBar(graphics, new Rectangle(window.x, window.y, window.width, TITLE_BAR_HEIGHT),
                    Messages.format("truthTable.title", document.document().name()));
            Graphics2D inside = (Graphics2D) graphics.create(window.x, window.y + TITLE_BAR_HEIGHT, window.width,
                    window.height - TITLE_BAR_HEIGHT);
            try {
                content.printAll(inside);
            } finally {
                inside.dispose();
            }
            graphics.setColor(UIManager.getColor("Component.borderColor"));
            graphics.setStroke(new BasicStroke(1f));
            graphics.drawRect(window.x, window.y, window.width - 1, window.height - 1);
        }

        private Rectangle tableBounds() {
            return new Rectangle(WINDOW_WIDTH - TABLE_RIGHT_MARGIN - TABLE_WIDTH, TABLE_TOP, TABLE_WIDTH,
                    TABLE_HEIGHT);
        }

        /** A plain title bar in the theme's colours, the title centred: the window's own frame cannot be painted. */
        private static void paintTitleBar(Graphics2D graphics, Rectangle bar, String title) {
            Color background = Optional.ofNullable(UIManager.getColor("TitlePane.background"))
                    .orElse(UIManager.getColor("Panel.background"));
            Color foreground = Optional.ofNullable(UIManager.getColor("TitlePane.foreground"))
                    .orElse(UIManager.getColor("Label.foreground"));
            graphics.setColor(background);
            graphics.fill(bar);
            graphics.setColor(UIManager.getColor("Component.borderColor"));
            graphics.drawLine(bar.x, bar.y + bar.height - 1, bar.x + bar.width, bar.y + bar.height - 1);
            Font font = UIManager.getFont("Label.font").deriveFont(Font.BOLD);
            FontMetrics metrics = graphics.getFontMetrics(font);
            graphics.setFont(font);
            graphics.setColor(foreground);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.drawString(title, bar.x + (bar.width - metrics.stringWidth(title)) / 2,
                    bar.y + (bar.height - metrics.getHeight()) / 2 + metrics.getAscent());
        }

        /** The Archivo menu open under its title, a ring on «Ejemplos». */
        private void paintFileMenu(Graphics2D graphics) {
            JMenu menu = fileMenu();
            JPopupMenu popup = menu.getPopupMenu();
            popup.setSize(popup.getPreferredSize());
            layOut(popup);
            Point title = SwingUtilities.convertPoint(menu, 0, menu.getHeight(), root);
            Graphics2D onPopup = (Graphics2D) graphics.create(title.x, title.y, popup.getWidth(), popup.getHeight());
            try {
                popup.printAll(onPopup);
            } finally {
                onPopup.dispose();
            }
            JMenuItem examples = Stream.of(popup.getComponents()).filter(JMenuItem.class::isInstance)
                    .map(JMenuItem.class::cast)
                    .filter(item -> Messages.text("menu.file.examples").equals(item.getText())).findFirst()
                    .orElseThrow();
            Rectangle item = examples.getBounds();
            item.translate(title.x, title.y);
            ring(graphics, grow(item, -1));
        }

        private JMenu fileMenu() {
            return view.menu(MenuId.FILE);
        }

        void dispose() throws Exception {
            if (tabs != null) {
                onEditor(() -> {
                    tabs.disposeAll();
                    return null;
                });
            }
            document.close();
            library.close();
        }
    }

    /**
     * Has every tree inside {@code container} lay out the rows it paints. Swing validates a cell renderer only once it
     * has a peer, which nothing has headless, so a renderer made of several labels (the circuit tree's rows) would
     * measure and paint nothing.
     */
    private static void layOutTreeRows(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof JTree tree) {
                tree.setCellRenderer(new LaidOutRenderer(tree.getCellRenderer()));
            }
            if (child instanceof Container nested) {
                layOutTreeRows(nested);
            }
        }
    }

    /** A tree's own renderer inside a panel that lays it out when the tree paints a row. */
    private static final class LaidOutRenderer extends JPanel implements TreeCellRenderer {
        private final transient TreeCellRenderer own;

        LaidOutRenderer(TreeCellRenderer own) {
            super(new BorderLayout());
            this.own = own;
            setOpaque(false);
        }

        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded,
                                                      boolean leaf, int row, boolean focused) {
            Component shown = own.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, focused);
            if (shown.getParent() != this) {
                removeAll();
                add(shown, BorderLayout.CENTER);
            }
            forgetSizes(shown);
            return this;
        }

        @Override
        public void validate() {
            layOut(this);
        }
    }

    /**
     * Has the layouts inside {@code shown} measure its current texts: a component that was never valid (none is,
     * headless) never tells its parent's layout of a change, so a box layout keeps the sizes it measured first, with
     * empty labels, and a status line stays cut at its first text.
     */
    private static void forgetSizes(Component shown) {
        if (shown instanceof Container container) {
            container.invalidate();
            for (Component child : container.getComponents()) {
                forgetSizes(child);
            }
        }
    }

    private static void ring(Graphics2D graphics, Rectangle around) {
        graphics.setColor(TutorialRing.ORANGE);
        graphics.setStroke(new BasicStroke(RING_WIDTH));
        graphics.drawRoundRect(around.x - RING_PADDING / 2, around.y - RING_PADDING / 2,
                around.width + RING_PADDING, around.height + RING_PADDING, RING_ARC, RING_ARC);
    }

    private static Rectangle grow(Rectangle rectangle, int by) {
        Rectangle grown = new Rectangle(rectangle);
        grown.grow(by, by);
        return grown;
    }

    /** {@code component} itself when it is a {@code type}, else the first {@code type} inside it. */
    private static <T> Optional<T> descendant(Component component, Class<T> type) {
        if (type.isInstance(component)) {
            return Optional.of(type.cast(component));
        }
        if (!(component instanceof Container container)) {
            return Optional.empty();
        }
        for (Component child : container.getComponents()) {
            Optional<T> found = descendant(child, type);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private static void deleteTree(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    /** What the frame would do for the tabs; only the menu bar matters to a picture. */
    private static final class Host implements WindowTabs.Host {
        private JMenuBar menuBar;

        @Override public void showMenuBar(JMenuBar shown) { menuBar = shown; }
        @Override public boolean isMaximized() { return false; }
        @Override public boolean isLastHolder(OpenDocument document) { return true; }
        @Override public boolean confirmSave(OpenDocument document) { return false; }
        @Override public void tabsChanged(OpenDocument document) { }
        @Override public void groupClosing(OpenDocument document) { }
        @Override public void groupClosed(OpenDocument document) { }
        @Override public void emptied() { }
        @Override public void activeTabChanged() { }
        @Override public int viewNumber(OpenDocument document, int mainTabIndex) { return 0; }
        @Override public void droppedOutside(OpenDocument document, Point screenPoint) { }
        @Override public List<WindowMenu.Entry> everyTab() { return List.of(); }
        @Override public void newTab() { }
    }
}
