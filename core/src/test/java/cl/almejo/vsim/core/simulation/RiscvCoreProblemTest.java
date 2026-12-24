package cl.almejo.vsim.core.simulation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RiscvCoreProblemTest {

    @Test
    void theKeyNamesThePartAndTheCauseAndOnlyAStopIsAnError() {
        RiscvCoreProblem stop = RiscvCoreProblem.stopped("c1", RiscvCoreProblem.Cause.TRAP_WITHOUT_HANDLER, 0x20, 0,
                11);
        RiscvCoreProblem warning = RiscvCoreProblem.ofInput("c1", RiscvCoreProblem.Cause.UNDEFINED_TIMER);

        assertThat(stop.netId()).isEqualTo("riscv-core:c1:TRAP_WITHOUT_HANDLER");
        assertThat(stop.isWarning()).isFalse();
        assertThat(warning.isWarning()).isTrue();
        assertThat(warning.hasAddress()).isFalse();
    }
}
