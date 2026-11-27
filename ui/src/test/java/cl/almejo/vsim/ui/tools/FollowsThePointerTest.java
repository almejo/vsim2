package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.CircuitFragment;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Which tools keep a ghost under the pointer (and so must not have the edge arrows steal their clicks). */
class FollowsThePointerTest {

    @Test
    void aToolFollowsThePointerOnlyWhenItCarriesSomethingToDrop() {
        CircuitFragment empty = new CircuitFragment(List.of(), List.of(), List.of());

        assertThat(new SelectTool().followsThePointer()).isFalse();
        assertThat(new PanTool().followsThePointer()).isFalse();
        assertThat(new FloatingSelectionTool(empty, GridPoint.ORIGIN).followsThePointer()).isTrue();
        assertThat(new PlacingTool() {
            @Override
            protected void place(ToolContext context, CanvasMouseEvent event) {
                // not clicked in this test
            }
        }.followsThePointer()).isTrue();
    }
}
