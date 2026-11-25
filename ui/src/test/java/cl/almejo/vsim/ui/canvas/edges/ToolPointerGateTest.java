package cl.almejo.vsim.ui.canvas.edges;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ToolPointerGateTest {

    private final ToolPointerGate gate = new ToolPointerGate();
    private final AtomicInteger gone = new AtomicInteger();

    @Test
    void movesAwayFromTheHandlesReachTheTool() {
        assertThat(gate.toolSeesMove(false, gone::incrementAndGet)).isTrue();
        assertThat(gone).hasValue(0);
    }

    @Test
    void theToolIsToldOnceWhenThePointerMovesOntoAHandle() {
        assertThat(gate.toolSeesMove(true, gone::incrementAndGet)).isFalse();
        assertThat(gate.toolSeesMove(true, gone::incrementAndGet)).isFalse();

        assertThat(gone).hasValue(1);
    }

    @Test
    void leavingTheHandlesOrTheCanvasArmsItAgain() {
        gate.toolSeesMove(true, gone::incrementAndGet);
        gate.toolSeesMove(false, gone::incrementAndGet);
        gate.toolSeesMove(true, gone::incrementAndGet);
        gate.pointerLeft();
        gate.toolSeesMove(true, gone::incrementAndGet);

        assertThat(gone).hasValue(3);
    }
}
