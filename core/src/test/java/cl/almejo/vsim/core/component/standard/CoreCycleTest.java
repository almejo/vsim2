package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The core's bus logic on its own, without pins: a byte array stands for the memory. */
class CoreCycleTest {

    /** LD A,3E · LD HL,C000 · LD (HL),A · HALT. */
    private static final String PROGRAM = "3E 48 21 00 C0 77 76";
    private static final int WRITE_ADDRESS = 0xC000;

    private static final class ByteBus implements Sm83Bus {

        private final int[] memory = new int[0x10000];

        ByteBus(String program) {
            String[] bytes = program.split(" ");
            for (int index = 0; index < bytes.length; index++) {
                memory[index] = Integer.parseInt(bytes[index], 16);
            }
        }

        @Override
        public int read(int address) {
            return memory[address];
        }

        @Override
        public void write(int address, int value) {
            memory[address] = value;
        }
    }

    private static CoreCycle newCycle() {
        CoreCycle cycle = new CoreCycle(GameBoyCoreTypes.options(Map.of()));
        cycle.announce(0, false);
        return cycle;
    }

    /** One rising edge as the part does it: the edge with the memory's answer, then the next announcement. */
    private static void edge(CoreCycle cycle, ByteBus bus) {
        cycle.edge(bus);
        cycle.announce(0, false);
    }

    /** Runs edges until the announced cycle is a write. */
    private static void runToTheWrite(CoreCycle cycle, ByteBus bus) {
        for (int edge = 0; edge < 20 && cycle.access().kind() != Sm83Access.Kind.WRITE; edge++) {
            edge(cycle, bus);
        }
        assertThat(cycle.access().kind()).isEqualTo(Sm83Access.Kind.WRITE);
    }

    @Test
    void announcingAReadGoesBackSoTheEdgeRunsItWithTheAnswer() {
        CoreCycle cycle = newCycle();

        assertThat(cycle.access().kind()).isEqualTo(Sm83Access.Kind.READ);
        assertThat(cycle.access().address()).isZero();
        assertThat(cycle.state().registers().pc()).isZero();
        assertThat(cycle.wantsData()).isTrue();

        cycle.edge(new ByteBus(PROGRAM));

        assertThat(cycle.state().registers().pc()).isEqualTo(1);
        assertThat(cycle.instructionProgress().begun()).isEqualTo(1);
    }

    @Test
    void announcingAWriteKeepsTheProbesRunAndTheEdgeOnlyTakesIt() {
        ByteBus bus = new ByteBus(PROGRAM);
        CoreCycle cycle = newCycle();
        runToTheWrite(cycle, bus);
        Sm83State before = cycle.state();

        assertThat(cycle.access().address()).isEqualTo(WRITE_ADDRESS);
        assertThat(cycle.access().value()).isEqualTo(0x48);
        assertThat(cycle.wantsData()).isFalse();
        assertThat(cycle.state()).isEqualTo(before);

        cycle.edge(new Sm83Bus() {
            @Override
            public int read(int address) {
                throw new AssertionError("a write does not run again");
            }

            @Override
            public void write(int address, int value) {
                throw new AssertionError("a write does not run again");
            }
        });

        assertThat(cycle.state()).isNotEqualTo(before);
    }

    @Test
    void onlyAnAccessThatNeedsTheBusRaisesAStrobeAndResetOrALostBusDropIt() {
        ByteBus bus = new ByteBus(PROGRAM);
        CoreCycle cycle = newCycle();
        assertThat(cycle.reads(false)).isTrue();
        assertThat(cycle.writes(false)).isFalse();
        assertThat(cycle.reads(true)).as("RST = 1").isFalse();

        runToTheWrite(cycle, bus);
        assertThat(cycle.writes(false)).isTrue();
        assertThat(cycle.reads(false)).isFalse();
        assertThat(cycle.writes(true)).as("RST = 1").isFalse();

        cycle.announce(0, true);
        assertThat(cycle.writes(false)).as("the DMA has the bus").isFalse();
    }

    @Test
    void anAnnouncementRepeatedWithTheBusReleasedRunsTheCycleOnlyOnce() {
        ByteBus bus = new ByteBus(PROGRAM);
        CoreCycle repeated = newCycle();
        CoreCycle plain = newCycle();
        runToTheWrite(repeated, bus);
        runToTheWrite(plain, bus);

        repeated.announce(repeated.interrupts(), true);
        assertThat(repeated.released()).isTrue();
        repeated.announce(repeated.interrupts(), false);
        assertThat(repeated.released()).isFalse();
        assertThat(repeated.access()).isEqualTo(plain.access());

        edge(repeated, bus);
        edge(plain, bus);

        assertThat(repeated.state()).isEqualTo(plain.state());
    }

    @Test
    void theInterruptTakenIsKnownOnceItsCycleIsAnnounced() {
        // EI · NOP · NOP · NOP
        ByteBus bus = new ByteBus("FB 00 00 00");
        CoreCycle cycle = newCycle();
        edge(cycle, bus);
        for (int edge = 0; edge < 20 && cycle.interruptTaken() == 0; edge++) {
            cycle.edge(bus);
            cycle.announce(1, false);
        }

        assertThat(cycle.interruptTaken()).isEqualTo(1);
        assertThat(cycle.interrupts()).isEqualTo(1);
    }

    @Test
    void itSaysItWaitsInHalt() {
        ByteBus bus = new ByteBus("76 00");
        CoreCycle cycle = newCycle();
        assertThat(cycle.waiting()).isFalse();

        edge(cycle, bus);

        assertThat(cycle.waiting()).isTrue();
    }

    @Test
    void restoringASnapshotGoesOnExactlyAsBefore() {
        ByteBus bus = new ByteBus(PROGRAM);
        CoreCycle cycle = newCycle();
        runToTheWrite(cycle, bus);
        CoreCycle.Snapshot saved = cycle.save();
        Sm83State stateWhenSaved = cycle.state();
        edge(cycle, bus);
        Sm83State stateAfter = cycle.state();
        edge(cycle, bus);

        cycle.restore(saved);

        assertThat(cycle.state()).isEqualTo(stateWhenSaved);
        assertThat(cycle.access()).isEqualTo(saved.announced());
        assertThat(cycle.changed()).isEqualTo(saved.changed());
        edge(cycle, bus);
        assertThat(cycle.state()).isEqualTo(stateAfter);
    }

    @Test
    void resetGoesBackToTheStartAndKeepsTheCountOfInstructions() {
        ByteBus bus = new ByteBus(PROGRAM);
        CoreCycle cycle = newCycle();
        edge(cycle, bus);
        edge(cycle, bus);
        long begun = cycle.instructionProgress().begun();

        cycle.reset();
        cycle.announce(0, false);

        assertThat(cycle.state().registers().pc()).isZero();
        assertThat(cycle.changed()).isZero();
        assertThat(cycle.instructionProgress().begun()).isEqualTo(begun);
        assertThat(cycle.instructionProgress().beganAtLastEdge()).isFalse();
    }

    @Test
    void theProblemsAreTheOnesOfTheState() {
        // D3 is one of the opcodes the SM83 does not have
        ByteBus bus = new ByteBus("D3");
        CoreCycle cycle = newCycle();
        edge(cycle, bus);

        assertThat(cycle.problems("part")).singleElement()
                .satisfies(problem -> assertThat(problem.address()).isZero());
    }
}
