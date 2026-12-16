package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.DrawnGroup;
import cl.almejo.vsim.core.logic.KarnaughLayout;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.shortcuts.StandardKeys;

import javax.swing.JComponent;
import javax.swing.KeyStroke;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;

/**
 * The practice keyboard of a {@link KarnaughMapView}: binds the keys and moves the cursor and the stretched rectangle,
 * which stay in the view.
 */
final class PracticeKeyboard {

    private final KarnaughMapView view;

    PracticeKeyboard(KarnaughMapView view) {
        this.view = view;
    }

    void bindKeys() {
        bind("practiceUp", () -> moveCursor(-1, 0), StandardKeys.UP);
        bind("practiceDown", () -> moveCursor(1, 0), StandardKeys.DOWN);
        bind("practiceLeft", () -> moveCursor(0, -1), StandardKeys.LEFT);
        bind("practiceRight", () -> moveCursor(0, 1), StandardKeys.RIGHT);
        bind("practiceStretchUp", () -> stretchRectangle(-1, 0), StandardKeys.SHIFT_UP);
        bind("practiceStretchDown", () -> stretchRectangle(1, 0), StandardKeys.SHIFT_DOWN);
        bind("practiceStretchLeft", () -> stretchRectangle(0, -1), StandardKeys.SHIFT_LEFT);
        bind("practiceStretchRight", () -> stretchRectangle(0, 1), StandardKeys.SHIFT_RIGHT);
        // Enter adds only while the keyboard is in use (the cursor shows); after a click it reaches «Siguiente».
        bindKeys("practiceAdd", this::addKeyboardRectangle, () -> view.keyboardActive || view.stretch != null,
                StandardKeys.ENTER);
        bindKeys("practiceDelete", this::deleteSelected, () -> view.model.practice().selected().isPresent(),
                StandardKeys.DELETE, StandardKeys.BACK_SPACE);
        bindKeys("practiceCancel", this::cancelKeyboardRectangle,
                () -> view.stretch != null || view.model.practice().selected().isPresent(), StandardKeys.ESCAPE);
    }

    private void bind(String name, Runnable action, KeyStroke stroke) {
        view.getInputMap(JComponent.WHEN_FOCUSED).put(stroke, name);
        putAction(name, action, () -> true);
    }

    /** Binds {@code strokes} to {@code action}, on only while practising and {@code condition}. */
    private void bindKeys(String name, Runnable action, BooleanSupplier condition, KeyStroke... strokes) {
        for (KeyStroke stroke : strokes) {
            view.getInputMap(JComponent.WHEN_FOCUSED).put(stroke, name);
        }
        putAction(name, action, condition);
    }

    /**
     * Off outside the practice mode (and when there is nothing to do), so the keys reach the step and the window as
     * before: Escape still lets a pinned group go or closes the wizard.
     */
    private void putAction(String name, Runnable action, BooleanSupplier condition) {
        BooleanSupplier active = () -> view.editable() && condition.getAsBoolean();
        view.getActionMap().put(name, Actions.unnamed(active, () -> runKeyAction(active, action)));
    }

    private void runKeyAction(BooleanSupplier active, Runnable action) {
        if (active.getAsBoolean()) {
            view.keyboardActive = true;
            action.run();
            view.updateAnimation();
            view.repaint();
        }
    }

    private void moveCursor(int rowDelta, int columnDelta) {
        fitCursor();
        KarnaughLayout layout = view.karnaughLayout();
        view.stretch = null;
        view.cursor = new KarnaughLayout.GridCell(Math.floorMod(view.cursor.row() + rowDelta, layout.rows()),
                Math.floorMod(view.cursor.column() + columnDelta, layout.columns()));
    }

    private void stretchRectangle(int rowDelta, int columnDelta) {
        fitCursor();
        KarnaughLayout layout = view.karnaughLayout();
        if (view.stretch == null) {
            view.stretch = new int[2];
        }
        view.stretch[0] = Math.clamp(view.stretch[0] + rowDelta, 1 - layout.rows(), layout.rows() - 1);
        view.stretch[1] = Math.clamp(view.stretch[1] + columnDelta, 1 - layout.columns(), layout.columns() - 1);
    }

    /** Enter: adds the stretched rectangle, or the cursor's cell when none is stretched. */
    private void addKeyboardRectangle() {
        DrawnGroup group = view.pendingRectangle()
                .orElse(view.karnaughLayout().drawn(view.cursor.row(), view.cursor.column(), 1, 1));
        view.stretch = null;
        view.addGroup(group);
    }

    /** Esc: drops the stretched rectangle, else lets the selected group go (only then Esc reaches the window). */
    private void cancelKeyboardRectangle() {
        if (view.stretch != null) {
            view.stretch = null;
        } else {
            view.model.practice().clearSelection();
        }
    }

    /**
     * Fewer inputs make a smaller map while this view stays: a cursor left outside it goes back to the first cell and
     * the stretched rectangle goes.
     */
    void fitCursor() {
        KarnaughLayout layout = view.karnaughLayout();
        if (view.cursor.row() >= layout.rows() || view.cursor.column() >= layout.columns()) {
            view.cursor = new KarnaughLayout.GridCell(0, 0);
            view.stretch = null;
        }
    }

    private void deleteSelected() {
        OptionalInt selected = view.model.practice().selected();
        if (selected.isPresent()) {
            view.model.practice().remove(view.output, view.model.options().form(), selected.getAsInt());
        }
    }
}
