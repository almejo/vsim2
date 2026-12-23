package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The «Sonido Game Boy» type: where it is in the palette, its pins and its listening parameters. */
class GameBoySoundTypesTest {

    private final ComponentType type = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_SOUND);

    @Test
    void itIsInComputersUnderGameBoyAndNeverMirrored() {
        assertThat(type.category()).isEqualTo(ComponentCategory.COMPUTERS);
        assertThat(type.subcategory()).contains(ComponentSubcategory.GAME_BOY);
        assertThat(StandardComponentTypes.isMirrorable(type.id())).isFalse();
    }

    @Test
    void itHasTheBusPinsAndDiv() {
        assertThat(type.pins()).extracting(PinSpec::name).containsExactly("CLK", "RST", "A", "DO", "RD", "WR", "DI",
                "DIV");
        assertThat(type.pins()).extracting(PinSpec::width).containsExactly(1, 1, 16, 8, 1, 1, 8, 1);
        assertThat(type.pins()).filteredOn(pin -> !pin.isInput()).extracting(PinSpec::name).containsExactly("DI");
    }

    @Test
    void everyPinIsOnTheBodysEdgeAndNoTwoShareAPoint() {
        assertThat(type.pins()).allSatisfy(pin -> assertThat(pin.position().x() == 0
                || pin.position().x() == type.size().width() || pin.position().y() == type.size().height())
                .as(pin.name()).isTrue());
        assertThat(type.pins().stream().map(PinSpec::position).distinct()).hasSameSizeAs(type.pins());
    }

    @Test
    void theListeningControlsAreHiddenDisplayOnlyParametersThatStartSoundingFull() {
        assertThat(type.parameters()).hasSize(11).allSatisfy(parameter -> {
            assertThat(parameter.hidden()).as(parameter.name()).isTrue();
            assertThat(parameter.displayOnly()).as(parameter.name()).isTrue();
        });
        assertThat(type.resolveParameters(java.util.Map.of()))
                .containsEntry(GameBoySoundTypes.MUTED, false)
                .containsEntry(GameBoySoundTypes.VOLUME, 100)
                .containsEntry(GameBoySoundTypes.CONTINUOUS, false)
                .containsEntry(GameBoySoundTypes.channelMuted(3), false)
                .containsEntry(GameBoySoundTypes.channelVolume(2), 100);
        assertThat(type.parameters()).extracting(ParameterSpec::name).contains("channel1-muted", "channel4-volume");
    }

    @Test
    void changingAListeningControlDoesNotChangeWhatTheBehaviourReads() {
        assertThat(type.behaviorParameters(java.util.Map.of(GameBoySoundTypes.VOLUME, 20)))
                .isEqualTo(type.behaviorParameters(java.util.Map.of()));
    }
}
