package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentListener;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.sound.GameBoySoundPlayer;
import cl.almejo.vsim.ui.paint.SteadySoundShown;
import cl.almejo.vsim.ui.sound.PcmSink;
import cl.almejo.vsim.ui.sound.SteadySound;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * What one circuit plays of its «Sonido Game Boy» parts, its own and those inside its components: it keeps the
 * listening controls of each part as the document holds them (read on the EDT after every change, left in a volatile
 * map the simulation thread reads without waiting) and, while {@link #hear} says the circuit is on screen, gives its
 * sound frames to a {@link GameBoySoundPlayer}. Only the circuit the user looks at plays. While it plays and one of its
 * parts holds the speed ({@link Listening#holdsSpeed}: «Sonido continuo» on and the part not silent), it asks the
 * document for the steady speed, stretches the sound to it (not while it plays backwards: that sounds as it comes) and
 * keeps the faces told ({@link SteadySoundShown}). Its views share one ({@link GameBoySoundSharing}).
 */
public final class GameBoySoundHearing {

    private final OpenDocument document;
    private final GameBoySoundPlayer player;
    private final DocumentListener documentListener = (changed, change) -> refresh();
    private final Runnable steadyListener = this::showSteady;
    private volatile Map<String, Listening> listenings = Map.of();
    private boolean hearing;

    public GameBoySoundHearing(OpenDocument document, PcmSink sink) {
        this.document = Objects.requireNonNull(document, "document");
        this.player = new GameBoySoundPlayer(Objects.requireNonNull(sink, "sink"), this::listeningOf, new Steady());
        document.document().addListener(documentListener);
        document.addSteadySoundListener(steadyListener);
        refresh();
    }

    /** «Sonido continuo» as the player sees it: the document's steady speed, not while it plays backwards. */
    private final class Steady implements SteadySound {

        @Override
        public boolean on() {
            return document.steadySoundOn() && !document.playingBackward();
        }

        @Override
        public OptionalDouble share() {
            return document.steadySoundShare();
        }

        @Override
        public void reserveShort() {
            document.soundReserveShort();
        }
    }

    /** The controls of the part with simulation id {@code partId}; full volume for one the document does not hold. */
    public Listening listeningOf(String partId) {
        return listenings.getOrDefault(partId, Listening.FULL);
    }

    private void refresh() {
        Map<String, Listening> now = new HashMap<>();
        collect("", document.document().components(), now);
        listenings = Map.copyOf(now);
        wantSteady();
    }

    /**
     * The listening controls of every sound part, at every level of components inside components, under the id the
     * simulation gives it ({@code c5/c2}). A part is a sound part when it has the controls, whatever its type.
     */
    private void collect(String parentId, List<Component> components, Map<String, Listening> found) {
        for (Component component : components) {
            ComponentType type = document.registry().typeOf(component);
            String id = parentId.isEmpty() ? component.id().value()
                    : InstancePath.child(parentId, component.id().value());
            if (type.parameterNamed(GameBoySoundTypes.CONTINUOUS).isPresent()) {
                found.put(id, Listening.of(type.resolveParameters(component.parameters())));
            } else {
                SubcircuitTypes.definitionOf(type).ifPresent(definition ->
                        collect(id, definition.body().components(), found));
            }
        }
    }

    private void wantSteady() {
        boolean anyContinuous = listenings.values().stream().anyMatch(Listening::holdsSpeed);
        document.wantSteadySound(hearing && anyContinuous);
        showSteady();
    }

    private void showSteady() {
        if (hearing) {
            SteadySoundShown.show(document.steadySoundShare(), document.steadySoundSetAside());
        }
    }

    /** Whether the document is on screen now: from then on its sound plays, and stops when it is not. */
    public void hear(boolean onScreen) {
        if (onScreen == hearing) {
            return;
        }
        hearing = onScreen;
        if (onScreen) {
            document.setSoundListener(player::accept);
        } else {
            document.stopHearing();
            SteadySoundShown.clear();
        }
        wantSteady();
    }

    /** Stops watching and listening. */
    public void dispose() {
        document.document().removeListener(documentListener);
        document.removeSteadySoundListener(steadyListener);
        hear(false);
    }
}
