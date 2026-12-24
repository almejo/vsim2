package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.HitTester;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.CpuButtonsFace;
import cl.almejo.vsim.ui.paint.CpuButtonsPainter;
import cl.almejo.vsim.ui.paint.FaceChoicePainter;
import cl.almejo.vsim.ui.paint.SoundControlsPainter;
import cl.almejo.vsim.ui.snap.Snapper;
import cl.almejo.vsim.ui.wiring.SelectionMoves;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.Map;
import java.util.Optional;

/** Everything a tool may use; implemented by the canvas and by a fake in tests. */
public interface ToolContext {

    OpenDocument openDocument();

    /** The simulation snapshot the faces on screen are drawn with: what a click on a face answers for. */
    default SimulationSnapshot displayedSnapshot() {
        return openDocument().latestSnapshot();
    }

    Selection selection();

    HitTester hitTester();

    Viewport viewport();

    /** The size in pixels of the pane the tool works in; by default none (0 × 0). */
    default Dimension viewSize() {
        return new Dimension();
    }

    /**
     * Takes the pane's view to {@code target} (its zoom clamped to the viewport's limits) as a zoom the user asked for
     * (the zoom tool's rectangle). The canvas travels there when view moves are animated; by default it jumps.
     */
    default void zoomTo(ViewState target) {
        Dimension size = viewSize();
        viewport().showAt(target.zoom(), target.centerX(), target.centerY(), size.width, size.height);
    }

    /**
     * Zooms the pane at once to {@code zoom} (clamped) around the screen point {@code screenPoint}, which keeps the
     * grid point under it (the zoom tool's click steps); the canvas also tells its view listeners (the status bar).
     */
    default void zoomAt(Point2D screenPoint, double zoom) {
        viewport().zoomAt(screenPoint.getX(), screenPoint.getY(), zoom);
    }

    ColorScheme scheme();

    /** How moves of the selection treat the attached wires (M6.7), and where their notices go. */
    SelectionMoves selectionMoves();

    /** Snaps the tool's gestures to parts, guides and grid lines; by default nothing snaps. */
    default Snapper snapper() {
        return Snapper.none();
    }

    /** The current dash phase of marching-ants outlines. */
    double selectionDashPhase();

    /** Paints {@code element} semi-transparent (drag and placement previews). */
    void paintGhost(Graphics2D graphics, DocumentElement element);

    /** Like {@link #paintGhost(Graphics2D, DocumentElement)}, resolving component types with {@code registry}. */
    default void paintGhost(Graphics2D graphics, DocumentElement element, ComponentTypeRegistry registry) {
        paintGhost(graphics, element);
    }

    /**
     * Like {@link #paintGhost(Graphics2D, DocumentElement, ComponentTypeRegistry)}, a salida taking the colour of its
     * name in {@code tunnelColors} (palette colour 0 for a name without one): for a tool whose ghosts join the circuit
     * with entradas of their own (a paste, see {@link cl.almejo.vsim.core.tunnel.Tunnels#colorsByName(
     * cl.almejo.vsim.core.document.CircuitDocument, java.util.Collection)}).
     */
    default void paintGhost(Graphics2D graphics, DocumentElement element, ComponentTypeRegistry registry,
                            Map<String, Integer> tunnelColors) {
        paintGhost(graphics, element, registry);
    }

    /**
     * A component chosen in the palette's world (a palette entry, a drop from the palette, a quick insert) just landed
     * in the circuit; {@code paletteId} is the entry it came from: a type id, or a preset's ({@code nand}). Pastes,
     * duplicates, undo and the AI do not call this. By default nothing listens (the canvas tells «Recientes»).
     */
    default void componentPlaced(String paletteId) {
    }

    /**
     * The user's current stroke for the shortcut catalog entry {@code id} ({@code edit.rotateClockwise}), read at the
     * moment of the key so a rebind applies at once; hosts without bindings answer the catalog's default.
     */
    default Optional<javax.swing.KeyStroke> shortcut(String id) {
        return cl.almejo.vsim.ui.shortcuts.ShortcutCatalog.find(id)
                .flatMap(cl.almejo.vsim.ui.shortcuts.ShortcutEntry::defaultStroke);
    }

    void repaint();

    void useDefaultTool();

    /**
     * Shows {@code cursor} over the canvas; while the view is being panned the canvas keeps MOVE and shows it after.
     */
    void setCursor(CanvasCursor cursor);

    void showContextMenu(Optional<DocumentElement> target, Point2D screenPosition);

    void configure(Component component);

    /** Edits the label of a component, or the text of a free text label. */
    void editLabel(DocumentElement element);

    /** Opens the inline editor for a new free text at {@code point}; confirming adds it (one undo step). */
    void addTextAt(GridPoint point);

    /** Edits in place the value of a Constante; by default what a double click did before: the configure dialog. */
    default void editValue(Component component) {
        configure(component);
    }

    /** Opens the content editor of a RAM or ROM; by default (hosts without one) the configure dialog. */
    default void editMemory(Component component) {
        configure(component);
    }

    /**
     * Enters the user component {@code component} is an instance of (spec §4.4: a double click on its body, Enter, the
     * «Entrar ↘» chip): its tab opens in the circuit's group. Hosts without tabs ignore it.
     */
    default void enterComponent(Component component) {
    }

    /** Shows {@code text} for a moment in the window's status line; hosts without one show nothing. */
    default void showNotice(String text) {
    }

    /** Opens the window of a Terminal (a double click on its screen); by default the configure dialog. */
    default void editTerminal(Component component) {
        configure(component);
    }

    /**
     * Whether {@code gridPosition} (grid units, like {@link CanvasMouseEvent#gridPosition()}) is on the ▾ / ▸ square
     * of the memory {@code component}, where a click folds or unfolds its content window; never by default (hosts
     * without memories).
     */
    default boolean memoryFoldToggleAt(Component component, Point2D gridPosition) {
        return false;
    }

    /**
     * M7: edits the value of a bus input pin starting from {@code startingValue} instead of the live one (a double
     * click puts back the value its first click toggled).
     */
    default void editValue(Component component, Value startingValue) {
        editValue(component);
    }

    /**
     * A plain click on {@code component}, a part that takes typing (a Teclado): the window captures the keyboard for
     * it (decision 5); by default (hosts without a capture) nothing happens.
     */
    default void captureKeyboard(Component component) {
    }

    /** The painter of {@code component} when it is a CPU part with buttons; empty otherwise. */
    default Optional<CpuButtonsPainter> cpuButtonsPainter(Component component) {
        return Optional.empty();
    }

    /** The painter of {@code component} when it has the listening controls on its face; empty otherwise. */
    default Optional<SoundControlsPainter> soundControlsPainter(Component component) {
        return Optional.empty();
    }

    /** The painter of {@code component} when a click on its face may choose something; empty otherwise. */
    default Optional<FaceChoicePainter> faceChoicePainter(Component component) {
        return Optional.empty();
    }

    /**
     * Shows the part of «Propiedades» that {@code section} names for {@code component}, already selected, bringing the
     * panel into sight; hosts without a right panel ignore it.
     */
    default void showInProperties(Component component, String section) {
    }

    /** A click on a button of a CPU part's face that works. */
    default void pressCpuButton(Component component, CpuButtonsFace.Control control) {
    }
}
