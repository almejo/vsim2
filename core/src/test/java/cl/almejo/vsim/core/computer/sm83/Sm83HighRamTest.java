package cl.almejo.vsim.core.computer.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * The «RAM alta interna» (spec 2026-12-21 §3 and §7): 127 bytes at FF80–FFFE and IE at FFFF inside the core. The
 * accesses there never reach the bus, and IE masks the interrupts only with it.
 */
class Sm83HighRamTest {

    private static final int START = 0xC000;
    private static final int LOAD_A = 0x3E;
    private static final int LDH_STORE = 0xE0;
    private static final int LDH_LOAD = 0xF0;
    private static final int NOP = 0x00;
    private static final int EI = 0xFB;
    private static final Sm83Options INSIDE = new Sm83Options(START, Sm83Options.StartRegisters.ZERO, false, true);

    private static Sm83Bench inside(int... program) {
        return new Sm83Bench(INSIDE).start(Sm83StartState.at(START).sp(0xD000)).load(START, program);
    }

    @Test
    void anAccessToHighRamStaysInsideAndTheBusSeesOnlyTheFetches() {
        Sm83Bench bench = inside(LOAD_A, 0x3C, LDH_STORE, 0x85, LOAD_A, 0x00, LDH_LOAD, 0x85);

        bench.instructions(4);

        assertThat(bench.state().registers().a()).isEqualTo(0x3C);
        assertThat(bench.bus.writes()).isZero();
        assertThat(bench.bus.reads()).isEqualTo(8);
        assertThat(bench.accesses).contains(new Sm83Access(0xFF85, 0x3C, Sm83Access.Kind.WRITE, true),
                new Sm83Access(0xFF85, 0x3C, Sm83Access.Kind.READ, true));
        assertThat(bench.state().highRam().at(0xFF85)).isEqualTo(0x3C);
    }

    @Test
    void withoutThePropertyEveryAccessGoesOutside() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START)).load(START, LOAD_A, 0x3C, LDH_STORE, 0x85);

        bench.instructions(2);

        assertThat(bench.bus.at(0xFF85)).isEqualTo(0x3C);
        assertThat(bench.bus.writes()).isOne();
        assertThat(bench.state().highRam()).isNull();
        assertThat(bench.accesses).noneMatch(Sm83Access::inside);
    }

    @Test
    void interruptEnableMasksTheRequestsOnlyWithTheProperty() {
        Sm83Bench masked = inside(LOAD_A, 0b00100, LDH_STORE, 0xFF, EI, NOP, NOP, NOP);
        masked.instructions(4);
        masked.interruptsRequested = 0b00001;
        masked.instruction();
        assertThat(masked.state().registers().pc()).isEqualTo(START + 7);
        masked.interruptsRequested = 0b00101;
        masked.instruction();
        assertThat(masked.state().registers().pc()).isEqualTo(0x50);

        Sm83Bench unmasked = new Sm83Bench().start(Sm83StartState.at(START).sp(0xD000).ime(true))
                .load(START, NOP, NOP);
        unmasked.interruptsRequested = 0b00001;
        unmasked.instruction();
        assertThat(unmasked.state().registers().pc()).isEqualTo(0x40);
    }

    @Test
    void aResetClearsTheHighRamAndIe() {
        Sm83Bench bench = inside(LOAD_A, 0x3C, LDH_STORE, 0xFF, LDH_STORE, 0x90);
        bench.instructions(3);
        assertThat(bench.state().highRam().interruptEnable()).isEqualTo(0x3C);

        bench.core.reset();

        assertThat(bench.state().highRam()).isEqualTo(Sm83HighRam.empty());
    }

    @Test
    void anOutsideAccessDuringDmaStopsWithTheNewProblemAndNeverTouchesTheBus() {
        Sm83Bench bench = inside(0xFA, 0x00, 0xC0);
        bench.busReleased = true;

        bench.instruction();

        assertThat(bench.state().problem()).isEqualTo(new Sm83Problem(Sm83Problem.Kind.BUS_DURING_DMA, START));
        assertThat(bench.bus.reads()).isZero();
    }

    @Test
    void codeRunningFromHighRamDuringDmaWorks() {
        Sm83HighRam code = Sm83HighRam.empty().with(0xFF80, 0x3C).with(0xFF81, 0x3C).with(0xFF82, LOAD_A)
                .with(0xFF83, 0x7A).with(0xFF84, LDH_STORE).with(0xFF85, 0x90).with(0xFF86, LDH_LOAD)
                .with(0xFF87, 0x90);
        Sm83Bench bench = new Sm83Bench(INSIDE).start(Sm83StartState.at(0xFF80).highRam(code));
        bench.busReleased = true;

        bench.instructions(5);

        assertThat(bench.state().problem()).isNull();
        assertThat(bench.state().registers().a()).isEqualTo(0x7A);
        assertThat(bench.bus.reads() + bench.bus.writes()).isZero();
        assertThat(bench.accesses).allMatch(access -> access.kind() == Sm83Access.Kind.NONE || access.inside());
    }

    @Test
    void ffffCountsAsTheBusDuringDma() {
        Sm83Bench bench = new Sm83Bench(INSIDE).start(Sm83StartState.at(0xFF80).highRam(
                Sm83HighRam.empty().with(0xFF80, LDH_LOAD).with(0xFF81, 0xFF)));
        bench.busReleased = true;

        bench.instruction();

        assertThat(bench.state().problem()).isEqualTo(new Sm83Problem(Sm83Problem.Kind.BUS_DURING_DMA, 0xFFFF));
        assertThat(bench.bus.reads()).isZero();
    }

    @Test
    void withReadFfDuringDmaAReadIsFfAWriteIsLostAndTheFirstAddressIsKeptAsAWarning() {
        Sm83Options readFf = new Sm83Options(START, Sm83Options.StartRegisters.ZERO, true, true);
        Sm83HighRam code = Sm83HighRam.empty().with(0xFF80, 0xFA).with(0xFF81, 0x00).with(0xFF82, 0xC0)
                .with(0xFF83, 0xEA).with(0xFF84, 0x00).with(0xFF85, 0xD0);
        Sm83Bench bench = new Sm83Bench(readFf).start(Sm83StartState.at(0xFF80).highRam(code));
        bench.busReleased = true;

        bench.instructions(2);

        assertThat(bench.state().problem()).isNull();
        assertThat(bench.state().registers().a()).isEqualTo(0xFF);
        assertThat(bench.state().busDuringDmaAddress()).isEqualTo(0xC000);
        assertThat(bench.bus.reads() + bench.bus.writes()).isZero();
    }

    @Test
    void withoutThePropertyEveryAccessDuringDmaIsOutsideSoTheFirstFetchStops() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START)).load(START, NOP);
        bench.busReleased = true;

        bench.cycle();

        assertThat(bench.state().problem()).isEqualTo(new Sm83Problem(Sm83Problem.Kind.BUS_DURING_DMA, START));
    }

    @Test
    void theStateTakenAtEveryCycleAcrossADmaRestoresToTheSameFuture() {
        Sm83HighRam code = Sm83HighRam.empty().with(0xFF80, LOAD_A).with(0xFF81, 0x42).with(0xFF82, LDH_STORE)
                .with(0xFF83, 0x90).with(0xFF84, 0x3C).with(0xFF85, 0x18).with(0xFF86, 0xFA);
        Sm83Bench bench = new Sm83Bench(INSIDE).start(Sm83StartState.at(0xFF80).highRam(code));
        for (int cycle = 0; cycle < 24; cycle++) {
            bench.busReleased = cycle >= 3 && cycle < 17;
            Sm83State before = bench.state();
            bench.cycle();
            Sm83State after = bench.state();
            bench.core.restore(before);
            bench.cycle();
            assertThat(bench.state()).as("cycle %d", cycle).isEqualTo(after);
        }
    }
}
