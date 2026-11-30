package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;

import javax.swing.AbstractButton;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What the tutorial's tests put in place of its windows (the welcome dialog and the big picture never exist headless),
 * and how they find the tutorial in a view's right panel.
 */
final class TutorialFakes {

    private TutorialFakes() {
    }

    /** The welcome dialog: remembers its content instead of showing it. */
    static final class FakeWelcome implements WelcomeDisplay {

        TutorialWelcome welcome;
        private boolean open;

        @Override
        public void open(TutorialWelcome shown, EditorView over) {
            welcome = shown;
            open = true;
        }

        @Override
        public void close() {
            open = false;
        }

        @Override
        public boolean isOpen() {
            return open;
        }
    }

    /** The big picture: remembers what it was asked to show. */
    static final class FakeBigPicture implements BigPictureDisplay {

        final List<String> shown = new ArrayList<>();
        final List<BufferedImage> pictures = new ArrayList<>();
        int closed;

        @Override
        public void show(BufferedImage picture, String name, Component over) {
            pictures.add(picture);
            shown.add(name);
        }

        @Override
        public void close() {
            closed++;
        }
    }

    /** The tutorial's page in {@code view}'s right panel, when that panel has it. */
    static Optional<TutorialPanel> tutorialIn(EditorView view) {
        return find(view.inspector(), TutorialPanel.class);
    }

    /** The tutorial in {@code view}'s right panel, which must have it and show it. */
    static TutorialPanel shownIn(EditorView view) {
        InspectorPanel inspector = view.inspector();
        if (!inspector.isOpen() || !inspector.selectedTab().filter(TutorialExtension.SECTION::equals).isPresent()) {
            throw new AssertionError("the right panel does not show the tutorial: " + inspector.state());
        }
        return tutorialIn(view).orElseThrow(() -> new AssertionError("no tutorial in the right panel"));
    }

    /** The close button in the right panel's header while the tutorial shows («Cerrar Primeros pasos»). */
    static AbstractButton headerClose(EditorView view) {
        String tooltip = Messages.text("tutorial.close");
        return findAll(view.inspector(), AbstractButton.class).stream()
                .filter(button -> tooltip.equals(button.getToolTipText())).findFirst()
                .orElseThrow(() -> new AssertionError("no «" + tooltip + "» in the right panel's header"));
    }

    static <T> Optional<T> find(Container container, Class<T> type) {
        List<T> found = findAll(container, type);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    static <T> List<T> findAll(Container container, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof Container inner) {
                found.addAll(findAll(inner, type));
            }
        }
        return found;
    }
}
