package cl.almejo.vsim.ui.lens;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.KeyDispatchers;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ScreenOverlay;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.shortcuts.KeyBindings;
import cl.almejo.vsim.ui.shortcuts.KeyCodes;
import cl.almejo.vsim.ui.shortcuts.KeyNames;
import cl.almejo.vsim.ui.toolbar.SplitButton;
import cl.almejo.vsim.ui.toolbar.SplitButtonMode;
import cl.almejo.vsim.ui.whatsnew.NewsTargets;
import cl.almejo.vsim.ui.window.ContentSlot;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.MenuSlots;

import javax.swing.Action;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Graphics2D;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The accessibility lens of one editor view: an enlarged circle of the circuit around the pointer, like a screen
 * magnifier, painted from the real scene of the pane under the pointer ({@link LensPainter}). One action turns it on
 * and off: Ver ▸ «Lupa», the toolbar button's main part and the key of {@value #SHORTCUT} (by default the key under
 * Esc, left of 1, with no modifier: ` or º; rebindable; it only acts with the focus in a canvas pane, and not while
 * a Keyboard or Terminal part has the keyboard). Each physical
 * press toggles it once: the key repeating while held is taken by a key hook before anybody else sees it (the canvas
 * binding and the key echo of «Mostrar los atajos que se usan» included). It is purely visual: no tool, cursor,
 * selection or document changes, no undo step. Being on is never saved. {@link #dispose()} takes back everything.
 *
 * <p>The toolbar button right after «Mirar adentro»'s eye is a {@link SplitButton}: its main part is «Lupa» (the same
 * action as the menu item and the key) and its ▾ picks the magnification (2×, 4×, 8×; 4× by default). The
 * magnification is saved in the preferences and shared by every view; being on is never saved.
 */
public final class LensFeatures {

    /** The catalog id of the key that turns the lens on and off. */
    public static final String SHORTCUT = "view.lens";

    /** The id the ▾'s choice is saved under ({@code splitButton.lens.zoom}). */
    static final String ZOOM_PREFERENCE = "lens.zoom";

    /** The modifiers a key stroke of the keyboard can hold (mouse buttons left out). */
    private static final int KEYBOARD_MODIFIERS = InputEvent.SHIFT_DOWN_MASK | InputEvent.CTRL_DOWN_MASK
            | InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK | InputEvent.ALT_GRAPH_DOWN_MASK;

    /**
     * A press of the key this soon after its release is the key repeating, not a new press: some systems repeat a
     * held key as release and press pairs (with the same time, or a few milliseconds apart), and nobody presses a key
     * again this fast.
     */
    static final long REPEAT_GAP_MILLISECONDS = 50;

    /** Where a view hears that its window stopped being the active one; the returned runnable stops listening. */
    @FunctionalInterface
    interface WindowDeactivations {

        Runnable watch(EditorView view, Runnable whenDeactivated);
    }

    /** Where the pointer is over a pane now, if it is (the lens turned on shows at once, with no move first). */
    @FunctionalInterface
    interface PointerLocations {

        Optional<Point> over(JComponent pane);
    }

    private final PointerLocations pointerLocations;
    private final EditorView view;
    private final KeyBindings keyBindings;
    private final KeyDispatchers dispatchers;
    private final LensState<JComponent> state = new LensState<>();
    private final Action toggle;
    private final Runnable menuRemover;
    private final KeyEventDispatcher keyHook = this::keyEvent;
    private final Runnable shortcutRemover;
    private final AppPreferences preferences;
    private final SplitButton button;
    private final Runnable toolbarRemover;
    private final Runnable preferenceFollower = this::followPreferences;
    private final Runnable paneRemover;
    private final Runnable contentWatchRemover;
    /** What the view shows instead of its panes, when it does (a machine's diagram), and its pointer's removal. */
    private Optional<LensSurface> content = Optional.empty();
    private Runnable contentRemover = () -> { };
    private final Runnable deactivationRemover;
    /** The lens's key while it is down (its code as {@link KeyCodes#of} gives it): another press is a repeat. */
    private OptionalInt keyDown = OptionalInt.empty();
    /** The lens's key's last release, to tell a repeat's release and press pair from a new press. */
    private Optional<KeyRelease> lastRelease = Optional.empty();
    private boolean disposed;

    public LensFeatures(EditorView view) {
        this(view, KeyDispatchers.focusManager(), LensFeatures::watchTheActiveWindow);
    }

    /** With the key hooks and the window watch of a test. */
    LensFeatures(EditorView view, KeyDispatchers dispatchers, WindowDeactivations deactivations) {
        this(view, dispatchers, deactivations, LensFeatures::pointerOver);
    }

    /** With, besides, where the pointer is over a pane (a test says it; the real one asks the pane). */
    LensFeatures(EditorView view, KeyDispatchers dispatchers, WindowDeactivations deactivations,
                 PointerLocations pointerLocations) {
        this.pointerLocations = Objects.requireNonNull(pointerLocations, "pointerLocations");
        this.view = Objects.requireNonNull(view, "view");
        this.keyBindings = new KeyBindings(view.services().preferences());
        this.dispatchers = Objects.requireNonNull(dispatchers, "dispatchers");
        this.toggle = Actions.of(Messages.text("action.lens"), () -> setOn(!state.isOn()));
        toggle.putValue(Action.SELECTED_KEY, false);
        Icons.install(toggle, LensIcons.LENS);
        this.preferences = view.services().preferences();
        JCheckBoxMenuItem menuItem = new JCheckBoxMenuItem(toggle);
        menuItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("lens.searchTerms"));
        this.menuRemover = MenuSlots.add(view, MenuSlot.LENS, menuItem);
        this.button = SplitButton.forToggle(ZOOM_PREFERENCE, Messages.text("lens.zoomMenuTitle"), zoomModes(),
                preferences, toggle, String.valueOf((int) LensState.DEFAULT_FACTOR));
        state.setFactor(factorOf(button.mode()));
        state.setShape(preferences.lensShape());
        state.setSize(preferences.lensSize());
        button.addModeListener(mode -> setFactor(factorOf(mode)));
        NewsTargets.register(button, NewsTargets.TOOLBAR_LENS, NewsTargets.Side.BELOW);
        refreshTooltip();
        this.toolbarRemover = view.addToolbarComponentAfterAction(button,
                view.shortcutActions().get("view.magnifier"));
        preferences.addListener(preferenceFollower);
        this.shortcutRemover = view.registerShortcutAction(SHORTCUT, toggle);
        this.paneRemover = view.forEachPane(pane -> listenTo(new PaneSurface(pane)));
        this.contentWatchRemover = ContentSlot.of(view, LensSurface.class).watch(this::contentChanged);
        dispatchers.add(keyHook);
        this.deactivationRemover = deactivations.watch(view, this::forgetTheKey);
    }

    /** The real answer: the pane's own mouse position, empty when the pointer is not over it. */
    private static Optional<Point> pointerOver(JComponent pane) {
        return pane.isShowing() ? Optional.ofNullable(pane.getMousePosition()) : Optional.empty();
    }

    /** The toolbar's split button: «Lupa» and its ▾ with the magnification. */
    public SplitButton splitButton() {
        return button;
    }

    private static List<SplitButtonMode> zoomModes() {
        return LensState.FACTORS.stream().map(factor -> {
            String text = Messages.format("lens.zoomLabel", (int) (double) factor);
            return new SplitButtonMode(String.valueOf((int) (double) factor), null, text, text);
        }).toList();
    }

    private static double factorOf(SplitButtonMode mode) {
        return Double.parseDouble(mode.id());
    }

    /**
     * What another view's ▾ chose shows here too, Preferencias' shape and size reshape the lens, and a rebinding of the
     * key shows in the tooltip.
     */
    private void followPreferences() {
        preferences.splitButtonMode(ZOOM_PREFERENCE)
                .filter(chosen -> zoomModes().stream().anyMatch(mode -> mode.id().equals(chosen)))
                .filter(chosen -> !chosen.equals(button.mode().id()))
                .ifPresent(button::setMode);
        changing(() -> {
            state.setShape(preferences.lensShape());
            state.setSize(preferences.lensSize());
        });
        refreshTooltip();
    }

    /** «Lupa: … (º)», with the key the catalog gives now (none: without the parenthesis). */
    private void refreshTooltip() {
        String tooltip = keyBindings.strokeFor(SHORTCUT)
                .map(stroke -> Messages.format("action.lens.tooltip", KeyNames.describe(stroke)))
                .orElse(Messages.text("action.lens.tooltipNoKey"));
        toggle.putValue(Action.SHORT_DESCRIPTION, tooltip);
        button.mainButton().setToolTipText(tooltip);
    }

    /** «Lupa» (menu item, toolbar button and key): its {@code SELECTED_KEY} is whether the lens is on. */
    public Action toggleAction() {
        return toggle;
    }

    /** On, magnification and pointer: read it, change it through this class. */
    public LensState<JComponent> state() {
        return state;
    }

    /** Shows the lens {@code factor} times larger, one of {@link LensState#FACTORS}. */
    public void setFactor(double factor) {
        changing(() -> state.setFactor(factor));
    }

    /** The view shows a content instead of its panes, or the panes again: the lens follows the one that shows. */
    private void contentChanged(Optional<LensSurface> offer) {
        contentRemover.run();
        content = offer;
        contentRemover = offer.map(this::listenTo).orElse(() -> { });
    }

    /** The pointer may already rest over a pane: the lens shows at once, with no move first. */
    private void showUnderThePointer() {
        List<JComponent> shown = new ArrayList<>(view.panes());
        content.ifPresent(surface -> shown.add(surface.component()));
        for (JComponent component : shown) {
            Optional<Point> location = pointerLocations.over(component);
            if (location.isPresent()) {
                state.pointerAt(component, location.get());
                return;
            }
        }
    }

    private void setOn(boolean on) {
        changing(() -> switchLens(on));
        toggle.putValue(Action.SELECTED_KEY, on);
    }

    private void switchLens(boolean on) {
        state.setOn(on);
        if (on) {
            showUnderThePointer();
        }
    }

    /**
     * Every key of the application, before the components get it. A first press of the lens's key in a canvas pane
     * of this view turns the lens on or off (unless the pane's own binding will, see {@link #thePaneBindingRunsIt})
     * and goes on; the key repeating is taken, so nobody else sees the repeats.
     */
    private boolean keyEvent(KeyEvent event) {
        if (disposed) {
            return false;
        }
        if (event.getID() == KeyEvent.KEY_PRESSED && view.keyboardCapture().captured().isPresent()) {
            return false; // a Keyboard or Terminal part has the keyboard: every key is for it, the lens's too
        }
        if (event.getID() == KeyEvent.KEY_PRESSED && comesFromThisView(event) && isTheBoundStroke(event)) {
            int key = KeyCodes.of(event);
            boolean repeat = isRepeat(key, event.getWhen());
            keyDown = OptionalInt.of(key);
            if (repeat) {
                return true;
            }
            if (!thePaneBindingRunsIt(event)) {
                toggle.actionPerformed(new ActionEvent(event.getSource(), ActionEvent.ACTION_PERFORMED, SHORTCUT));
            }
        } else if (event.getID() == KeyEvent.KEY_RELEASED && keyDown.isPresent()
                && keyDown.getAsInt() == KeyCodes.of(event)) {
            keyDown = OptionalInt.empty();
            lastRelease = Optional.of(new KeyRelease(KeyCodes.of(event), event.getWhen()));
        }
        return false;
    }

    /** Still down, or released only a moment ago: the key repeating (see {@link #REPEAT_GAP_MILLISECONDS}). */
    private boolean isRepeat(int key, long when) {
        if (keyDown.isPresent() && keyDown.getAsInt() == key) {
            return true;
        }
        return lastRelease.filter(release -> release.key() == key
                && when - release.when() < REPEAT_GAP_MILLISECONDS).isPresent();
    }

    /** The window went away with the key perhaps down: its release will not come here, so the next press is new. */
    private void forgetTheKey() {
        keyDown = OptionalInt.empty();
        lastRelease = Optional.empty();
    }

    /**
     * Whether the pane's key bindings will run «Lupa» for {@code event} right after the hooks (the canvas binding
     * {@code ShortcutsExtension} makes for the current stroke), looked up as Swing does: the extended key code first.
     * Then the hook leaves the toggling to it, so a press toggles once. Another key under Esc (º when the binding is
     * `) has no binding, and the hook toggles itself.
     */
    private boolean thePaneBindingRunsIt(KeyEvent event) {
        JComponent pane = (JComponent) event.getSource();
        for (KeyStroke stroke : KeyCodes.lookupStrokes(event)) {
            Object name = pane.getInputMap(JComponent.WHEN_FOCUSED).get(stroke);
            Action action = name == null ? null : pane.getActionMap().get(name);
            if (action != null && action.isEnabled()) {
                return action == toggle;
            }
        }
        return false;
    }

    /** Only a canvas pane of this view: in a text field, the inspector or the find bar the key types normally. */
    private boolean comesFromThisView(KeyEvent event) {
        return event.getSource() instanceof CircuitCanvas source && SwingUtilities.isDescendingFrom(source, view);
    }

    /** The current binding, read at each press so a rebinding works at once. */
    private boolean isTheBoundStroke(KeyEvent event) {
        return keyBindings.strokeFor(SHORTCUT)
                .filter(stroke -> KeyCodes.matches(stroke.getKeyCode(), event)
                        && (stroke.getModifiers() & KEYBOARD_MODIFIERS)
                        == (event.getModifiersEx() & KEYBOARD_MODIFIERS))
                .isPresent();
    }

    /** When the lens's key went up, and which key it was. */
    private record KeyRelease(int key, long when) {
    }

    /** The pointer over one surface and the lens painted on it; the returned runnable takes both back. */
    private Runnable listenTo(LensSurface surface) {
        JComponent pane = surface.component();
        MouseAdapter pointer = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                changing(() -> state.pointerAt(pane, event.getPoint()));
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                changing(() -> state.pointerAt(pane, event.getPoint()));
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                // a drag keeps sending the points beyond the pane's edge: there the lens is gone
                if (pane.contains(event.getPoint())) {
                    changing(() -> state.pointerAt(pane, event.getPoint()));
                } else {
                    changing(() -> state.pointerLeft(pane));
                }
            }

            @Override
            public void mouseExited(MouseEvent event) {
                changing(() -> state.pointerLeft(pane));
            }
        };
        pane.addMouseListener(pointer);
        pane.addMouseMotionListener(pointer);
        Runnable overlayRemover = surface.addScreenOverlay(() -> state.isShowingOn(pane), screen ->
                LensPainter.paint(screen, surface, state.pointer().orElseThrow(), state.factor(), state.look()));
        return () -> stopListeningTo(pane, pointer, overlayRemover);
    }

    private void stopListeningTo(JComponent pane, MouseAdapter pointer, Runnable overlayRemover) {
        changing(() -> state.pointerLeft(pane));
        overlayRemover.run();
        pane.removeMouseListener(pointer);
        pane.removeMouseMotionListener(pointer);
    }

    /**
     * Applies {@code change} and repaints where the lens was and where it is now (only those areas: a pointer move
     * never repaints the whole pane; simulation frames repaint the pane anyway).
     */
    private void changing(Runnable change) {
        Optional<ShownLens> before = shown();
        change.run();
        Optional<ShownLens> after = shown();
        if (before.equals(after)) {
            return;
        }
        before.ifPresent(ShownLens::repaint);
        after.ifPresent(ShownLens::repaint);
    }

    private Optional<ShownLens> shown() {
        if (!state.isShowing()) {
            return Optional.empty();
        }
        return Optional.of(new ShownLens(state.pointerPane().orElseThrow(),
                LensPainter.area(state.pointer().orElseThrow(), state.look()), state.factor()));
    }

    /** Where a shown lens paints, and at which magnification (a new one repaints the same area). */
    private record ShownLens(JComponent pane, Rectangle area, double factor) {

        void repaint() {
            pane.repaint(area);
        }
    }

    /** A circuit pane as the lens sees it. */
    private record PaneSurface(CircuitCanvas pane) implements LensSurface {

        @Override
        public JComponent component() {
            return pane;
        }

        @Override
        public Runnable addScreenOverlay(BooleanSupplier showing, Consumer<Graphics2D> painter) {
            return pane.addScreenOverlay(new ScreenOverlay() {
                @Override
                public void paint(Graphics2D screen, CircuitCanvas painted) {
                    if (showing.getAsBoolean()) {
                        painter.accept(screen);
                    }
                }

                @Override
                public boolean changesByItself() {
                    return showing.getAsBoolean();
                }
            });
        }

        @Override
        public void paintMagnified(Graphics2D screen, Point2D centre, double factor) {
            pane.paintSceneMagnified(screen, centre, factor);
        }
    }

    /** The real watch: the focus manager's active window becoming another one (a dialog, another app). */
    private static Runnable watchTheActiveWindow(EditorView view, Runnable whenDeactivated) {
        KeyboardFocusManager focusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        PropertyChangeListener listener = event -> {
            if (event.getNewValue() != SwingUtilities.getWindowAncestor(view)) {
                whenDeactivated.run();
            }
        };
        focusManager.addPropertyChangeListener("activeWindow", listener);
        return () -> focusManager.removePropertyChangeListener("activeWindow", listener);
    }

    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        preferences.removeListener(preferenceFollower);
        toolbarRemover.run();
        changing(() -> state.setOn(false));
        deactivationRemover.run();
        dispatchers.remove(keyHook);
        paneRemover.run();
        contentWatchRemover.run();
        contentRemover.run();
        shortcutRemover.run();
        menuRemover.run();
    }
}
