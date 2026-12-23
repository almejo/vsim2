package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** The listening controls the sound player reads: what the document's sound parts hold, followed edit by edit. */
class GameBoySoundHearingTest {

    private OpenDocument openDocument;
    private GameBoySoundHearing hearing;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        hearing = new GameBoySoundHearing(openDocument, pcm -> { });
    }

    @AfterEach
    void close() {
        hearing.dispose();
        openDocument.close();
    }

    @Test
    void aPartHoldsTheControlsItWasPlacedWithAndAnUnknownOneSoundsFull() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());

        assertThat(hearing.listeningOf(part.id().value())).isEqualTo(Listening.FULL);
        assertThat(hearing.listeningOf("nobody")).isEqualTo(Listening.FULL);
    }

    @Test
    void anEditOfTheControlsIsHeardWithoutRestartingAnything() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());
        Map<String, Object> parameters = new HashMap<>(part.parameters());
        parameters.put(GameBoySoundTypes.channelMuted(2), true);
        parameters.put(GameBoySoundTypes.VOLUME, 40);

        openDocument.execute(new ChangeParametersCommand(part.id(), openDocument.registry().typeOf(part),
                parameters));

        Listening listening = hearing.listeningOf(part.id().value());
        assertThat(listening.isChannelMuted(2)).isTrue();
        assertThat(listening.isChannelMuted(0)).isFalse();
        assertThat(listening.volume()).isEqualTo(40);
    }

    @Test
    void aDeletedPartIsForgotten() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());
        openDocument.execute(new RemoveElementsCommand(
                List.of(part.id()), openDocument.registry()));

        assertThat(hearing.listeningOf(part.id().value())).isEqualTo(Listening.FULL);
    }
}
