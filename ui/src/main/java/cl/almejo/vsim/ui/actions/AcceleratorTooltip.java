package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.KeyNames;

import javax.swing.Action;
import javax.swing.KeyStroke;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Keeps an action's tooltip ({@link Action#SHORT_DESCRIPTION}) in step with its key and its state: «text (Ctrl+E)»,
 * or just the text when the action has no {@link Action#ACCELERATOR_KEY} nor {@link Actions#SHOWN_ACCELERATOR} (a
 * canvas key: «Borrar la selección (Supr)»), and while it is disabled with a reason ({@link Actions#DISABLED_REASON})
 * «… — Selecciona algo primero». Rebinding the key in «Atajos de teclado» changes the accelerator or the shown key, and
 * the tooltip follows; so it does when the action turns on or off.
 */
public final class AcceleratorTooltip {

    /** The action property holding the one {@link Follower} that writes its tooltip. */
    private static final String FOLLOWER = "vsim.tooltipFollower";
    /** The action property holding the {@link Written} tooltip of its follower. */
    private static final String WRITTEN = "vsim.tooltipWritten";
    private static final Set<String> FOLLOWED = Set.of(Action.ACCELERATOR_KEY, Actions.SHOWN_ACCELERATOR, "enabled",
            Actions.DISABLED_REASON);

    private AcceleratorTooltip() {
    }

    /** A tooltip as its follower wrote it: the action's own text (empty for none) and, while disabled, the reason. */
    private record Written(String text, Optional<String> reason) {

        static Written of(Action action, String text) {
            return new Written(text, Actions.disabledReason(action));
        }

        /** The text with {@code key} after it, if any, then the reason; null (no tooltip) when all is empty. */
        String whole(Optional<KeyStroke> key) {
            String keyed = key.map(stroke -> Messages.format("tooltip.withShortcut", text, KeyNames.describe(stroke)))
                    .orElse(text);
            String described = reason.map(why -> keyed.isEmpty() ? why
                    : Messages.format("tooltip.withReason", keyed, why)).orElse(keyed);
            return described.isEmpty() ? null : described;
        }
    }

    /** Installs the tooltip «text (key)» and refreshes it when the key changes; returns a refresh for text changes. */
    public static Runnable install(Action action, Supplier<String> text) {
        return install(action, text, () -> "");
    }

    /**
     * As {@link #install(Action, Supplier)}, with {@code suffix} (already including its separator, empty for none)
     * after the key: «text (key)suffix».
     */
    public static Runnable install(Action action, Supplier<String> text, Supplier<String> suffix) {
        return follow(action, () -> withKey(action, text.get()) + suffix.get());
    }

    /**
     * As {@link #install(Action, Supplier)}, without the key: for an action of the toolbar, whose buttons add it
     * ({@link #toolbarText}).
     */
    static Runnable installWithoutKey(Action action, Supplier<String> text) {
        return follow(action, text);
    }

    /**
     * The reason of {@link Actions#disabledBecause} reaches the tooltip: through the follower {@link #install} gave the
     * action, or else one that keeps the tooltip it has now (none: only the reason, while disabled).
     */
    static void followReason(Action action) {
        if (action.getValue(FOLLOWER) instanceof Follower follower) {
            follower.run();
            return;
        }
        Object description = action.getValue(Action.SHORT_DESCRIPTION);
        String text = description instanceof String own ? own : "";
        follow(action, () -> text);
    }

    /**
     * Gives {@code action} a new tooltip text (a name that follows what is chosen), keeping the key and the reason it
     * is disabled after it as before; the follower that wrote the old text is replaced.
     */
    public static void retext(Action action, String text) {
        follow(action, () -> text);
    }

    private static void write(Action action, Written tooltip) {
        action.putValue(WRITTEN, tooltip); // first: who follows the description reads it
        action.putValue(Action.SHORT_DESCRIPTION, tooltip.whole(Optional.empty()));
    }

    /** Writes the tooltip of {@code action} now and each time what it says changes, until another one replaces it. */
    private static final class Follower implements Runnable, PropertyChangeListener {

        private final Action action;
        private final Supplier<String> text;

        Follower(Action action, Supplier<String> text) {
            this.action = action;
            this.text = text;
        }

        /** Does nothing once replaced: who installed it may still ask for a refresh. */
        @Override
        public void run() {
            if (action.getValue(FOLLOWER) == this) {
                write(action, Written.of(action, text.get()));
            }
        }

        @Override
        public void propertyChange(PropertyChangeEvent event) {
            if (FOLLOWED.contains(event.getPropertyName())) {
                run();
            }
        }
    }

    private static Runnable follow(Action action, Supplier<String> text) {
        if (action.getValue(FOLLOWER) instanceof Follower replaced) {
            action.removePropertyChangeListener(replaced);
        }
        Follower follower = new Follower(action, text);
        action.putValue(FOLLOWER, follower);
        action.addPropertyChangeListener(follower);
        follower.run();
        return follower;
    }

    /**
     * What a toolbar button of {@code action} shows as its tooltip: the description or the name with the key
     * {@code stroke} (empty for none) after it and before the reason it is disabled, when the description says one:
     * «Avanzar al próximo evento (F7) — Pausa la simulación primero».
     */
    public static String toolbarText(Action action, Optional<KeyStroke> stroke) {
        Object description = action.getValue(Action.SHORT_DESCRIPTION);
        if (action.getValue(WRITTEN) instanceof Written written && !written.text().isEmpty()
                && Objects.equals(description, written.whole(Optional.empty()))) {
            return written.whole(stroke);
        }
        // no follower, or somebody else wrote the description since (an action held off says only the hold's reason)
        String text = String.valueOf(description != null ? description : action.getValue(Action.NAME));
        return new Written(text, Optional.empty()).whole(stroke);
    }

    /** The name of the key of {@code action} («F8»), or the empty text when it has none. */
    public static String keyName(Action action) {
        KeyStroke key = ShownAcceleratorItem.acceleratorOf(action);
        return key == null ? "" : KeyNames.describe(key);
    }

    /**
     * {@code text} with the key of {@code action} after it, if it has one: for a tooltip that is not the action's own.
     */
    public static String withKey(Action action, String text) {
        KeyStroke key = ShownAcceleratorItem.acceleratorOf(action);
        return key == null ? text : Messages.format("tooltip.withKey", text, KeyNames.describe(key));
    }
}
