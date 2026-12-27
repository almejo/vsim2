package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.ParameterEdits;
import cl.almejo.vsim.ui.paint.GameBoySoundFace.Control;
import cl.almejo.vsim.ui.paint.PartTransform;
import cl.almejo.vsim.ui.tools.ToolContext;

import java.awt.geom.Point2D;
import java.util.Optional;

/**
 * What the listening controls of a part that sounds (the «Sonido Game Boy», the «DMG-CPU») do, from Propiedades and
 * from a click on the part's face: each is one edit of one of the part's hidden parameters (one undo step) that the
 * simulation does not even notice: only what the computer plays changes.
 */
public final class GameBoySoundControls {

    private GameBoySoundControls() {
    }

    /** Whether {@code component} is a «Sonido Game Boy». */
    public static boolean isSound(Component component) {
        return component.typeId().equals(StandardComponentTypes.GAME_BOY_SOUND);
    }

    /** The listening control of {@code component}'s face at {@code gridPosition}; empty when its painter says none. */
    public static Optional<Control> controlAt(ToolContext context, Component component, Point2D gridPosition) {
        ComponentType type = context.openDocument().registry().typeOf(component);
        return context.soundControlsPainter(component).flatMap(painter -> painter.soundControlAt(type,
                component.parameters(), component.orientation(),
                PartTransform.toLocal(type, component, gridPosition)));
    }

    /**
     * A click on {@code control}: the speaker silences or unsilences the part, a step sets its volume, the switch turns
     * «Sonido continuo» on or off (greyed while the part is silent, it does nothing then).
     */
    public static void click(OpenDocument openDocument, Component component, Control control) {
        switch (control.kind()) {
            case SPEAKER -> setMuted(openDocument, component, !flag(openDocument, component, GameBoySoundTypes.MUTED));
            case STEP -> setVolume(openDocument, component, control.percent());
            case CONTINUOUS -> {
                Listening listening = listeningOf(openDocument, component);
                if (!listening.silent()) {
                    setContinuous(openDocument, component, !listening.continuous());
                }
            }
        }
    }

    private static Listening listeningOf(OpenDocument openDocument, Component component) {
        Component current = current(openDocument, component);
        return Listening.of(openDocument.registry().typeOf(current).resolveParameters(current.parameters()));
    }

    private static boolean flag(OpenDocument openDocument, Component component, String name) {
        return Boolean.TRUE.equals(current(openDocument, component).parameters().get(name));
    }

    /** {@code component} as the document holds it now (a click may come after an edit the caller did not see). */
    private static Component current(OpenDocument openDocument, Component component) {
        return openDocument.document().component(component.id()).orElse(component);
    }

    /** Turns «Sonido continuo» on or off for the part. */
    public static void setContinuous(OpenDocument openDocument, Component component, boolean continuous) {
        ParameterEdits.set(openDocument, component, GameBoySoundTypes.CONTINUOUS, continuous);
    }

    /** Silences or unsilences the whole part. */
    public static void setMuted(OpenDocument openDocument, Component component, boolean muted) {
        ParameterEdits.set(openDocument, component, GameBoySoundTypes.MUTED, muted);
    }

    /** Sets the part's general volume, 0 to 100 %. */
    public static void setVolume(OpenDocument openDocument, Component component, int percent) {
        ParameterEdits.set(openDocument, component, GameBoySoundTypes.VOLUME, percent);
    }

    /** Silences or unsilences {@code channel} (0 to 3). */
    public static void setChannelMuted(OpenDocument openDocument, Component component, int channel, boolean muted) {
        ParameterEdits.set(openDocument, component, GameBoySoundTypes.channelMuted(channel), muted);
    }

    /** Sets the volume of {@code channel} (0 to 3), 0 to 100 %. */
    public static void setChannelVolume(OpenDocument openDocument, Component component, int channel, int percent) {
        ParameterEdits.set(openDocument, component, GameBoySoundTypes.channelVolume(channel), percent);
    }
}
