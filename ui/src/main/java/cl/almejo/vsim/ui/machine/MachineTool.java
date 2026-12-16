package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.LoopSide;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineText;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.ContentDeletion;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;
import cl.almejo.vsim.ui.shortcuts.StandardKeys;
import cl.almejo.vsim.ui.sticky.StickyCloseConfirmation;
import cl.almejo.vsim.ui.sticky.StickyPart;
import cl.almejo.vsim.ui.tools.CanvasCursor;
import cl.almejo.vsim.ui.tools.SelectionModifiers;

import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The drawing gestures of a machine's diagram (spec 2026-11-14 §1 «Drawing», the gestures agreed with the user):
 * <ul>
 * <li>a double click on empty space creates a state (the next free name {@code Sn}); on a state it edits its name,
 * on an arrow or its condition the condition, inline;</li>
 * <li>a drag from a state's centre moves it (the selected states together), one undo step per drag;</li>
 * <li>near a state's border the border lights up, and a drag from there to another state (or back into the same one,
 * a loop) makes an arrow, whose condition then opens inline;</li>
 * <li>a click selects a state, an arrow or a note, and the selection keys work as on the circuit
 * ({@link SelectionModifiers}): Mayús+click or Ctrl+click adds or takes it away, Mayús+drag moves the selection with
 * it, a drag on empty space selects what the rubber band encloses (adds it with Mayús or Ctrl, takes it away with
 * both), and the cursor shows the «+» or «−» a press would mean;</li>
 * <li>the palette's «Estado» places a state with a click, its «Transición» joins two states with a drag from anywhere
 * in the first; either is used once;</li>
 * <li>«Borrar» (Supr) deletes the selection ({@link ContentDeletion}); Esc drops a tool, a drag or the selection.</li>
 * <li>notes (hito 3): the palette's «Nota» (or the toolbar's «Nota adhesiva») sticks a yellow note with a click and
 * opens its text; a click selects a note, a drag moves it with the rest of the selection, a drag from its bottom-right
 * corner resizes it, a double click edits its text. Notes lie under the states and arrows, so those are hit
 * first. As on a circuit's note, its ✕ asks and deletes it, its «–» folds it into a small paper, and a click on a
 * folded note unfolds it (a drag moves it folded); each is one undo step.</li>
 * <li>free texts (like the circuit's «Texto»): the palette's «Texto» (or the toolbar's) opens an editor with a click
 * and adds the text when it is confirmed; a click selects a text, a drag moves it with the rest of the selection, a
 * double click (or F2) edits it. Texts lie under the states and arrows, over the notes.</li>
 * </ul>
 * Each edit goes through {@link MachineCanvas#edit}: one undo step of the circuit that belongs to the machine's tab.
 * The same edits are in the Editar menu ({@link #newStateAction()}, {@link #newTransitionAction()},
 * {@link #editTextAction()}), so «Acciones» finds them. EDT only.
 */
final class MachineTool implements MachineCanvas.Gestures, ContentDeletion {

    /** How far from a state's circle, on screen, the pointer still lights its border. */
    private static final double BORDER_BAND_PIXELS = 8;
    /** How far the pointer moves before a press becomes a drag, on screen. */
    private static final double DRAG_THRESHOLD_PIXELS = 4;
    /** Where a new state from the menu goes when the middle of the view is taken: this far to the right each time. */
    private static final double NEW_STATE_STEP = 2.5 * MachineDiagramGeometry.STATE_RADIUS;
    private static final int NEW_STATE_TRIES = 16;
    private static final String CANCEL = "machine-cancel";
    private static final String EDIT_TEXT = "machine-edit-text";

    /** What a press started. */
    private enum DragKind { MOVE, JOIN, BAND, RESIZE }

    /**
     * What a press grabbed: the one state, note or text pressed ({@code ""} when it was not one) and the ids that go
     * with it (the selection a move drags along).
     */
    private record Grabbed(String stateId, String noteId, String textId, Set<String> stateIds, Set<String> noteIds,
                           Set<String> textIds) {

        static final Grabbed NOTHING = only("", "", "");

        /** A press that drags only what it pressed. */
        static Grabbed only(String stateId, String noteId, String textId) {
            return new Grabbed(stateId, noteId, textId, Set.of(), Set.of(), Set.of());
        }

        /** A press that drags what it pressed with the whole selection. */
        static Grabbed withSelection(String stateId, String noteId, String textId, MachineSelection selection) {
            return new Grabbed(stateId, noteId, textId, selection.stateIds(), selection.noteIds(),
                    selection.textIds());
        }
    }

    /** A press and what it does while the button is down. */
    private static final class Drag {
        private final DragKind kind;
        private final Point2D pressed;
        private final DiagramPoint start;
        /** The state pressed (a move or a join), or "" when it was not one. */
        private final String stateId;
        /** The note pressed (a move or a resize), or "" when it was not one. */
        private final String noteId;
        /** The free text pressed (a move), or "" when it was not one. */
        private final String textId;
        private final Set<String> stateIds;
        private final Set<String> noteIds;
        private final Set<String> textIds;
        private DiagramPoint pointer;
        private boolean moved;

        private Drag(DragKind kind, Point2D pressed, DiagramPoint start, Grabbed grabbed) {
            this.kind = kind;
            this.pressed = pressed;
            this.start = start;
            this.pointer = start;
            this.stateId = grabbed.stateId();
            this.noteId = grabbed.noteId();
            this.textId = grabbed.textId();
            this.stateIds = Set.copyOf(grabbed.stateIds());
            this.noteIds = Set.copyOf(grabbed.noteIds());
            this.textIds = Set.copyOf(grabbed.textIds());
        }

        private double deltaX() {
            return pointer.x() - start.x();
        }

        private double deltaY() {
            return pointer.y() - start.y();
        }
    }

    private final MachineCanvas canvas;
    private final MachinePalette palette;
    private final MachineInlineEditor inline;
    /** Where a short reason goes when a gesture does nothing (the status line). */
    private final Consumer<String> notices;
    private final MachineSelection selection;
    private final Action newState;
    private final Action newTransition;
    private final Action editText;
    private StickyCloseConfirmation closeConfirmation = StickyCloseConfirmation.dialog();
    /** The note whose ✕ is under the pointer, drawn at full strength. */
    private Optional<String> closeHovered = Optional.empty();
    /** A plain press on a folded note: a release without moving unfolds it (a single click is enough). */
    private boolean unfoldOnRelease;
    /** The note a click has just unfolded: the second press of that double click is swallowed. */
    private Optional<String> justUnfolded = Optional.empty();
    private Optional<String> litState = Optional.empty();
    private Optional<Drag> drag = Optional.empty();
    /** What the selection keys held at the press make of a press on a state, an arrow or a note. */
    private SelectionModifiers.ElementPress elementPress = SelectionModifiers.ElementPress.PLAIN;
    /** What the band started at the press does with what it encloses (decided by the keys at the press). */
    private SelectionModifiers.BandMode bandMode = SelectionModifiers.BandMode.REPLACE;
    /** A Mayús press on a selected state or note: a release without moving takes it out of the selection. */
    private boolean removeOnRelease;
    /** The cursor shown now (tests read it: headless, the «+» and «−» cursors are the plain arrow). */
    private CanvasCursor cursor = CanvasCursor.DEFAULT;
    /** Where the pointer last moved over the diagram without a button, so a selection key can redo its cursor. */
    private Optional<Point> lastHover = Optional.empty();
    /** A press on a state that was already selected with others: a release without moving selects it alone. */
    private boolean aloneOnRelease;

    /** The diagram's key for {@link #editTextAction()}, as F2 is the circuit's «Etiqueta…». */
    private static final KeyStroke EDIT_TEXT_KEY = ShortcutCatalog.defaultStroke("edit.label");

    MachineTool(MachineCanvas canvas, MachinePalette palette, MachineInlineEditor inline,
                Consumer<String> notices) {
        this.notices = Objects.requireNonNull(notices, "notices");
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.palette = Objects.requireNonNull(palette, "palette");
        this.inline = Objects.requireNonNull(inline, "inline");
        this.selection = canvas.selection();
        newState = Actions.of(Messages.text("machine.action.newState"), this::addStateInView);
        newTransition = Actions.of(Messages.text("machine.action.newTransition"), this::joinSelectedStates);
        newTransition.putValue(Action.SHORT_DESCRIPTION, Messages.text("machine.action.newTransitionHint"));
        editText = Actions.of(Messages.text("machine.action.editText"), this::editSelectedText);
        editText.putValue(Action.SHORT_DESCRIPTION, Messages.text("machine.action.editTextHint"));
        editText.putValue(Actions.SHOWN_ACCELERATOR, EDIT_TEXT_KEY); // its Editar item says F2; the diagram runs it
    }

    /** Starts listening to the canvas; returns what stops it. */
    Runnable install() {
        MouseHandler mouse = new MouseHandler();
        canvas.addMouseListener(mouse);
        canvas.addMouseMotionListener(mouse);
        KeyAdapter keys = new SelectionKeys(mouse);
        canvas.addKeyListener(keys);
        canvas.showGestures(this);
        canvas.getInputMap(JComponent.WHEN_FOCUSED).put(StandardKeys.ESCAPE, CANCEL);
        canvas.getActionMap().put(CANCEL, Actions.unnamed(this::cancel));
        canvas.getInputMap(JComponent.WHEN_FOCUSED).put(EDIT_TEXT_KEY, EDIT_TEXT);
        canvas.getActionMap().put(EDIT_TEXT, editText);
        Runnable stopFollowing = selection.addListener(this::refreshActions);
        refreshActions();
        return () -> uninstall(stopFollowing, mouse, keys);
    }

    /** Takes back what {@link #install} put on the canvas: the selection's listener, the mouse, the keys. */
    private void uninstall(Runnable stopFollowing, MouseHandler mouse, KeyAdapter keys) {
        stopFollowing.run();
        canvas.removeMouseListener(mouse);
        canvas.removeMouseMotionListener(mouse);
        canvas.removeKeyListener(keys);
        canvas.showGestures(MachineCanvas.Gestures.NONE);
        canvas.getInputMap(JComponent.WHEN_FOCUSED).remove(StandardKeys.ESCAPE);
        canvas.getInputMap(JComponent.WHEN_FOCUSED).remove(EDIT_TEXT_KEY);
        canvas.getActionMap().remove(CANCEL);
        canvas.getActionMap().remove(EDIT_TEXT);
    }

    /** What asks before a note's ✕ deletes it (the circuit note's dialog; tests give a fake). */
    void useCloseConfirmation(StickyCloseConfirmation confirmation) {
        closeConfirmation = Objects.requireNonNull(confirmation, "confirmation");
    }

    /** Editar ▸ «Nuevo estado»: a state in the middle of the view (beside it when that place is taken). */
    Action newStateAction() {
        return newState;
    }

    /** Editar ▸ «Nueva transición»: an arrow from the first selected state to the second (or a loop on one). */
    Action newTransitionAction() {
        return newTransition;
    }

    /** Editar ▸ «Escribir el nombre, la condición o la nota» (F2 on the diagram): the selected one's editor. */
    Action editTextAction() {
        return editText;
    }

    /** The cursor the diagram shows now. */
    CanvasCursor cursor() {
        return cursor;
    }

    private void showCursor(CanvasCursor next) {
        cursor = next;
        canvas.setCursor(CircuitCanvas.awtCursor(next));
    }

    @Override
    public Optional<String> closeHoveredNote() {
        return closeHovered;
    }

    /** The state whose border is lit now: the pointer is near it, or an arrow being drawn points at it. */
    Optional<String> litState() {
        return litState;
    }

    @Override
    public Optional<StateMachine> preview() {
        return drag.filter(current -> current.moved
                        && (current.kind == DragKind.MOVE || current.kind == DragKind.RESIZE))
                .flatMap(current -> canvas.machine().map(machine -> dragged(machine, current)));
    }

    /** {@code machine} as the move or resize {@code current} leaves it. */
    private static StateMachine dragged(StateMachine machine, Drag current) {
        return current.kind == DragKind.RESIZE
                ? MachineEdits.withNoteResized(machine, current.noteId, current.deltaX(), current.deltaY())
                : MachineEdits.withMoved(machine, current.stateIds, current.noteIds, current.textIds,
                current.deltaX(), current.deltaY());
    }

    @Override
    public MachineDiagramPainter.Overlay overlay() {
        Optional<Drag> moving = drag.filter(current -> current.moved);
        return new MachineDiagramPainter.Overlay(litState,
                moving.filter(current -> current.kind == DragKind.JOIN).flatMap(this::pendingArrow),
                moving.filter(current -> current.kind == DragKind.BAND).map(MachineTool::band),
                bandMode == SelectionModifiers.BandMode.REMOVE);
    }

    @Override
    public boolean canDelete() {
        return !selection.isEmpty();
    }

    @Override
    public void delete() {
        Set<String> states = selection.stateIds();
        Set<String> transitions = selection.transitionIds();
        Set<String> notes = selection.noteIds();
        Set<String> texts = selection.textIds();
        if (canvas.edit(machine -> MachineEdits.without(machine, states, transitions, notes, texts))) {
            selection.clear();
        }
    }

    private void refreshActions() {
        int states = selection.stateIds().size();
        newTransition.setEnabled(selection.transitionIds().isEmpty() && selection.noteIds().isEmpty()
                && selection.textIds().isEmpty() && (states == 1 || states == 2));
        editText.setEnabled(selection.count() == 1);
    }

    private void addStateInView() {
        Optional<StateMachine> machine = canvas.machine();
        if (machine.isEmpty()) {
            return;
        }
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine.get());
        DiagramPoint place = canvas.toDiagram(new Point2D.Double(canvas.getWidth() / 2.0, canvas.getHeight() / 2.0));
        for (int attempt = 0; attempt < NEW_STATE_TRIES && isTaken(geometry, place); attempt++) {
            place = place.translated(NEW_STATE_STEP, 0);
        }
        addState(place);
    }

    private static boolean isTaken(MachineDiagramGeometry geometry, DiagramPoint place) {
        return geometry.stateHitAt(new Point2D.Double(place.x(), place.y()), MachineDiagramGeometry.STATE_RADIUS)
                .isPresent();
    }

    private void joinSelectedStates() {
        List<String> states = new ArrayList<>(selection.stateIds());
        if (states.isEmpty() || states.size() > 2) {
            return;
        }
        join(states.get(0), states.get(states.size() - 1), Optional.empty());
    }

    private void editSelectedText() {
        if (selection.count() != 1) {
            return;
        }
        if (!selection.stateIds().isEmpty()) {
            inline.editStateName(selection.stateIds().iterator().next());
        } else if (!selection.transitionIds().isEmpty()) {
            inline.editCondition(selection.transitionIds().iterator().next());
        } else if (!selection.noteIds().isEmpty()) {
            inline.editNote(selection.noteIds().iterator().next());
        } else {
            inline.editText(selection.textIds().iterator().next());
        }
    }

    /** Esc: drops the gesture under way, else the chosen tool (the toolbar's hand too), else the selection. */
    private void cancel() {
        if (drag.isPresent()) {
            drag = Optional.empty();
            canvas.repaint();
        } else if (canvas.putHandDown()) {
            return;
        } else if (palette.stateButton().isSelected() || palette.transitionButton().isSelected()
                || palette.noteButton().isSelected() || palette.textButton().isSelected()) {
            palette.clearTool();
        } else {
            selection.clear();
        }
    }

    /** The note's ✕: asks as a circuit note's does and, on «Despegar», deletes it in one undo step. */
    private void closeNote(MachineNote note) {
        if (closeConfirmation.confirm(canvas, new StickyText(note.text()).firstLine())) {
            canvas.edit(machine -> MachineEdits.without(machine, Set.of(), Set.of(), Set.of(note.id())));
            hoverCloseGone(note.id());
        }
    }

    private void hoverCloseGone(String noteId) {
        if (closeHovered.filter(noteId::equals).isPresent()) {
            closeHovered = Optional.empty();
        }
    }

    /** Folds the note {@code noteId} into its small paper, or unfolds it, in one undo step; whether it changed. */
    private boolean fold(String noteId, boolean folded) {
        hoverCloseGone(noteId);
        return canvas.edit(machine -> machine.withNote(noteId, note -> note.withFolded(folded)));
    }

    private void addState(DiagramPoint centre) {
        Optional<StateMachine> machine = canvas.machine();
        if (machine.isEmpty()) {
            return;
        }
        if (!MachineLimits.canAddState(machine.get())) {
            notices.accept(Messages.format("machine.limit.tooManyStates", MachineLimits.MAXIMUM_STATES));
            return;
        }
        if (canvas.edit(current -> MachineEdits.withNewState(current, centre))) {
            canvas.machine().map(MachineEdits::lastState).map(MachineState::id).ifPresent(selection::selectState);
        }
    }

    /** Sticks a new note with its top-left corner at {@code topLeft}, selects it and opens its text. */
    private void addNote(DiagramPoint topLeft) {
        if (canvas.edit(current -> MachineEdits.withNewNote(current, topLeft))) {
            canvas.machine().map(MachineEdits::lastNote).map(MachineNote::id).ifPresent(id -> {
                selection.selectNote(id);
                inline.editNote(id);
            });
        }
    }

    /** How big a note's resize corner is now, in diagram units (never smaller than a few pixels on screen). */
    private double resizeCorner() {
        return Math.max(MachineNotePainting.RESIZE_CORNER_PIXELS,
                canvas.toDiagramLength(MachineNotePainting.RESIZE_CORNER_PIXELS));
    }

    /** Makes the arrow {@code fromId} → {@code toId}, selects it and opens its condition. */
    private void join(String fromId, String toId, Optional<LoopSide> loopSide) {
        if (canvas.edit(machine -> MachineEdits.withNewTransition(machine, fromId, toId, loopSide))) {
            canvas.machine().map(MachineEdits::lastTransition).map(MachineTransition::id).ifPresent(id -> {
                selection.selectTransition(id);
                inline.editCondition(id);
            });
        }
    }

    /** The side of the start state the pointer is on: where a loop made now goes. */
    private static Optional<LoopSide> loopSideAt(StateMachine machine, Drag current) {
        return Optional.of(MachineDiagramGeometry.sideOf(MachineDiagramGeometry.of(machine).centre(current.stateId),
                asPoint(current.pointer)));
    }

    /**
     * The arrow being drawn: the loop a release would make while the pointer is back over the start state (its circle
     * or its border band), drawn where the real one goes; elsewhere a straight line from the state's border to the
     * pointer (hand test of hito 3, 2026-11-17).
     */
    private Optional<MachineDiagramGeometry.Arrow> pendingArrow(Drag current) {
        return canvas.machine().filter(machine -> machine.state(current.stateId).isPresent())
                .map(machine -> pendingArrowOn(machine, current));
    }

    /** {@link #pendingArrow} on {@code machine}, which has the start state: the loop, or the line to the pointer. */
    private MachineDiagramGeometry.Arrow pendingArrowOn(StateMachine machine, Drag current) {
        if (joinTarget(current).filter(current.stateId::equals).isPresent()) {
            StateMachine withLoop = MachineEdits.withNewTransition(machine, current.stateId, current.stateId,
                    loopSideAt(machine, current));
            return MachineDiagramGeometry.of(withLoop).arrow(MachineEdits.lastTransition(withLoop).id());
        }
        return straightArrowToPointer(machine, current);
    }

    /** A straight line from the start state's border (its centre, while inside it) to the pointer. */
    private static MachineDiagramGeometry.Arrow straightArrowToPointer(StateMachine machine, Drag current) {
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine);
        Point2D centre = geometry.centre(current.stateId);
        double distance = centre.distance(current.pointer.x(), current.pointer.y());
        double radius = geometry.radius(current.stateId);
        Point2D start = distance <= radius ? centre : new Point2D.Double(
                centre.getX() + (current.pointer.x() - centre.getX()) * radius / distance,
                centre.getY() + (current.pointer.y() - centre.getY()) * radius / distance);
        Point2D end = asPoint(current.pointer);
        return new MachineDiagramGeometry.Arrow("", MachineDiagramGeometry.ArrowKind.STRAIGHT,
                new Line2D.Double(start, end), start, end, start, end);
    }

    /** The state a release of the arrow {@code current} would join to: the one under the pointer, if any. */
    private Optional<String> joinTarget(Drag current) {
        return canvas.machine().flatMap(machine -> MachineDiagramGeometry.of(machine)
                        .stateHitAt(asPoint(current.pointer), borderBand(), canvas.drawingOrder(machine)))
                .map(MachineDiagramGeometry.StateHit::stateId);
    }

    private static Rectangle2D band(Drag current) {
        Rectangle2D band = new Rectangle2D.Double(current.start.x(), current.start.y(), 0, 0);
        band.add(current.pointer.x(), current.pointer.y());
        return band;
    }

    /** How far from a state's circle the border reaches now, in diagram units (a fixed width on screen). */
    private double borderBand() {
        return canvas.toDiagramLength(BORDER_BAND_PIXELS);
    }

    private static Point2D asPoint(DiagramPoint point) {
        return new Point2D.Double(point.x(), point.y());
    }

    /** {@code ids} with {@code id} added when it was missing, taken out when it was there. */
    private static Set<String> toggled(Set<String> ids, String id) {
        Set<String> result = new LinkedHashSet<>(ids);
        if (!result.remove(id)) {
            result.add(id);
        }
        return result;
    }

    /** {@code ids} with {@code id} added. */
    private static Set<String> with(Set<String> ids, String id) {
        Set<String> result = new LinkedHashSet<>(ids);
        result.add(id);
        return result;
    }

    /** {@code ids} without {@code id}. */
    private static Set<String> without(Set<String> ids, String id) {
        Set<String> result = new LinkedHashSet<>(ids);
        result.remove(id);
        return result;
    }

    private void light(Optional<String> stateId) {
        if (!stateId.equals(litState)) {
            litState = stateId;
            canvas.repaint();
        }
    }

    /** The mouse on the diagram: presses start a gesture, drags carry it, a release ends it. */
    private final class MouseHandler extends MouseAdapter {

        @Override
        public void mouseMoved(MouseEvent event) {
            lastHover = Optional.of(event.getPoint());
            hover(event.getPoint(), event.isShiftDown(), event.isControlDown());
        }

        /** Shift or Ctrl pressed or released with the pointer standing still: the cursor shows what a press does. */
        void keysChanged(boolean shiftDown, boolean controlDown) {
            if (drag.isEmpty()) {
                lastHover.ifPresent(point -> hover(point, shiftDown, controlDown));
            }
        }

        /**
         * The pointer over {@code screenPoint} with these keys: lights the border a drag would draw an arrow from and
         * shows the cursor of what a press would do (with a selection key, the «+» or «−» of the circuit).
         */
        private void hover(Point screenPoint, boolean shiftDown, boolean controlDown) {
            Optional<StateMachine> machine = canvas.machine();
            if (canvas.isNavigating()) { // the hand's or the zoom tool's cursor stays, nothing lights up
                light(Optional.empty());
                return;
            }
            if (machine.isEmpty()) {
                return;
            }
            DiagramPoint point = canvas.toDiagram(screenPoint);
            if (palette.textButton().isSelected()) { // the circuit's «Texto» shows the text cursor, nothing lights up
                light(Optional.empty());
                canvas.setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
                return;
            }
            MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine.get());
            Optional<MachineDiagramGeometry.StateHit> hit = geometry.stateHitAt(asPoint(point), borderBand(),
                    canvas.drawingOrder(machine.get()));
            boolean joining = palette.transitionButton().isSelected();
            boolean selecting = selectionKeysApply(shiftDown, controlDown);
            Optional<MachineDiagramGeometry.StateHit> lit = hit.filter(found -> joining
                    || !selecting && found.part() == MachineDiagramGeometry.StatePart.BORDER);
            light(lit.map(MachineDiagramGeometry.StateHit::stateId));
            Optional<MachineNotePainting.NoteHit> note = hit.isPresent() || textUnder(machine.get(), point).isPresent()
                    ? Optional.empty() : noteUnder(machine.get(), point);
            hoverClose(note.filter(found -> found.part() == StickyPart.CLOSE)
                    .map(found -> found.note().id()));
            if (selecting && note.filter(found -> found.part() == StickyPart.CLOSE
                    || found.part() == StickyPart.FOLD).isEmpty()) {
                showCursor(SelectionModifiers.hoverCursor(shiftDown, controlDown,
                        selectedUnder(machine.get(), geometry, point, hit, note)));
                return;
            }
            showCursor(lit.isPresent() ? CanvasCursor.CROSSHAIR
                    : hit.isPresent() || textUnder(machine.get(), point).isPresent() ? CanvasCursor.MOVE
                    : noteCursor(note, point));
        }

        /** Whether these keys make a press a selection change: always but while a palette tool is chosen. */
        private boolean selectionKeysApply(boolean shiftDown, boolean controlDown) {
            return SelectionModifiers.changesSelection(shiftDown, controlDown)
                    && !palette.transitionButton().isSelected() && !palette.stateButton().isSelected()
                    && !palette.noteButton().isSelected() && !palette.textButton().isSelected();
        }

        /** Whether the state, arrow or note under {@code point} is selected; empty over empty space. */
        private Optional<Boolean> selectedUnder(StateMachine machine, MachineDiagramGeometry geometry,
                                                DiagramPoint point, Optional<MachineDiagramGeometry.StateHit> hit,
                                                Optional<MachineNotePainting.NoteHit> note) {
            if (hit.isPresent()) {
                return Optional.of(selection.containsState(hit.get().stateId()));
            }
            Optional<String> arrow = canvas.transitionAt(machine, geometry, asPoint(point));
            if (arrow.isPresent()) {
                return Optional.of(selection.containsTransition(arrow.get()));
            }
            Optional<MachineText> text = textUnder(machine, point);
            if (text.isPresent()) {
                return Optional.of(selection.containsText(text.get().id()));
            }
            return note.map(found -> selection.containsNote(found.note().id()));
        }

        /** The free text under {@code point}, unless an arrow is there or a palette tool is chosen. */
        private Optional<MachineText> textUnder(StateMachine machine, DiagramPoint point) {
            Point2D at = asPoint(point);
            if (palette.noteButton().isSelected() || canvas.transitionAt(machine, MachineDiagramGeometry.of(machine),
                    at).isPresent()) {
                return Optional.empty();
            }
            return MachineTextPainting.textAt(machine, at);
        }

        /** The note and its part under {@code point}, unless an arrow is there or the palette's note is chosen. */
        private Optional<MachineNotePainting.NoteHit> noteUnder(StateMachine machine, DiagramPoint point) {
            Point2D at = asPoint(point);
            if (palette.noteButton().isSelected() || canvas.transitionAt(machine, MachineDiagramGeometry.of(machine),
                    at).isPresent()) {
                return Optional.empty();
            }
            return MachineNotePainting.partAt(machine, at, canvas.viewport().zoom());
        }

        /**
         * The cursor over a note, as over a circuit's: the hand on its ✕ and «–», resizing on its corner, moving
         * elsewhere on it, the arrow off notes.
         */
        private CanvasCursor noteCursor(Optional<MachineNotePainting.NoteHit> note, DiagramPoint point) {
            return note.map(found -> switch (found.part()) {
                case CLOSE, FOLD -> CanvasCursor.HAND;
                default -> MachineNotePainting.onResizeCorner(found.note(), asPoint(point), resizeCorner())
                        ? CanvasCursor.RESIZE_SOUTH_EAST : CanvasCursor.MOVE;
            }).orElse(CanvasCursor.DEFAULT);
        }

        private void hoverClose(Optional<String> noteId) {
            if (!noteId.equals(closeHovered)) {
                closeHovered = noteId;
                canvas.repaint();
            }
        }

        @Override
        public void mouseExited(MouseEvent event) {
            lastHover = Optional.empty();
            hoverClose(Optional.empty());
            if (drag.isEmpty()) {
                light(Optional.empty());
            }
        }

        @Override
        public void mousePressed(MouseEvent event) {
            Optional<StateMachine> machine = canvas.machine();
            if (!SwingUtilities.isLeftMouseButton(event) || machine.isEmpty() || canvas.isNavigating()) {
                return;
            }
            DiagramPoint point = diagramPoint(event);
            Point2D at = asPoint(point);
            MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine.get());
            boolean selecting = selectionKeysApply(event.isShiftDown(), event.isControlDown());
            rememberSelectionKeys(event, selecting);
            if (consumeUnfoldDoubleClick(event, machine.get(), at)) {
                return;
            }
            if (event.getClickCount() >= 2) {
                doubleClick(machine.get(), geometry, point);
                return;
            }
            if (addNoteOrTextOnPress(point)) {
                return;
            }
            Optional<MachineDiagramGeometry.StateHit> hit = geometry.stateHitAt(at, borderBand(),
                    canvas.drawingOrder(machine.get()));
            if (palette.stateButton().isSelected()) {
                if (hit.isEmpty()) {
                    palette.clearTool();
                    addState(point);
                }
                return;
            }
            if (hit.isPresent() && (palette.transitionButton().isSelected()
                    || !selecting && hit.get().part() == MachineDiagramGeometry.StatePart.BORDER)) {
                startDrag(DragKind.JOIN, event, point, Grabbed.only(hit.get().stateId(), "", ""));
                return;
            }
            if (hit.isPresent()) {
                pressState(event, point, hit.get().stateId());
                return;
            }
            pressOutsideStates(event, machine.get(), geometry, point);
        }

        /** Keeps what the selection keys mean at the press ({@code selecting}: they apply); clears release flags. */
        private void rememberSelectionKeys(MouseEvent event, boolean selecting) {
            elementPress = selecting ? SelectionModifiers.elementPress(event.isShiftDown(), event.isControlDown())
                    : SelectionModifiers.ElementPress.PLAIN;
            bandMode = SelectionModifiers.bandMode(event.isShiftDown(), event.isControlDown());
            removeOnRelease = false;
            aloneOnRelease = false;
            unfoldOnRelease = false;
        }

        /**
         * Forgets that the last click unfolded a note; when this press is the second of a double click whose first
         * click did, it does nothing.
         *
         * @return {@code true} for that second press, which {@code mousePressed} then stops on
         */
        private boolean consumeUnfoldDoubleClick(MouseEvent event, StateMachine machine, Point2D at) {
            Optional<String> unfoldedByTheFirstClick = justUnfolded;
            justUnfolded = Optional.empty();
            return event.getClickCount() >= 2 && unfoldedByTheFirstClick.isPresent()
                    && MachineNotePainting.noteAt(machine, at).map(MachineNote::id)
                    .equals(unfoldedByTheFirstClick);
        }

        /**
         * With the palette's «Nota» or «Texto» chosen, adds one at the press and puts the tool away.
         *
         * @return {@code true} when one was added, so {@code mousePressed} stops on it
         */
        private boolean addNoteOrTextOnPress(DiagramPoint point) {
            if (palette.noteButton().isSelected()) {
                palette.clearTool();
                addNote(point);
                return true;
            }
            if (palette.textButton().isSelected()) {
                palette.clearTool();
                inline.addText(point);
                return true;
            }
            return false;
        }

        /** A press that hit no state: an arrow, a free text, a note, else the start of a rubber band. */
        private void pressOutsideStates(MouseEvent event, StateMachine machine, MachineDiagramGeometry geometry,
                                        DiagramPoint point) {
            Point2D at = asPoint(point);
            Optional<String> arrow = canvas.transitionAt(machine, geometry, at);
            if (arrow.isPresent()) {
                pressTransition(arrow.get());
                return;
            }
            Optional<MachineText> text = MachineTextPainting.textAt(machine, at);
            if (text.isPresent()) {
                pressText(event, point, text.get());
                return;
            }
            Optional<MachineNotePainting.NoteHit> note = MachineNotePainting.partAt(machine, at,
                    canvas.viewport().zoom());
            if (note.isPresent()) {
                switch (note.get().part()) {
                    case CLOSE -> closeNote(note.get().note());
                    case FOLD -> fold(note.get().note().id(), true);
                    default -> pressNote(event, point, note.get().note());
                }
                return;
            }
            if (bandMode == SelectionModifiers.BandMode.REPLACE) {
                selection.clear();
            }
            startDrag(DragKind.BAND, event, point, Grabbed.NOTHING);
            showCursor(SelectionModifiers.bandCursor(bandMode));
        }

        @Override
        public void mouseDragged(MouseEvent event) {
            if (drag.isEmpty()) {
                return;
            }
            Drag current = drag.get();
            current.pointer = diagramPoint(event);
            current.moved |= current.pressed.distance(event.getPoint()) >= DRAG_THRESHOLD_PIXELS;
            if (current.kind == DragKind.JOIN) {
                litState = joinTarget(current).or(() -> Optional.of(current.stateId));
            }
            canvas.repaint();
        }

        @Override
        public void mouseReleased(MouseEvent event) {
            if (drag.isEmpty()) {
                return;
            }
            Drag current = drag.get();
            current.pointer = diagramPoint(event);
            drag = Optional.empty();
            switch (current.kind) {
                case MOVE -> releaseMove(current);
                case JOIN -> releaseJoin(current);
                case BAND -> releaseBand(current);
                case RESIZE -> releaseResize(current);
            }
            if (current.kind == DragKind.BAND) {
                lastHover = Optional.of(event.getPoint());
                hover(event.getPoint(), event.isShiftDown(), event.isControlDown());
            }
            canvas.repaint();
        }

        private void doubleClick(StateMachine machine, MachineDiagramGeometry geometry, DiagramPoint point) {
            drag = Optional.empty();
            Point2D at = asPoint(point);
            Optional<String> state = geometry.stateAt(at, canvas.drawingOrder(machine));
            if (state.isPresent()) {
                inline.editStateName(state.get());
                return;
            }
            Optional<String> arrow = canvas.transitionAt(machine, geometry, at);
            if (arrow.isPresent()) {
                inline.editCondition(arrow.get());
                return;
            }
            Optional<MachineText> text = MachineTextPainting.textAt(machine, at);
            if (text.isPresent()) {
                selection.selectText(text.get().id());
                inline.editText(text.get().id());
                return;
            }
            Optional<MachineNote> note = MachineNotePainting.noteAt(machine, at);
            if (note.isPresent()) {
                selection.selectNote(note.get().id());
                if (note.get().folded()) {
                    fold(note.get().id(), false);
                } else {
                    inline.editNote(note.get().id());
                }
                return;
            }
            addState(point);
        }

        /**
         * A press on a state's body (or, with a selection key, anywhere on it): Ctrl toggles it; Mayús adds it (or
         * marks it to go on a click) and drags the selection; plain selects it and drags.
         */
        private void pressState(MouseEvent event, DiagramPoint point, String stateId) {
            if (elementPress == SelectionModifiers.ElementPress.TOGGLE) {
                selection.set(toggled(selection.stateIds(), stateId), selection.transitionIds(), selection.noteIds(),
                        selection.textIds());
                return;
            }
            if (elementPress == SelectionModifiers.ElementPress.TOGGLE_OR_DRAG) {
                if (selection.containsState(stateId)) {
                    removeOnRelease = true;
                } else {
                    selection.set(with(selection.stateIds(), stateId), selection.transitionIds(),
                            selection.noteIds(), selection.textIds());
                }
            } else if (selection.containsState(stateId)) {
                aloneOnRelease = selectedCount() > 1;
            } else {
                selection.selectState(stateId);
            }
            startDrag(DragKind.MOVE, event, point, Grabbed.withSelection(stateId, "", "", selection));
        }

        /**
         * A press on a note: its corner resizes it; elsewhere it is selected and moves. The selection keys work as on
         * a state ({@link #pressState}).
         */
        private void pressNote(MouseEvent event, DiagramPoint point, MachineNote note) {
            boolean plain = elementPress == SelectionModifiers.ElementPress.PLAIN;
            if (plain && MachineNotePainting.onResizeCorner(note, asPoint(point), resizeCorner())) {
                selection.selectNote(note.id());
                startDrag(DragKind.RESIZE, event, point, Grabbed.only("", note.id(), ""));
                return;
            }
            if (elementPress == SelectionModifiers.ElementPress.TOGGLE) {
                selection.set(selection.stateIds(), selection.transitionIds(), toggled(selection.noteIds(), note.id()),
                        selection.textIds());
                return;
            }
            if (!plain) {
                if (selection.containsNote(note.id())) {
                    removeOnRelease = true;
                } else {
                    selection.set(selection.stateIds(), selection.transitionIds(),
                            with(selection.noteIds(), note.id()), selection.textIds());
                }
                startDrag(DragKind.MOVE, event, point, Grabbed.withSelection("", note.id(), "", selection));
                return;
            }
            if (selection.containsNote(note.id())) {
                aloneOnRelease = selectedCount() > 1;
            } else {
                selection.selectNote(note.id());
            }
            unfoldOnRelease = note.folded();
            startDrag(DragKind.MOVE, event, point, Grabbed.withSelection("", note.id(), "", selection));
        }

        /**
         * A press on a free text: it is selected and moves (with the rest of the selection when it was already part of
         * it). The selection keys work as on a state ({@link #pressState}).
         */
        private void pressText(MouseEvent event, DiagramPoint point, MachineText text) {
            String textId = text.id();
            if (elementPress == SelectionModifiers.ElementPress.TOGGLE) {
                selection.set(selection.stateIds(), selection.transitionIds(), selection.noteIds(),
                        toggled(selection.textIds(), textId));
                return;
            }
            if (elementPress == SelectionModifiers.ElementPress.TOGGLE_OR_DRAG) {
                if (selection.containsText(textId)) {
                    removeOnRelease = true;
                } else {
                    selection.set(selection.stateIds(), selection.transitionIds(), selection.noteIds(),
                            with(selection.textIds(), textId));
                }
            } else if (selection.containsText(textId)) {
                aloneOnRelease = selectedCount() > 1;
            } else {
                selection.selectText(textId);
            }
            startDrag(DragKind.MOVE, event, point, Grabbed.withSelection("", "", textId, selection));
        }

        private int selectedCount() {
            return selection.count();
        }

        /** A press on an arrow selects it; with a selection key it toggles it (arrows are never dragged). */
        private void pressTransition(String transitionId) {
            if (elementPress == SelectionModifiers.ElementPress.PLAIN) {
                selection.selectTransition(transitionId);
                return;
            }
            selection.set(selection.stateIds(), toggled(selection.transitionIds(), transitionId),
                    selection.noteIds(), selection.textIds());
        }

        private void startDrag(DragKind kind, MouseEvent event, DiagramPoint point, Grabbed grabbed) {
            drag = Optional.of(new Drag(kind, event.getPoint(), point, grabbed));
        }

        private void releaseMove(Drag current) {
            if (current.moved) {
                canvas.edit(machine -> dragged(machine, current));
                return;
            }
            if (removeOnRelease) {
                selection.set(without(selection.stateIds(), current.stateId), selection.transitionIds(),
                        without(selection.noteIds(), current.noteId), without(selection.textIds(), current.textId));
                return;
            }
            if (unfoldOnRelease && fold(current.noteId, false)) {
                justUnfolded = Optional.of(current.noteId);
            }
            if (aloneOnRelease && !current.stateId.isEmpty()) {
                selection.selectState(current.stateId);
            } else if (aloneOnRelease && !current.textId.isEmpty()) {
                selection.selectText(current.textId);
            } else if (aloneOnRelease) {
                selection.selectNote(current.noteId);
            }
        }

        /** The note takes the size the corner was dragged to, as one undo step. */
        private void releaseResize(Drag current) {
            if (current.moved) {
                canvas.edit(machine -> dragged(machine, current));
            }
        }

        /** An arrow to the state under the pointer (a loop when it is the same); a click on a border selects. */
        private void releaseJoin(Drag current) {
            light(Optional.empty());
            if (!current.moved) {
                if (!palette.transitionButton().isSelected()) {
                    selection.selectState(current.stateId);
                }
                return;
            }
            Optional<String> target = joinTarget(current);
            if (target.isPresent()) {
                palette.clearTool();
                join(current.stateId, target.get(), current.stateId.equals(target.get())
                        ? canvas.machine().flatMap(machine -> loopSideAt(machine, current)) : Optional.empty());
            }
        }

        /** Selects what the band encloses: instead of the selection, added to it or taken out of it. */
        private void releaseBand(Drag current) {
            if (!current.moved) {
                return;
            }
            Optional<StateMachine> machine = canvas.machine();
            if (machine.isEmpty()) {
                return;
            }
            Rectangle2D band = band(current);
            MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine.get());
            Set<String> states = new LinkedHashSet<>();
            Set<String> transitions = new LinkedHashSet<>();
            Set<String> notes = new LinkedHashSet<>();
            Set<String> texts = new LinkedHashSet<>();
            for (MachineState state : machine.get().states()) {
                if (SelectionModifiers.encloses(band, geometry.circle(state.id()).getBounds2D())) {
                    states.add(state.id());
                }
            }
            for (MachineTransition transition : machine.get().transitions()) {
                if (SelectionModifiers.encloses(band, geometry.arrow(transition.id()).path().getBounds2D())) {
                    transitions.add(transition.id());
                }
            }
            for (MachineNote note : machine.get().notes()) {
                if (SelectionModifiers.encloses(band, MachineNotePainting.paperOf(note))) {
                    notes.add(note.id());
                }
            }
            for (MachineText text : machine.get().texts()) {
                if (SelectionModifiers.encloses(band, MachineTextPainting.box(text))) {
                    texts.add(text.id());
                }
            }
            selection.set(SelectionModifiers.combine(bandMode, selection.stateIds(), states),
                    SelectionModifiers.combine(bandMode, selection.transitionIds(), transitions),
                    SelectionModifiers.combine(bandMode, selection.noteIds(), notes),
                    SelectionModifiers.combine(bandMode, selection.textIds(), texts));
        }

        private DiagramPoint diagramPoint(MouseEvent event) {
            return canvas.toDiagram(event.getPoint());
        }
    }

    /** Shift and Ctrl pressed or released over the diagram: the cursor follows, as on the circuit. */
    private static final class SelectionKeys extends KeyAdapter {

        private final MouseHandler mouse;

        private SelectionKeys(MouseHandler mouse) {
            this.mouse = mouse;
        }

        @Override
        public void keyPressed(KeyEvent event) {
            changed(event, true);
        }

        @Override
        public void keyReleased(KeyEvent event) {
            changed(event, false);
        }

        /** The keys held after {@code event} (the changed key from the event itself: some platforms lag). */
        private void changed(KeyEvent event, boolean pressed) {
            int keyCode = event.getKeyCode();
            if (keyCode != KeyEvent.VK_SHIFT && keyCode != KeyEvent.VK_CONTROL) {
                return;
            }
            mouse.keysChanged(keyCode == KeyEvent.VK_SHIFT ? pressed : event.isShiftDown(),
                    keyCode == KeyEvent.VK_CONTROL ? pressed : event.isControlDown());
        }
    }
}
