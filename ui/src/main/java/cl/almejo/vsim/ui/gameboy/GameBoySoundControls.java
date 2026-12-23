package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.GameBoySoundFace;
import cl.almejo.vsim.ui.paint.GameBoySoundFace.Control;
import cl.almejo.vsim.ui.paint.PartTransform;
import cl.almejo.vsim.ui.tools.ToolContext;

import java.awt.geom.Point2D;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * What the «Sonido Game Boy»'s listening controls do, from Propiedades and from a click on the part's face: each is
 * one edit of one of the part's hidden parameters (one undo step) that the simulation does not even notice: only what
 * the computer plays changes.
 */
public final class GameBoySoundControls {

    private GameBoySoundControls() {
    }

    /** Whether {@code component} is a «Sonido Game Boy». */
    public static boolean isSound(Component component) {
        return component.typeId().equals(StandardComponentTypes.GAME_BOY_SOUND);
    }

    /** The face's control of {@code component} drawn at {@code gridPosition}; empty when it is not a sound part. */
    public static Optional<Control> controlAt(ToolContext context, Component component, Point2D gridPosition) {
        if (!isSound(component)) {
            return Optional.empty();
        }
        ComponentType type = context.openDocument().registry().typeOf(component);
        return GameBoySoundFace.controlAt(type, component.orientation(),
                PartTransform.toLocal(type, component, gridPosition));
    }

    /**
     * A click on {@code control}: the speaker silences or unsilences the part, a step sets its volume, the switch turns
     * «Sonido continuo» on or off.
     */
    public static void click(OpenDocument openDocument, Component component, Control control) {
        switch (control.kind()) {
            case SPEAKER -> setMuted(openDocument, component, !flag(openDocument, component, GameBoySoundTypes.MUTED));
            case STEP -> setVolume(openDocument, component, control.percent());
            case CONTINUOUS -> setContinuous(openDocument, component,
                    !flag(openDocument, component, GameBoySoundTypes.CONTINUOUS));
        }
    }

    private static boolean flag(OpenDocument openDocument, Component component, String name) {
        return Boolean.TRUE.equals(openDocument.document().component(component.id()).orElse(component).parameters()
                .get(name));
    }

    /** Turns «Sonido continuo» on or off for the part. */
    public static void setContinuous(OpenDocument openDocument, Component component, boolean continuous) {
        change(openDocument, component, GameBoySoundTypes.CONTINUOUS, continuous);
    }

    /** Silences or unsilences the whole part. */
    public static void setMuted(OpenDocument openDocument, Component component, boolean muted) {
        change(openDocument, component, GameBoySoundTypes.MUTED, muted);
    }

    /** Sets the part's general volume, 0 to 100 %. */
    public static void setVolume(OpenDocument openDocument, Component component, int percent) {
        change(openDocument, component, GameBoySoundTypes.VOLUME, percent);
    }

    /** Silences or unsilences {@code channel} (0 to 3). */
    public static void setChannelMuted(OpenDocument openDocument, Component component, int channel, boolean muted) {
        change(openDocument, component, GameBoySoundTypes.channelMuted(channel), muted);
    }

    /** Sets the volume of {@code channel} (0 to 3), 0 to 100 %. */
    public static void setChannelVolume(OpenDocument openDocument, Component component, int channel, int percent) {
        change(openDocument, component, GameBoySoundTypes.channelVolume(channel), percent);
    }

    private static Map<String, Object> current(Component component) {
        return new HashMap<>(component.parameters());
    }

    private static void change(OpenDocument openDocument, Component component, String name, Object value) {
        Component latest = openDocument.document().component(component.id()).orElse(component);
        Map<String, Object> parameters = current(latest);
        if (value.equals(parameters.get(name))) {
            return;
        }
        parameters.put(name, value);
        openDocument.execute(new ChangeParametersCommand(latest.id(), openDocument.registry().typeOf(latest),
                parameters));
    }
}
