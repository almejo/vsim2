package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.simulation.InstancePath;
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
    void aSilentPartLetsGoOfTheSpeedAndTakesItBackWhenItSoundsAgain() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());
        hearing.hear(true);
        assertThat(openDocument.steadySoundOn()).isTrue();

        setParameter(part, GameBoySoundTypes.MUTED, true);
        assertThat(openDocument.steadySoundOn()).isFalse();
        setParameter(part, GameBoySoundTypes.MUTED, false);
        assertThat(openDocument.steadySoundOn()).isTrue();
        setParameter(part, GameBoySoundTypes.VOLUME, 0);
        assertThat(openDocument.steadySoundOn()).isFalse();
    }

    private void setParameter(Component placed, String name, Object value) {
        Component part = openDocument.document().component(placed.id()).orElseThrow();
        Map<String, Object> parameters = new HashMap<>(part.parameters());
        parameters.put(name, value);
        openDocument.execute(new ChangeParametersCommand(part.id(), openDocument.registry().typeOf(part),
                parameters));
    }

    @Test
    void aDeletedPartIsForgotten() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());
        openDocument.execute(new RemoveElementsCommand(
                List.of(part.id()), openDocument.registry()));

        assertThat(hearing.listeningOf(part.id().value())).isEqualTo(Listening.FULL);
    }

    @Test
    void aPartInsideAComponentIsHeardWithItsOwnControlsUnderItsFlatId() {
        Component inside = StandardComponentTypes.registry().require(StandardComponentTypes.GAME_BOY_SOUND)
                .newComponent(new ElementId("c1"), new GridPoint(0, 0), Rotation.R0,
                        Map.of(GameBoySoundTypes.MUTED, true), "");
        openDocument.execute(new PutDefinitionsCommand(List.of(new ComponentDefinition("caja", "Caja", "",
                new GridSize(4, 4), List.of(), new CircuitFragment(List.of(inside), List.of(), List.of())))));
        Component box = place(openDocument, SubcircuitTypes.typeIdOf("caja"), 0, 0, Map.of());

        assertThat(hearing.listeningOf(InstancePath.child(box.id().value(), "c1")).muted()).isTrue();
    }
}
