package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FlipFlopKindTest {

    @Test
    void everyFlipFlopTypeHasItsKind() {
        assertThat(SequentialTypes.FLIP_FLOPS).allMatch(typeId -> FlipFlopKind.of(typeId).isPresent());
        assertThat(FlipFlopKind.of(StandardComponentTypes.AND)).isEmpty();
    }

    @Test
    void jkHoldsResetsSetsAndToggles() {
        assertThat(FlipFlopKind.JK.next(true, List.of(false, false))).contains(true);
        assertThat(FlipFlopKind.JK.next(true, List.of(false, true))).contains(false);
        assertThat(FlipFlopKind.JK.next(false, List.of(true, false))).contains(true);
        assertThat(FlipFlopKind.JK.next(true, List.of(true, true))).contains(false);
        assertThat(FlipFlopKind.JK.next(false, List.of(true, true))).contains(true);
    }

    @Test
    void srHoldsSetsResetsAndHasNoCodeForBoth() {
        assertThat(FlipFlopKind.SET_RESET.next(true, List.of(false, false))).contains(true);
        assertThat(FlipFlopKind.SET_RESET.next(false, List.of(true, false))).contains(true);
        assertThat(FlipFlopKind.SET_RESET.next(true, List.of(false, true))).contains(false);
        assertThat(FlipFlopKind.SET_RESET.next(false, List.of(true, true))).isEmpty();
    }

    @Test
    void toggleAndDataFollowTheirInput() {
        assertThat(FlipFlopKind.TOGGLE.next(true, List.of(true))).contains(false);
        assertThat(FlipFlopKind.TOGGLE.next(true, List.of(false))).contains(true);
        assertThat(FlipFlopKind.DATA.next(true, List.of(false))).contains(false);
    }
}
