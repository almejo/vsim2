package cl.almejo.vsim.ui.canvas.edges;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ToolPointerGateTest {

    private final ToolPointerGate gate = new ToolPointerGate();
    private final AtomicInteger gone = new AtomicInteger();
    private final AtomicInteger seen = new AtomicInteger();

    private void move(boolean overHandle) {
        gate.pointerMoved(overHandle, gone::incrementAndGet, seen::incrementAndGet);
    }

    @Test
    void movesAwayFromTheHandlesReachTheTool() {
        move(false);

        assertThat(seen).hasValue(1);
        assertThat(gone).hasValue(0);
    }

    @Test
    void theToolIsToldOnceWhenThePointerMovesOntoAHandleAndSeesNoMove() {
        move(true);
        move(true);

        assertThat(gone).hasValue(1);
        assertThat(seen).hasValue(0);
    }

    @Test
    void leavingTheHandlesOrTheCanvasArmsItAgain() {
        move(true);
        move(false);
        move(true);
        gate.pointerLeft();
        move(true);

        assertThat(gone).hasValue(3);
    }
}
