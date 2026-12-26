package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** One circuit, one hearing: its component tabs share it, so opening or closing one changes nothing that sounds. */
class GameBoySoundSharingTest {

    private final Queue<Runnable> later = new ArrayDeque<>();
    private final Object circuitPane = new Object();
    private final Object tabPane = new Object();
    private OpenDocument circuit;
    private OpenDocument tab;
    private Component quiet;
    private GameBoySoundSharing sharing;

    @BeforeEach
    void create() {
        circuit = OpenDocument.createEmpty(StandardComponentTypes.registry());
        circuit.execute(new PutDefinitionsCommand(List.of(new ComponentDefinition("pieza", "Pieza", "",
                new GridSize(4, 4), List.of(), new CircuitFragment(List.of(), List.of(), List.of())))));
        quiet = place(circuit, StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of(GameBoySoundTypes.VOLUME, 40));
        tab = circuit.openBody("pieza", Optional.empty());
        sharing = new GameBoySoundSharing(pcm -> { }, later::add);
    }

    @AfterEach
    void close() {
        tab.close();
        circuit.close();
    }

    private void runLater() {
        while (!later.isEmpty()) {
            later.remove().run();
        }
    }

    @Test
    void aComponentTabKeepsTheChipsVolumeAndTheSoundContinuous() {
        GameBoySoundSharing.Seat main = sharing.join(circuit);
        main.shown(circuitPane, true);
        List<Boolean> steady = new ArrayList<>();
        circuit.addSteadySoundListener(() -> steady.add(circuit.steadySoundOn()));

        GameBoySoundSharing.Seat opened = sharing.join(tab);
        main.shown(circuitPane, false);
        opened.shown(tabPane, true);
        runLater();

        assertThat(opened.hearing().listeningOf(quiet.id().value()).volume()).isEqualTo(40);
        assertThat(circuit.steadySoundOn()).isTrue();
        assertThat(steady).doesNotContain(false);

        opened.shown(tabPane, false);
        opened.leave();
        main.shown(circuitPane, true);
        runLater();

        assertThat(circuit.steadySoundOn()).isTrue();
        assertThat(steady).doesNotContain(false);
        main.leave();
        assertThat(circuit.steadySoundOn()).isFalse();
    }

    @Test
    void theSoundStopsOnceNoViewOfTheCircuitIsOnScreen() {
        GameBoySoundSharing.Seat main = sharing.join(circuit);
        main.shown(circuitPane, true);

        main.shown(circuitPane, false);
        runLater();

        assertThat(circuit.steadySoundOn()).isFalse();
        main.leave();
    }
}
