package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyMap;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** What leaves the DMG-CPU on its pins (spec 2026-12-23-dmg-cpu §3), with a cartridge and a work RAM outside. */
class DmgCpuBusTest {

    private static final int WRITTEN = 0x5A;
    private static final int DMA_LENGTH = 160;

    private static GameBoyConsoleRig chip(byte[] image) {
        return GameBoyConsoleRig.chip(image, GameBoyCoreTypes.READ_FF);
    }

    private static DmgCpuState shown(GameBoyConsoleRig rig) {
        return (DmgCpuState) rig.engine().snapshot().componentState(GameBoyConsoleRig.CHIP);
    }

    /**
     * Runs until the cycle about to run is a {@code kind} at {@code address}, past the write that turns the screen off
     * (the only one of a 0).
     */
    private static void runTo(GameBoyConsoleRig rig, Sm83Access.Kind kind, int address) {
        for (int edge = 0; edge < 4_000; edge++) {
            Sm83Access next = shown(rig).core().next();
            boolean screenOff = next.kind() == Sm83Access.Kind.WRITE && next.value() == 0;
            if (next.kind() == kind && next.address() == address && !screenOff) {
                return;
            }
            rig.edge();
        }
        throw new AssertionError("no " + kind + " at " + Integer.toHexString(address));
    }

    /** Screen off (nothing is blocked), 5A written to {@code address} and read back into B; then it stays there. */
    private static byte[] writeAndRead(int address) {
        String bytes = "%02X %02X".formatted(address & 0xFF, address >> 8);
        return GameBoyProgram.main("AF E0 40  3E 5A EA " + bytes + " FA " + bytes + " 47  18 FE").image();
    }

    /** The first and the last address of each row of the map. */
    static IntStream theEndsOfEachRow() {
        return GameBoyMap.ROWS.stream().flatMapToInt(row -> IntStream.of(row.first(), row.last())).distinct();
    }

    @ParameterizedTest
    @MethodSource("theEndsOfEachRow")
    void onlyTheCartridgesAndTheWorkRamsAddressesGetAStrobe(int address) {
        GameBoyConsoleRig rig = chip(writeAndRead(address));
        boolean outside = DmgCpuComparison.isOutside(address);

        runTo(rig, Sm83Access.Kind.WRITE, address);

        assertThat(rig.net("A")).isEqualTo(Value.of(16, address));
        assertThat(rig.net("DO")).isEqualTo(Value.of(8, WRITTEN));
        assertThat(rig.net("WR")).isEqualTo(Value.of(outside));
        assertThat(rig.net("RD")).isEqualTo(Value.ZERO);
        assertThat(rig.net("CS")).isEqualTo(Value.of(address >= 0xC000 && address <= 0xDFFF));

        rig.edge();
        runTo(rig, Sm83Access.Kind.READ, address);

        assertThat(rig.net("A")).isEqualTo(Value.of(16, address));
        assertThat(rig.net("RD")).isEqualTo(Value.of(outside));
        assertThat(rig.net("WR")).isEqualTo(Value.ZERO);
        rig.edges(2);
        if (GameBoyMap.rowsAt(address).getFirst().owner() == GameBoyMap.Owner.NOBODY) {
            assertThat(shown(rig).core().state().registers().b()).as("Leer FF").isEqualTo(0xFF);
        }
    }

    @Test
    void aWriteToTheVramTheHighRamAndTheWorkRamIsReadBack() {
        for (int address : new int[] {0x8000, 0x9FFF, 0xFE00, 0xFF80, 0xC000, 0xDFFF}) {
            GameBoyConsoleRig rig = chip(writeAndRead(address));
            rig.edges(40);

            assertThat(shown(rig).core().state().registers().b()).as(Integer.toHexString(address)).isEqualTo(WRITTEN);
        }
    }

    @Test
    void withDetenerYAvisarAReadOfTheEchoStopsTheCore() {
        GameBoyConsoleRig rig = GameBoyConsoleRig.chip(writeAndRead(0xE000), GameBoyCoreTypes.STOP_AND_WARN);
        rig.edges(40);

        assertThat(shown(rig).core().state().mode()).isEqualTo(Sm83State.Mode.STOPPED_BY_PROBLEM);
        SimulationSnapshot snapshot = rig.engine().snapshot();
        assertThat(snapshot.problems()).contains(GameBoyCoreProblem.of(GameBoyConsoleRig.CHIP,
                GameBoyCoreProblem.Cause.UNANSWERED_READ, 0xE000));
    }

    @Test
    void theOutputsMoveOneUnitAfterTheEdge() {
        GameBoyConsoleRig rig = chip(writeAndRead(0xC000));
        runTo(rig, Sm83Access.Kind.WRITE, 0xC000);

        rig.engine().setInput(GameBoyConsoleRig.CLOCK, Value.ONE);

        assertThat(rig.net("WR")).as("at the edge").isEqualTo(Value.ONE);
        rig.engine().advance(1);
        assertThat(rig.net("WR")).as("a unit later").isEqualTo(Value.ZERO);
    }

    @Test
    void resetDropsTheStrobesAtOnceAndTheWorkRamKeepsItsByte() {
        GameBoyConsoleRig rig = chip(writeAndRead(0xC000));
        runTo(rig, Sm83Access.Kind.WRITE, 0xC000);

        rig.engine().setInput(GameBoyConsoleRig.RESET, Value.ONE);
        rig.engine().advance(1);

        assertThat(rig.net("WR")).isEqualTo(Value.ZERO);
        rig.edge();
        assertThat(rig.net("RD")).as("the first read waits for RST").isEqualTo(Value.ZERO);
        assertThat(rig.ram().count()).isZero();
        rig.set(GameBoyConsoleRig.RESET, Value.ZERO);
        assertThat(rig.net("RD")).isEqualTo(Value.ONE);
        assertThat(rig.net("A")).isEqualTo(Value.of(16, GameBoyProgram.START));
    }

    @Test
    void aDmaFromTheWorkRamPutsIts160AddressesOnTheBusWithRd() {
        GameBoyConsoleRig rig = chip(DmgCpuPrograms.directMemoryAccess("C1", "2C"));
        List<Long> addresses = new ArrayList<>();
        for (int edge = 0; edge < 4_000 && shown(rig).video().video().dma().copied() < DMA_LENGTH - 1; edge++) {
            rig.edge();
            if (shown(rig).core().busReleased()) {
                assertThat(rig.net("WR")).as("nothing is written during the DMA").isEqualTo(Value.ZERO);
                if (rig.net("RD").equals(Value.ONE)) {
                    assertThat(rig.net("CS")).isEqualTo(Value.ONE);
                    addresses.add(rig.net("A").bits());
                }
            }
        }

        assertThat(addresses).containsExactlyElementsOf(IntStream.range(0, DMA_LENGTH)
                .mapToObj(index -> (long) (DmgCpuPrograms.FILLED_PAGE << 8) + index).toList());
    }

    @Test
    void aDmaFromTheCartridgeReadsItsBytesWithRd() {
        GameBoyConsoleRig rig = chip(DmgCpuPrograms.directMemoryAccess("02", "2C"));
        for (int edge = 0; edge < 4_000 && shown(rig).video().video().dma().copied() < DMA_LENGTH - 1; edge++) {
            rig.edge();
        }
        rig.edges(1);

        assertThat(shown(rig).video().video().oam().get(0)).as("the byte at 0200").isEqualTo(0xCD);
        assertThat(shown(rig).video().video().oam().get(2)).as("the byte at 0202").isEqualTo(0xFF);
        assertThat(shown(rig).video().video().oam().get(3)).as("the byte at 0203").isEqualTo(0xFA);
    }

    @Test
    void aDmaFromTheVramStaysInside() {
        GameBoyConsoleRig rig = chip(DmgCpuPrograms.directMemoryAccess("80", "2C"));
        int cyclesOfTheDma = 0;
        for (int edge = 0; edge < 4_000 && shown(rig).video().video().dma().copied() < DMA_LENGTH - 1; edge++) {
            rig.edge();
            if (shown(rig).core().busReleased()) {
                cyclesOfTheDma++;
                assertThat(List.of(rig.net("RD"), rig.net("WR"))).containsOnly(Value.ZERO);
            }
        }

        assertThat(cyclesOfTheDma).isEqualTo(DMA_LENGTH + 1);
    }

    @Test
    void theWorkRamNeverTakesAStrayWriteWhenADmaStartsAndEnds() {
        GameBoyConsoleRig rig = chip(DmgCpuPrograms.directMemoryAccess("C1", "08"));
        for (int edge = 0; edge < 4_000; edge++) {
            Sm83Access next = shown(rig).core().next();
            boolean writes = next.kind() == Sm83Access.Kind.WRITE && !shown(rig).core().busReleased()
                    && next.address() >= 0xC000 && next.address() <= 0xDFFF;
            long before = writes ? next.value() : 0;
            MemoryContents memoryBefore = rig.ram();
            rig.edge();
            if (writes) {
                assertThat(rig.ram().word(next.address())).isEqualTo(before);
                memoryBefore = memoryBefore.with(next.address(), before);
            }
            assertThat(rig.ram()).as("edge %d", edge).isEqualTo(memoryBefore);
        }
    }
}
