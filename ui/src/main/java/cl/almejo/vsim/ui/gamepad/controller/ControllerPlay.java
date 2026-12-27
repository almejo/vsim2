package cl.almejo.vsim.ui.gamepad.controller;

import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.gamepad.GamePadMouse;
import cl.almejo.vsim.ui.window.EditorView;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * A physical controller playing with the «Control de juego» of the circuit in view, with no click and no setting: its
 * buttons are no shortcut of VSim, so unlike the keys ({@link cl.almejo.vsim.ui.gamepad.GamePadPlay}) it does not need
 * to be given to the part. With several controls it plays the last one selected, or the first. Each controller is one
 * hand; leaving the window or the tab lets go of what they hold. Playing is never an edit. EDT only.
 */
final class ControllerPlay implements Controllers.Listener {

    private final EditorView view;
    private final OpenDocument openDocument;
    private final BooleanSupplier inView;
    /** The controllers that pressed something here since everything was last let go. */
    private final Set<Object> playing = Collections.newSetFromMap(new IdentityHashMap<>());
    private Optional<ElementId> lastSelected = Optional.empty();

    private ControllerPlay(EditorView view, BooleanSupplier inView) {
        this.view = view;
        this.openDocument = view.openDocument();
        this.inView = inView;
    }

    /**
     * Lets {@code controllers} play in {@code view} while {@code inView} says that the user looks at it.
     * {@code deactivations} runs what it is given when the view's window stops being the active one and returns the end
     * of that watch. The returned runnable lets go of everything and undoes it all.
     */
    static Runnable install(EditorView view, Controllers controllers, BooleanSupplier inView,
                            UnaryOperator<Runnable> deactivations) {
        ControllerPlay play = new ControllerPlay(view, inView);
        Runnable selectionListener = play::selectionChanged;
        view.selection().addListener(selectionListener);
        Teardown teardown = new Teardown();
        teardown.add(play::letGo);
        teardown.add(() -> view.selection().removeListener(selectionListener));
        teardown.add(view.addTakenAwayListener(play::letGo));
        teardown.add(deactivations.apply(play::letGo));
        teardown.add(controllers.listen(play));
        return teardown::run;
    }

    @Override
    public void pressed(Object controller, int button) {
        if (inView.getAsBoolean()) {
            played().ifPresent(pad -> press(pad, controller, button));
        }
    }

    private void press(ElementId pad, Object controller, int button) {
        playing.add(controller);
        openDocument.pressGamePad(pad, controller, button);
    }

    @Override
    public void released(Object controller, int button) {
        if (playing.contains(controller)) {
            openDocument.releaseGamePad(controller, button);
        }
    }

    @Override
    public void gone(Object controller) {
        if (playing.remove(controller)) {
            openDocument.releaseGamePads(controller);
        }
    }

    private void letGo() {
        List.copyOf(playing).forEach(this::gone);
    }

    private void selectionChanged() {
        view.selection().ids().stream().filter(this::isGamePad).findFirst()
                .ifPresent(pad -> lastSelected = Optional.of(pad));
    }

    /** The control the controllers play with now; empty when the circuit has none. */
    private Optional<ElementId> played() {
        return lastSelected.filter(this::isGamePad).or(() -> openDocument.document().components().stream()
                .filter(GamePadMouse::isGamePad).map(Component::id).findFirst());
    }

    private boolean isGamePad(ElementId id) {
        return openDocument.document().component(id).filter(GamePadMouse::isGamePad).isPresent();
    }
}
