package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentListener;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.sound.GameBoySoundPlayer;
import cl.almejo.vsim.ui.sound.PcmSink;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * What one open document plays of its «Sonido Game Boy» parts: it keeps the listening controls of each part as the
 * document holds them (read on the EDT after every change, left in a volatile map the simulation thread reads without
 * waiting) and, while {@link #hear} says the document is on screen, gives the document's sound frames to a
 * {@link GameBoySoundPlayer}. Only the circuit the user looks at plays.
 */
public final class GameBoySoundHearing {

    private final OpenDocument document;
    private final GameBoySoundPlayer player;
    private final DocumentListener documentListener = (changed, change) -> refresh();
    private volatile Map<String, Listening> listenings = Map.of();
    private boolean hearing;

    public GameBoySoundHearing(OpenDocument document, PcmSink sink) {
        this.document = Objects.requireNonNull(document, "document");
        this.player = new GameBoySoundPlayer(Objects.requireNonNull(sink, "sink"), this::listeningOf);
        document.document().addListener(documentListener);
        refresh();
    }

    /** The controls of the part with simulation id {@code partId}; full volume for one the document does not hold. */
    public Listening listeningOf(String partId) {
        return listenings.getOrDefault(partId, Listening.FULL);
    }

    private void refresh() {
        Map<String, Listening> now = new HashMap<>();
        for (Component component : document.document().components()) {
            if (component.typeId().equals(StandardComponentTypes.GAME_BOY_SOUND)) {
                ComponentType type = document.registry().typeOf(component);
                now.put(component.id().value(), Listening.of(type.resolveParameters(component.parameters())));
            }
        }
        listenings = Map.copyOf(now);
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
        }
    }

    /** Stops watching and listening. */
    public void dispose() {
        document.document().removeListener(documentListener);
        hear(false);
    }
}
