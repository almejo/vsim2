package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.KeyNames;
import cl.almejo.vsim.ui.wiring.InvertModifierNames;
import cl.almejo.vsim.ui.wiring.WiresFollow;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The texts of {@link Tool#gesturePhrase}: one line per gesture saying what the next click and the keys that act right
 * now do. Fixed keys (Esc, Retroceso, Espacio, Enter) are bundle texts, not {@code KeyEvent.getKeyText}, whose names
 * follow the JVM's language; the keys the user can change (the invert key of a move) are named like the preferences
 * name them.
 */
final class GesturePhrases {

    private GesturePhrases() {
    }

    /** A wire drawn between clicks: corners, Espacio, Retroceso. */
    static String continuousWire() {
        return Messages.text("gesture.wireContinuous");
    }

    /** An «L» dragged with the button down: no corners, and Retroceso does nothing there. */
    static String pieceWire() {
        return Messages.text("gesture.wirePieces");
    }

    /**
     * A selection being dragged: the invert key says what it does to the wires (nothing when no key inverts), Ctrl at
     * the release copies, and a single wire slides sideways with its own key.
     */
    static String moving(AppPreferences preferences, boolean slidingAWire) {
        List<String> parts = new ArrayList<>();
        parts.add(Messages.text("gesture.moving"));
        AppPreferences.InvertModifier invertKey = preferences.invertModifier();
        if (invertKey != AppPreferences.InvertModifier.NONE) {
            parts.add(Messages.format(preferences.wiresFollow() ? "gesture.invertWiresStay"
                    : "gesture.invertWiresFollow", InvertModifierNames.of(invertKey)));
        }
        parts.add(Messages.text("gesture.copyOnRelease"));
        if (slidingAWire) {
            parts.add(Messages.format("gesture.slideWire",
                    InvertModifierNames.of(WiresFollow.segmentKey(preferences))));
        }
        parts.add(Messages.text("gesture.cancel"));
        return String.join(Messages.text("gesture.separator"), parts);
    }

    /** A copied fragment following the pointer. */
    static String pasting(ToolContext context) {
        return withRotateAndMirrorKeys(context, "gesture.pasting", "gesture.pastingNoRotate");
    }

    /** A copied fragment that holds a screen (which cannot be mirrored) following the pointer. */
    static String pastingWithoutMirror(ToolContext context) {
        return withRotateKeys(context, "gesture.pasting", "gesture.pastingNoRotate");
    }

    /** A fragment dragged out of the palette (a user component) following the pointer. */
    static String dropping(String componentName, ToolContext context) {
        return withRotateAndMirrorKeys(context, "gesture.dropping", "gesture.droppingNoRotate", componentName);
    }

    /** A fragment dragged out of the palette that holds a screen (which cannot be mirrored) following the pointer. */
    static String droppingWithoutMirror(String componentName, ToolContext context) {
        return withRotateKeys(context, "gesture.dropping", "gesture.droppingNoRotate", componentName);
    }

    /** A part from the palette following the pointer. */
    static String placing(String componentName, ToolContext context) {
        return withRotateAndMirrorKeys(context, "gesture.placing", "gesture.placingNoRotate", componentName,
                keepPlacing());
    }

    /** A part that cannot be mirrored (a screen) following the pointer: only the rotate keys are offered. */
    static String placingWithoutMirror(String componentName, ToolContext context) {
        return withRotateKeys(context, "gesture.placing", "gesture.placingNoRotate", componentName,
                keepPlacing());
    }

    /** «Mayús+clic», the click that keeps placing: its key written like those of the rest of the phrase. */
    private static String keepPlacing() {
        return KeyNames.withModifier(KeyEvent.VK_SHIFT, Messages.text("gesture.click"));
    }

    private static String withRotateKeys(ToolContext context, String key, String keyWithoutKeys, Object... leading) {
        return phrase(key, keyWithoutKeys, leading, List.of(rotateKeys(context)));
    }

    private static String withRotateAndMirrorKeys(ToolContext context, String key, String keyWithoutKeys,
                                                  Object... leading) {
        return phrase(key, keyWithoutKeys, leading, List.of(rotateKeys(context), mirrorKeys(context)));
    }

    private static Optional<String> rotateKeys(ToolContext context) {
        return keysOf(context, "edit.rotateClockwise", "edit.rotateCounterClockwise")
                .map(keys -> Messages.format("gesture.rotateKeys", keys));
    }

    private static Optional<String> mirrorKeys(ToolContext context) {
        return keysOf(context, "edit.mirrorHorizontal", "edit.mirrorVertical")
                .map(keys -> Messages.format("gesture.mirrorKeys", keys));
    }

    /**
     * {@code key} with the bound {@code keyPhrases} as one phrase, as the last argument, or {@code keyWithoutKeys}
     * when none is bound; {@code leading} come first.
     */
    private static String phrase(String key, String keyWithoutKeys, Object[] leading,
                                 List<Optional<String>> keyPhrases) {
        List<String> phrases = keyPhrases.stream().flatMap(Optional::stream).toList();
        if (phrases.isEmpty()) {
            return Messages.format(keyWithoutKeys, leading);
        }
        Object[] arguments = Arrays.copyOf(leading, leading.length + 1);
        arguments[leading.length] = String.join(Messages.text("gesture.separator"), phrases);
        return Messages.format(key, arguments);
    }

    /** The user's keys for the catalog entries {@code ids} joined with «/», empty when none is bound. */
    private static Optional<String> keysOf(ToolContext context, String... ids) {
        String keys = Stream.of(ids)
                .map(context::shortcut)
                .flatMap(Optional::stream)
                .map(KeyNames::describe)
                .collect(Collectors.joining(" / "));
        return keys.isEmpty() ? Optional.empty() : Optional.of(keys);
    }
}
