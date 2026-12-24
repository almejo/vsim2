package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.standard.BreakpointTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.value.Value;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** «Control» against the rows the interpreter would run, cycle by cycle. */
class ControlSheetTest {

    private static final MemoryContents COMPUTE = MicrocodeRoms.compute();
    private static final MemoryContents STORE = MicrocodeRoms.store();
    private static final int PREFIX = 0xCB;
    private static final int PAGE = 256;
    private static final int ILLEGAL_OPCODE = 0xD3;
    private static final int ZERO_FLAG = 0b1000;
    private static final int CARRY_FLAG = 0b0001;
    /** The flags that make each condition true and false: with and without Z and C. */
    private static final List<Integer> FLAGS = List.of(0, ZERO_FLAG, CARRY_FLAG, ZERO_FLAG | CARRY_FLAG);
    private static final int ILLEGAL_CYCLES = 4;

    private final Random random = new Random(20261223);
    private final WiredSheetBench bench = new WiredSheetBench(ControlSheet.body());
    /** What the interpreter keeps for the control: a row to go on with (−1: begin), the page and the opcode. */
    private int row = -1;
    private boolean prefixPage;
    private int opcode;
    private int writeMoves;

    /** The inputs of one cycle. */
    private record Inputs(int data, int flags, boolean waiting, boolean ready) {

        static Inputs fetching(int data, int flags) {
            return new Inputs(data, flags, false, false);
        }
    }

    @Test
    void itIsDrawnCleanly() {
        ExampleChecks.assertCleanBody(ControlSheet.body());
        ExampleChecks.assertCleanBody(WhatFollowsSheet.body());
    }

    @Test
    void everyCodeRunsItsRowsWithEachFlag() {
        for (int code = 0; code < 2 * PAGE; code++) {
            for (int flags : FLAGS) {
                if (code >= PAGE) {
                    cycle(Inputs.fetching(PREFIX, flags));
                }
                run(code % PAGE, flags);
            }
        }
    }

    /** From a fetch to the end of the instruction; one that never ends is cleared. */
    private void run(int code, int flags) {
        cycle(Inputs.fetching(code, flags));
        for (int cycles = 1; row >= 0; cycles++) {
            if (cycles == ILLEGAL_CYCLES && row == Microcode.ILLEGAL) {
                assertThat(bench.takePause()).isPresent();
                clear();
                return;
            }
            cycle(new Inputs(random.nextInt(PAGE), flags, false, random.nextBoolean()));
        }
        assertThat(bench.takePause()).isEmpty();
    }

    @Test
    void waitsAndInterruptsStartOnlyWhereAnInstructionWould() {
        for (int cycles = 0; cycles < 20_000; cycles++) {
            int data = legalCode();
            // the core cannot wait in the middle of an instruction nor after CB
            boolean waiting = row < 0 && !prefixPage && random.nextInt(5) == 0;
            cycle(new Inputs(data, random.nextInt(16), waiting, random.nextInt(3) == 0));
            if (random.nextInt(500) == 0) {
                clear();
            }
        }
        assertThat(bench.takePause()).isEmpty();
    }

    private int legalCode() {
        int code = random.nextInt(8) == 0 ? PREFIX : random.nextInt(PAGE);
        return Microcode.rowOf(false, code) == Microcode.ILLEGAL ? 0 : code;
    }

    /** One cycle of the sheet and of what it has to do; ends after the clock's fall. */
    private void cycle(Inputs inputs) {
        bench.set(Net.WAITING, inputs.waiting()).set(Net.INTERRUPT_READY, inputs.ready())
                .set(Net.FLAGS, inputs.flags()).set(Net.DATA, inputs.data()).settle();
        boolean fetching = chooseRow(inputs);
        assertThat(bench.isOn(Net.FETCHING)).as("fetching, row %d", row).isEqualTo(fetching);
        assertThat(bench.number(Net.OPCODE)).as("opcode").isEqualTo(opcode);
        assertThat(bench.number(Net.COMPUTE)).as("first half of row %d", row)
                .isEqualTo(COMPUTE.word(row));
        assertThat(bench.number(Net.STORE)).as("second half of row %d", row).isEqualTo(STORE.word(row));
        advance(inputs.flags(), fetching);
        bench.rise();
        bench.fall();
    }

    private boolean chooseRow(Inputs inputs) {
        if (row >= 0) {
            return false;
        }
        if (inputs.waiting()) {
            row = Microcode.WAIT;
            return false;
        }
        if (inputs.ready() && !prefixPage) {
            row = Microcode.INTERRUPT;
            return false;
        }
        opcode = inputs.data();
        row = Microcode.rowOf(prefixPage, opcode);
        return true;
    }

    private void advance(int flags, boolean fetching) {
        MicroSignals.Next next = (MicroSignals.Next) Microcode.rows().get(row).get(MicroField.NEXT);
        boolean flag = (flags & (opcode >> 4 & 1) * CARRY_FLAG + (~opcode >> 4 & 1) * ZERO_FLAG) != 0;
        boolean condition = flag == ((opcode >> 3 & 1) == 1);
        if (fetching) {
            prefixPage = next == MicroSignals.Next.PREFIXED_FETCH;
        }
        row = switch (next) {
            case CONTINUE -> row + 1;
            case STAY -> row;
            case END, PREFIXED_FETCH -> -1;
            case END_UNLESS_CONDITION -> condition ? row + 1 : -1;
        };
    }

    private void clear() {
        bench.clearAtEdge();
        row = -1;
        prefixPage = false;
        opcode = 0;
    }

    /** No loop from the data to the address: whether it fetches does not wait for what is read. */
    @Test
    void fetchingDoesNotDependOnTheData() {
        bench.release(Net.DATA).settle();
        assertThat(bench.isOn(Net.FETCHING)).isTrue();
        for (int data = 0; data < PAGE; data++) {
            bench.set(Net.DATA, data).settle(() -> assertThat(bench.value(Net.FETCHING)).isEqualTo(Value.ONE));
        }
        bench.release(Net.DATA).settle(() -> assertThat(bench.value(Net.FETCHING)).isEqualTo(Value.ONE));
    }

    /** After an edge the microcode may pass by other rows, but never by one that writes on its way to another. */
    @Test
    void theRowsPassedByNeverPulseAWrite() {
        for (int code = 0; code < 2 * PAGE; code++) {
            if (code >= PAGE) {
                cycleCountingWrites(PREFIX);
            }
            do {
                cycleCountingWrites(code % PAGE);
            } while (row >= 0 && row != Microcode.ILLEGAL);
            if (row >= 0) {
                clear();
            }
        }
        assertThat(writeMoves).as("some rows do write").isPositive();
    }

    private boolean writes() {
        MicroField bus = MicroField.BUS;
        long code = bench.value(Net.COMPUTE).bits() >> bus.firstBitInHalf() & (1L << bus.width()) - 1;
        return bench.value(Net.FETCHING).equals(Value.ZERO) && code == MicroSignals.Bus.WRITE.ordinal();
    }

    private void cycleCountingWrites(int data) {
        bench.set(Net.DATA, data).settle();
        boolean fetching = chooseRow(Inputs.fetching(data, 0));
        advance(0, fetching);
        boolean[] last = {writes()};
        int[] changes = {0};
        bench.set(Net.CLK, 1).settle(() -> {
            changes[0] += writes() == last[0] ? 0 : 1;
            last[0] = writes();
        });
        assertThat(changes[0]).as("changes of the write after row %d", row).isLessThanOrEqualTo(1);
        writeMoves += changes[0];
        bench.fall();
    }

    @Test
    void anIllegalInstructionLightsAndPausesInsideAComponentToo() {
        CircuitBuilder outside = new CircuitBuilder("test");
        DefinitionBundle bundle = ControlSheet.bundle();
        bundle.all().forEach(outside::define);
        Component box = outside.placeByBox(SubcircuitTypes.typeIdOf(bundle.root().id()), 40, 0, Rotation.R0, Map.of(),
                "");
        for (Net net : Sheet.CONTROL.inputs()) {
            outside.attach(box, Sheet.CONTROL.pinIndex(net), StandardComponentTypes.INPUT_PIN,
                    Map.of(StandardComponentTypes.WIDTH, net.width()), net.text(), 4);
        }
        ExampleSimulation simulation = new ExampleSimulation(outside, Map.of());
        simulation.setInput(Net.DATA.text(), Value.of(Net.DATA.width(), ILLEGAL_OPCODE)).settle();
        assertThat(simulation.engine().takePauseRequest()).as("before the edge").isEmpty();
        simulation.setInput(Net.CLK.text(), Value.ONE);
        assertThat(simulation.engine().advanceUntilPause(1_000)).as("it pauses").isTrue();
        PauseNotice notice = simulation.engine().takePauseRequest().orElseThrow();
        assertThat(notice.messageKey()).isEqualTo(BreakpointTypes.STOPPED_EQUALS_MESSAGE);
        assertThat(notice.componentId()).startsWith(box.id().value());
    }

    @Test
    void theLightOfAnIllegalInstructionStaysUntilTheClear() {
        cycle(Inputs.fetching(ILLEGAL_OPCODE, 0));
        for (int cycles = 0; cycles < ILLEGAL_CYCLES; cycles++) {
            assertThat(bench.simulation().led("Illegal instruction")).isEqualTo(Value.ONE);
            cycle(Inputs.fetching(0, 0));
        }
        clear();
        assertThat(bench.simulation().led("Illegal instruction")).isEqualTo(Value.ZERO);
        assertThat(bench.isOn(Net.FETCHING)).isTrue();
    }
}
