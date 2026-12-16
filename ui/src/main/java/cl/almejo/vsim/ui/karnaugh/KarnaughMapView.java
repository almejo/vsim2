package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.DrawnGroup;
import cl.almejo.vsim.core.logic.KarnaughGroup;
import cl.almejo.vsim.core.logic.KarnaughLayout;
import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.canvas.MarchingAnts;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * The Karnaugh map of one output (spec §3 steps 2 and 3): the variables in the corner, the Gray codes on the headers,
 * each cell's value large and its table row small. Hovering a cell lights its table row (through {@link HoverState})
 * and the row under the mouse in the table lights its cell. With groups on, the minimal cover is drawn as rounded
 * translucent rectangles in the palette colours, the explained group stronger; hovering a group explains it and a
 * click pins its explanation (another click, or a click outside every group, lets it go).
 * <p>
 * In the practice mode (spec §2, {@link PracticeModel#practising()}) the map shows the student's groups of the chosen
 * form instead, in drawing order, and never the solution. A drag from one cell to another draws the rectangle
 * covering both; dragging out of an edge goes on from the opposite edge (a wrap group). A click on a cell adds a
 * one-cell group, a click on a group selects it (the smallest under the pointer), a click off the cells clears the
 * selection, Ctrl+click on a corner adds the four corners, Supr deletes the selected group. From the keyboard the
 * arrows move a cell cursor, Shift+arrows stretch a rectangle from it (wrapping too), Enter adds it (only while the
 * keyboard is in use, else Enter is the wizard's «Siguiente») and Escape drops it, or else lets the selected group go
 * (with neither, Escape reaches the window). The selected group, the rectangle being drawn and the keyboard cursor are
 * outlined with marching ants (along their closed sides), which move only while something is outlined and the map
 * shows. The cells the form still needs get a dotted ring, the hinted cell a stronger one and the hinted group a dashed
 * outline. A map the student gave up on ({@link PracticeModel#givenUp}) keeps their groups drawn but is read-only: no
 * gestures, keys or selection. Colours are read from the theme at paint time.
 */
final class KarnaughMapView extends JComponent {

    static final int MINIMUM_CELL = 36;
    static final int MAXIMUM_CELL = 72;
    private static final int MARGIN = 8;
    static final int BASE_INSET = 4;
    /** The {@code half} of a map that shows the whole table. */
    static final int WHOLE = -1;
    private static final int INSET_STEP = 4;
    /** How often the ants step, like the canvas selection's. */
    private static final int ANTS_MILLISECONDS = 90;

    final KarnaughModel model;
    private final HoverState hover;
    final int output;
    final boolean showGroups;
    /**
     * {@link #WHOLE}, or the half of a 5-input table this map shows: the rows where the first input is 0 or 1, the
     * other four inputs on the map (one of the two side-by-side maps of {@link KarnaughMaps}).
     */
    private final int half;
    /** Preferencias ▸ «Animaciones»: with «No» the outlines stay still (no marching ants). */
    private final BooleanSupplier animations;
    private boolean followsPractice = true;
    private boolean compact;
    private final MarchingAnts ants = new MarchingAnts();
    private final KarnaughMapPainter painter = new KarnaughMapPainter(this);
    private final PracticeKeyboard keyboard = new PracticeKeyboard(this);
    private FrameTicker ticker = FrameTicker.swing(ANTS_MILLISECONDS);
    private BooleanSupplier showing = this::isShowing;
    /** The cell a mouse press started on (in practice), or null. */
    private KarnaughLayout.GridCell anchor;
    private boolean dragged;
    private DrawnGroup dragRectangle;
    KarnaughLayout.GridCell cursor = new KarnaughLayout.GridCell(0, 0);
    /** How far Shift+arrows stretched the rectangle from the cursor (rows, columns), or null when none is. */
    int[] stretch;
    /** Whether the keyboard is in use (the cursor is outlined) since the last mouse press. */
    boolean keyboardActive;

    KarnaughMapView(KarnaughModel model, HoverState hover, int output, boolean showGroups,
                    BooleanSupplier animations) {
        this(model, hover, output, showGroups, animations, WHOLE);
    }

    /** A map of half {@code half} of a 5-input table (0 or 1: the first input's value), or {@link #WHOLE}. */
    KarnaughMapView(KarnaughModel model, HoverState hover, int output, boolean showGroups,
                    BooleanSupplier animations, int half) {
        this.model = model;
        this.half = half;
        this.hover = hover;
        this.output = output;
        this.showGroups = showGroups;
        this.animations = animations;
        MouseAdapter mouse = new MapMouse();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addFocusListener(new MapFocus());
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                updateAnimation();
            }
        });
        keyboard.bindKeys();
        setOpaque(false);
        setFocusable(false);
    }

    /** Hover, press, drag and release go to the practice or the click of the map. */
    private final class MapMouse extends MouseAdapter {
        @Override
        public void mouseMoved(MouseEvent event) {
            pointAt(event.getPoint());
        }

        @Override
        public void mouseExited(MouseEvent event) {
            hover.setRow(-1);
        }

        @Override
        public void mousePressed(MouseEvent event) {
            if (editable()) {
                practicePress(event.getPoint(), (event.getModifiersEx() & InputEvent.CTRL_DOWN_MASK) != 0);
            } else if (!practising()) {
                clickAt(event.getPoint());
            }
        }

        @Override
        public void mouseDragged(MouseEvent event) {
            practiceDrag(event.getPoint());
        }

        @Override
        public void mouseReleased(MouseEvent event) {
            practiceRelease(event.getPoint());
        }
    }

    /** A map that loses the focus stops showing the keyboard's cursor. */
    private final class MapFocus extends FocusAdapter {
        @Override
        public void focusLost(FocusEvent event) {
            keyboardActive = false;
            stretch = null;
            updateAnimation();
            repaint();
        }
    }

    int output() {
        return output;
    }

    KarnaughLayout karnaughLayout() {
        return KarnaughLayout.of(model.inputCount() - firstInput());
    }

    /** The first input on the map: 0, or 1 on a half (the first input is the half's). */
    private int firstInput() {
        return half == WHOLE ? 0 : 1;
    }

    /** The table rows before this map's: 0, or on half 1 the rows where the first input is 0. */
    private int firstRow() {
        return half == WHOLE ? 0 : half << (model.inputCount() - 1);
    }

    /** The truth-table row shown at {@code (row, column)} of this map. */
    int tableRow(int row, int column) {
        return firstRow() + karnaughLayout().tableRow(row, column);
    }

    /** Where truth-table row {@code tableRow} sits on this map; empty when it is on the other half. */
    Optional<KarnaughLayout.GridCell> cellOf(int tableRow) {
        KarnaughLayout layout = karnaughLayout();
        int mapRow = tableRow - firstRow();
        if (mapRow < 0 || mapRow >= 1 << layout.inputCount()) {
            return Optional.empty();
        }
        return Optional.of(layout.cell(mapRow));
    }

    /** The name of input {@code mapInput} of this map (0 = its first). */
    String inputName(int mapInput) {
        return model.inputNames().get(firstInput() + mapInput);
    }

    /** The palette colour of VSim's group {@code index} of this map's output. */
    int groupColor(int index) {
        return model.colorIndex(output, index);
    }

    /** The ticker that moves the ants (a hand-driven one in tests). */
    void setTicker(FrameTicker newTicker) {
        ticker.stop();
        ticker = newTicker;
        updateAnimation();
    }

    /** What tells whether the map shows (tests, which have no screen, say so themselves). */
    void setShowingCheck(BooleanSupplier newShowing) {
        showing = newShowing;
    }

    /** Makes this map show VSim's groups even while practising (the small solution map beside the student's). */
    void showSolutionOnly() {
        followsPractice = false;
        refreshPractice();
    }

    /** Makes this map ask for the smallest cells (the small solution map of the practice). */
    void setCompact() {
        compact = true;
        revalidate();
    }

    /** Whether this map shows the student's groups and takes their gestures. */
    boolean practising() {
        return showGroups && followsPractice && model.practice().practising();
    }

    /**
     * Whether the student can draw on this map: practising, and not given up on this output in the chosen form (a map
     * given up keeps the student's groups drawn but takes no gestures, keys or selection).
     */
    boolean editable() {
        return practising() && !model.practice().givenUp(output, model.options().form());
    }

    /**
     * The model or the mode changed: the map takes the keyboard only while the student can draw on it, a gesture in
     * progress ends when that stops, and the ants run or stop.
     */
    void refreshPractice() {
        keyboard.fitCursor();
        boolean editable = editable();
        setFocusable(editable);
        if (!editable) {
            anchor = null;
            dragRectangle = null;
            stretch = null;
            keyboardActive = false;
        }
        updateAnimation();
        repaint();
    }

    /**
     * The groups drawn, in legend order (empty without groups or for a constant 0). On a half, a group whose term needs
     * the first input at the other value has no cells here, so every index stays its term's.
     */
    List<KarnaughGroup> groups() {
        if (!showGroups) {
            return List.of();
        }
        List<KarnaughGroup> groups = new ArrayList<>();
        KarnaughLayout layout = karnaughLayout();
        for (Term term : model.minimization().outputs().get(output).terms()) {
            groups.add(onThisMap(term).map(layout::group)
                    .orElseGet(() -> new KarnaughGroup(term, Set.of(), List.of())));
        }
        return groups;
    }

    /** {@code term} without the first input on a half, or empty when it lies on the other half. */
    private Optional<Term> onThisMap(Term term) {
        if (half == WHOLE) {
            return Optional.of(term);
        }
        long firstBit = 1L << (model.inputCount() - 1);
        if ((term.mask() & firstBit) != 0 && ((term.value() & firstBit) != 0) != (half == 1)) {
            return Optional.empty();
        }
        return Optional.of(new Term(term.mask() & ~firstBit, term.value() & ~firstBit));
    }

    /**
     * What the map draws as groups: the student's groups of the chosen form while practising, else VSim's (as
     * {@link #groups()}).
     */
    List<DrawnGroup> drawnGroups() {
        if (practising()) {
            return model.practice().groups(output, model.options().form());
        }
        return groups().stream().map(group -> new DrawnGroup(group.cells(), group.rectangles())).toList();
    }

    /** The rectangle being drawn by a drag or stretched from the keyboard, if any. */
    Optional<DrawnGroup> pendingRectangle() {
        if (dragRectangle != null) {
            return Optional.of(dragRectangle);
        }
        keyboard.fitCursor();
        if (stretch != null) {
            return Optional.of(rectangle(cursor, cursor.row() + stretch[0], cursor.column() + stretch[1]));
        }
        return Optional.empty();
    }

    /**
     * VSim's group drawn stronger (the one explained), outside the practice; none on the small solution map, which
     * explains nothing.
     */
    OptionalInt explainedGroup() {
        return followsPractice && hover.group() >= 0 ? OptionalInt.of(hover.group()) : OptionalInt.empty();
    }

    /** The keyboard's cell cursor. */
    KarnaughLayout.GridCell cursor() {
        return cursor;
    }

    double antsPhase() {
        return ants.phase();
    }

    /** The table row lit on the map (the row under the mouse here or in the table), if any. */
    OptionalInt highlightedRow() {
        return hover.row() >= 0 && hover.row() < model.rowCount() ? OptionalInt.of(hover.row()) : OptionalInt.empty();
    }

    /** The cell of the lit table row, when it is on this map. */
    Optional<KarnaughLayout.GridCell> highlightedCell() {
        OptionalInt row = highlightedRow();
        return row.isPresent() ? cellOf(row.getAsInt()) : Optional.empty();
    }

    /** Where the cells are for the current size: square cells, as large as fit, after the headers. */
    MapGeometry geometry() {
        KarnaughLayout layout = karnaughLayout();
        MapHeaders headers = headers();
        int available = Math.min((getWidth() - headers.leftSize() - 2 * MARGIN) / layout.columns(),
                (getHeight() - headers.topSize() - 2 * MARGIN) / layout.rows());
        int cell = Math.clamp(available, MINIMUM_CELL, MAXIMUM_CELL);
        return new MapGeometry(layout, MARGIN + headers.leftSize(), MARGIN + headers.topSize(), cell);
    }

    /** The Gray codes and the corner with the variable names, as the view's font needs room for them. */
    MapHeaders headers() {
        Font base = getFont() != null ? getFont() : new Font(Font.DIALOG, Font.PLAIN, 12);
        KarnaughLayout layout = karnaughLayout();
        return MapHeaders.of(getFontMetrics(base.deriveFont(Font.PLAIN, base.getSize2D())),
                getFontMetrics(base.deriveFont(Font.BOLD, base.getSize2D())), layout,
                variablesText(layout.columnVariables()), variablesText(layout.rowVariables()));
    }

    /** The names of {@code inputs} for the corner: joined when every one is a single letter, else with commas. */
    String variablesText(List<Integer> inputs) {
        List<String> names = new ArrayList<>();
        boolean allShort = true;
        for (int input : inputs) {
            String name = inputName(input).strip();
            names.add(name);
            allShort &= name.length() <= 1;
        }
        return String.join(allShort ? "" : ",", names);
    }

    @Override
    public Dimension getPreferredSize() {
        KarnaughLayout layout = karnaughLayout();
        MapHeaders headers = headers();
        if (compact) {
            return new Dimension(2 * MARGIN + headers.leftSize() + layout.columns() * MINIMUM_CELL,
                    2 * MARGIN + headers.topSize() + layout.rows() * MINIMUM_CELL);
        }
        int cell = (MINIMUM_CELL + MAXIMUM_CELL) / 2;
        return new Dimension(2 * MARGIN + headers.leftSize() + layout.columns() * cell + cell,
                2 * MARGIN + headers.topSize() + layout.rows() * cell + cell);
    }

    /** The mouse at {@code point}: lights its cell's row and, with groups, explains the group under it. */
    void pointAt(Point point) {
        MapGeometry geometry = geometry();
        OptionalInt mapRow = geometry.tableRowAt(point);
        hover.setRow(mapRow.isPresent() ? firstRow() + mapRow.getAsInt() : -1);
        if (showGroups && followsPractice && !practising()) {
            groupAt(geometry, point).ifPresent(hover::setGroup);
        }
    }

    /**
     * A click at {@code point}, with groups: pins the group under it (or lets it go), unpins outside every group. The
     * small solution map explains nothing, so it ignores clicks.
     */
    void clickAt(Point point) {
        if (!showGroups || !followsPractice) {
            return;
        }
        OptionalInt group = groupAt(geometry(), point);
        if (group.isPresent()) {
            hover.togglePin(group.getAsInt());
        } else {
            hover.unpin();
        }
    }

    /** The topmost group under {@code point}: groups are painted largest first, so the smallest one wins. */
    private OptionalInt groupAt(MapGeometry geometry, Point point) {
        if (!geometry.grid().contains(point)) {
            return OptionalInt.empty();
        }
        List<DrawnGroup> groups = drawnGroups();
        List<Integer> order = paintOrder(groups);
        for (int position = order.size() - 1; position >= 0; position--) {
            int index = order.get(position);
            for (Rectangle2D piece : geometry.pieces(groups.get(index), inset(position))) {
                if (piece.contains(point)) {
                    return OptionalInt.of(index);
                }
            }
        }
        return OptionalInt.empty();
    }

    /** Group indices in painting order: largest first, ties by index. */
    static List<Integer> paintOrder(List<DrawnGroup> groups) {
        List<Integer> order = new ArrayList<>();
        for (int index = 0; index < groups.size(); index++) {
            order.add(index);
        }
        order.sort(Comparator.comparingInt((Integer index) -> -groups.get(index).cells().size())
                .thenComparingInt(index -> index));
        return order;
    }

    /** A press while practising: Ctrl on a corner adds the corners, on a cell it starts a drag, elsewhere it clears. */
    private void practicePress(Point point, boolean control) {
        requestFocusInWindow();
        keyboardActive = false;
        stretch = null;
        MapGeometry geometry = geometry();
        anchor = null;
        dragRectangle = null;
        dragged = false;
        if (!geometry.grid().contains(point)) {
            model.practice().clearSelection();
        } else {
            KarnaughLayout.GridCell cell = new KarnaughLayout.GridCell(geometry.rowAt(point.y),
                    geometry.columnAt(point.x));
            if (control) {
                if (isCorner(cell)) {
                    karnaughLayout().corners().ifPresent(this::addGroup);
                }
            } else {
                anchor = cell;
            }
        }
        updateAnimation();
        repaint();
    }

    private void practiceDrag(Point point) {
        if (anchor == null || !editable()) {
            return;
        }
        MapGeometry geometry = geometry();
        int row = geometry.rowAt(point.y);
        int column = geometry.columnAt(point.x);
        if (row != anchor.row() || column != anchor.column()) {
            dragged = true;
        }
        if (dragged) {
            dragRectangle = rectangle(anchor, row, column);
            updateAnimation();
            repaint();
        }
    }

    /** The end of a drag adds its rectangle; a click selects the group under it or adds a one-cell group. */
    private void practiceRelease(Point point) {
        if (anchor == null || !editable()) {
            return;
        }
        KarnaughLayout.GridCell start = anchor;
        DrawnGroup drawn = dragRectangle;
        anchor = null;
        dragRectangle = null;
        if (dragged) {
            addGroup(drawn);
        } else {
            OptionalInt group = groupAt(geometry(), point);
            if (group.isPresent()) {
                model.practice().select(group.getAsInt());
            } else {
                addGroup(karnaughLayout().drawn(start.row(), start.column(), 1, 1));
            }
        }
        dragged = false;
        updateAnimation();
        repaint();
    }

    /** Adds a group of this map's output in the chosen form; the selection goes (the new group is not selected). */
    void addGroup(DrawnGroup group) {
        PracticeModel practice = model.practice();
        practice.clearSelection();
        practice.add(output, model.options().form(), group);
    }

    private boolean isCorner(KarnaughLayout.GridCell cell) {
        KarnaughLayout layout = karnaughLayout();
        return (cell.row() == 0 || cell.row() == layout.rows() - 1)
                && (cell.column() == 0 || cell.column() == layout.columns() - 1);
    }

    /**
     * The rectangle from {@code from} to the pointer cell {@code (row, column)}, which may lie past the map: past the
     * end the rectangle runs on over the edge, before the start its first cell moves to the other end; it never gets
     * larger than the map.
     */
    private DrawnGroup rectangle(KarnaughLayout.GridCell from, int row, int column) {
        KarnaughLayout layout = karnaughLayout();
        int[] rows = axis(layout.rows(), from.row(), row);
        int[] columns = axis(layout.columns(), from.column(), column);
        return layout.drawn(rows[0], columns[0], rows[1], columns[1]);
    }

    /** The first position and the span of the cyclic run from {@code anchor} to {@code pointer} on an axis. */
    private static int[] axis(int size, int anchor, int pointer) {
        int first = pointer >= anchor ? anchor : Math.floorMod(pointer, size);
        int span = Math.min(Math.abs(pointer - anchor) + 1, size);
        return new int[]{span == size ? 0 : first, span};
    }

    /** Whether the ants have something to outline: the selected group, a rectangle being drawn or the cursor. */
    private boolean outlining() {
        if (!editable()) {
            return false;
        }
        return pendingRectangle().isPresent() || keyboardActive || selectedHere().isPresent();
    }

    /** The selected group, when this map's output is the one shown (the selection belongs to it). */
    OptionalInt selectedHere() {
        if (model.selectedOutput() != output) {
            return OptionalInt.empty();
        }
        OptionalInt selected = model.practice().selected();
        if (selected.isPresent() && selected.getAsInt() >= drawnGroups().size()) {
            return OptionalInt.empty();
        }
        return selected;
    }

    /**
     * Starts the ants when something is outlined on a showing map and «Animaciones» is on, stops them otherwise (with
     * «No» the outline stays dashed and still; each step asks again, so the setting applies live).
     */
    void updateAnimation() {
        boolean wanted = outlining() && showing.getAsBoolean() && animations.getAsBoolean();
        if (wanted && !ticker.isRunning()) {
            ticker.start(this::antsTick);
        } else if (!wanted && ticker.isRunning()) {
            ticker.stop();
        }
    }

    private void antsTick() {
        updateAnimation();
        if (ticker.isRunning()) {
            ants.advance();
            repaint();
        }
    }

    /** Overlapping groups sit at different insets so every outline stays visible. */
    static int inset(int paintPosition) {
        return BASE_INSET + (paintPosition % 3) * INSET_STEP;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        painter.paint(graphics);
    }

    static String valueText(LogicValue value) {
        return KarnaughMapPainter.valueText(value);
    }

    /** Where the ring of an uncovered or hinted cell goes: a circle inside the cell. */
    static Rectangle ringBounds(Rectangle cell) {
        return KarnaughMapPainter.ringBounds(cell);
    }
}
