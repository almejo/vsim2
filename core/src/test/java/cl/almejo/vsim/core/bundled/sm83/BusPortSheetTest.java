package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.core.value.Value;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The bus port against what each access has to do on the pins and inside. */
class BusPortSheetTest {

    private static final int BYTE = 0xFF;
    private static final int DATA_WIDTH = Net.DATA_IN.width();
    private static final int INTERRUPT_LINES = 0b11111;
    private static final int ENABLE_ADDRESS = Sm83HighRam.INTERRUPT_ENABLE_ADDRESS;
    private static final int FIRST_INSIDE = 0xFF80;
    /** Around both ends of what is inside, and some addresses that differ from one inside in a single bit. */
    private static final List<Integer> ADDRESSES = List.of(0x0000, 0x0080, 0x7FFF, 0x7F80, 0x8000, 0xC000, 0xFEFF,
            0xFF00, 0xFF44, 0xFF7E, 0xFF7F, FIRST_INSIDE, 0xFF81, 0xFFC0, 0xFFFD, 0xFFFE, ENABLE_ADDRESS);

    private final Random random = new Random(20261225);
    private final WiredSheetBench bench = new WiredSheetBench(BusPortSheet.body());
    private Sm83HighRam inside = Sm83HighRam.empty();
    private Port port = new Port(MicroSignals.Bus.NONE, false, 0, 0, Value.of(DATA_WIDTH, 0), false, false);

    /** The inputs of the port in a cycle. */
    private record Port(MicroSignals.Bus access, boolean fetching, int address, int result, Value answer, boolean dma,
                        boolean reset) {

        boolean reads() {
            return fetching || access == MicroSignals.Bus.READ;
        }

        boolean writes() {
            return !fetching && access == MicroSignals.Bus.WRITE;
        }

        boolean isInside() {
            return Sm83HighRam.covers(address) && !(dma && address == ENABLE_ADDRESS);
        }

        Port withDma(boolean released) {
            return new Port(access, fetching, address, result, answer, released, reset);
        }

        Port withReset(boolean pressed) {
            return new Port(access, fetching, address, result, answer, dma, pressed);
        }

        Port withAnswer(Value given) {
            return new Port(access, fetching, address, result, given, dma, reset);
        }
    }

    private WiredSheetBench apply(Port next) {
        port = next;
        return bench.set(Net.COMPUTE, computeWord(next.access())).set(Net.FETCHING, next.fetching())
                .set(Net.ADDRESS, next.address()).set(Net.RESULT, next.result()).set(Net.DATA_IN, next.answer())
                .set(Net.DMA, next.dma()).set(Net.RST, next.reset());
    }

    /** The first half of a word with this access and anything in its other fields. */
    private long computeWord(MicroSignals.Bus access) {
        long mask = (1L << MicroField.BUS.width()) - 1 << MicroField.BUS.firstBitInHalf();
        return random.nextInt(1 << MicroField.HALF_WIDTH) & ~mask
                | (long) access.ordinal() << MicroField.BUS.firstBitInHalf();
    }

    private void settleAndCheck(Port next) {
        apply(next).settle();
        boolean outside = !next.reset() && !next.isInside();
        checkPin(Net.ADDRESS_PINS, next.address());
        checkPin(Net.DATA_OUT, next.writes() ? next.result() : 0);
        checkPin(Net.READ, outside && next.reads() ? 1 : 0);
        checkPin(Net.WRITE, outside && next.writes() ? 1 : 0);
        assertThat(bench.number(Net.INTERRUPT_ENABLE)).as("enabled")
                .isEqualTo(inside.interruptEnable() & INTERRUPT_LINES);
        assertThat(bench.number(Net.DATA)).as("data, %s", next).isEqualTo(data(next));
    }

    /** {@code number} on the pin, or Z while the bus is the copy's. */
    private void checkPin(Net net, int number) {
        assertThat(bench.value(net)).as("%s, %s", net, port)
                .isEqualTo(port.dma() ? Value.highImpedance(net.width()) : Value.of(net.width(), number));
    }

    private long data(Port next) {
        if (next.isInside()) {
            return inside.at(next.address());
        }
        // what nobody drives reads 1
        return next.dma() ? BYTE : next.answer().bits() | next.answer().highImpedanceMask();
    }

    private void edge() {
        if (port.reset()) {
            bench.clearAtEdge();
            inside = inside.with(ENABLE_ADDRESS, 0);
            return;
        }
        if (port.writes() && port.isInside()) {
            inside = inside.with(port.address(), port.result());
        }
        bench.rise();
        bench.fall();
    }

    /** What the bus answers: a byte, nothing, or a byte with some bits nobody drives. */
    private Value answer() {
        return switch (random.nextInt(4)) {
            case 0 -> Value.highImpedance(DATA_WIDTH);
            case 1 -> {
                int driven = random.nextInt(BYTE + 1);
                yield new Value(DATA_WIDTH, random.nextInt(BYTE + 1) & driven, ~driven & BYTE, false);
            }
            default -> Value.of(DATA_WIDTH, random.nextInt(BYTE + 1));
        };
    }

    private Port port(MicroSignals.Bus access, boolean fetching, int address, boolean dma, boolean reset) {
        return new Port(access, fetching, address, random.nextInt(BYTE + 1), answer(), dma, reset);
    }

    private MicroSignals.Bus anyAccess() {
        return MicroSignals.Bus.values()[random.nextInt(MicroSignals.Bus.values().length)];
    }

    @Test
    void itIsDrawnCleanly() {
        ExampleChecks.assertCleanBody(BusPortSheet.body());
        ExampleChecks.assertCleanBody(InsideMemorySheet.body());
    }

    @Test
    void everyKindOfCycleAtEveryKindOfAddress() {
        for (int address : ADDRESSES) {
            for (MicroSignals.Bus access : MicroSignals.Bus.values()) {
                for (int bits = 0; bits < 8; bits++) {
                    settleAndCheck(port(access, (bits & 1) == 1, address, (bits & 2) == 2, (bits & 4) == 4));
                    edge();
                }
            }
        }
    }

    @Test
    void theHighMemoryAndTheEnableKeepWhatIsWritten() {
        for (int address = FIRST_INSIDE; address <= ENABLE_ADDRESS; address++) {
            settleAndCheck(port(MicroSignals.Bus.WRITE, false, address, false, false));
            edge();
        }
        for (int address = FIRST_INSIDE; address <= ENABLE_ADDRESS; address++) {
            settleAndCheck(port(MicroSignals.Bus.READ, false, address, false, false));
        }
    }

    /** DMA and RST go up and down between two edges, and the pins follow; what is stored is what the edge sees. */
    @Test
    void theBusChangesHandsInTheMiddleOfACycle() {
        for (int cycles = 0; cycles < 5_000; cycles++) {
            int address = random.nextInt(3) == 0 ? random.nextInt(0x10000) : FIRST_INSIDE - 8 + random.nextInt(136);
            Port first = port(anyAccess(), random.nextInt(3) == 0, address, random.nextInt(4) == 0, false);
            settleAndCheck(first);
            settleAndCheck(first.withDma(!first.dma()));
            settleAndCheck(port.withAnswer(answer()));
            settleAndCheck(port.withReset(true));
            settleAndCheck(port.withReset(random.nextInt(20) == 0));
            if (random.nextBoolean()) {
                settleAndCheck(port.withDma(first.dma()));
            }
            edge();
            settleAndCheck(port.withReset(false));
        }
    }

    /** Whatever the ROM passes by while an opcode is being read, nothing is written. */
    @Test
    void aFetchNeverPulsesAWrite() {
        settleAndCheck(port(MicroSignals.Bus.NONE, true, 0x0100, false, false));
        for (int changes = 0; changes < 3_000; changes++) {
            int address = ADDRESSES.get(random.nextInt(ADDRESSES.size()));
            apply(port(MicroSignals.Bus.WRITE, true, address, random.nextInt(4) == 0, false))
                    .settle(() -> assertThat(bench.value(Net.WRITE)).isNotEqualTo(Value.ONE));
        }
    }

    /** From one cycle to the next the write strobe moves once at most, when the address comes with the row. */
    @Test
    void writingOutsideMovesTheStrobeOnce() {
        settleAndCheck(port(MicroSignals.Bus.NONE, true, 0x0100, false, false));
        for (int changes = 0; changes < 3_000; changes++) {
            Value[] last = {bench.value(Net.WRITE)};
            int[] moves = {0};
            apply(port(anyAccess(), random.nextInt(3) == 0, random.nextInt(FIRST_INSIDE), false, false)).settle(() -> {
                moves[0] += bench.value(Net.WRITE).equals(last[0]) ? 0 : 1;
                last[0] = bench.value(Net.WRITE);
            });
            assertThat(moves[0]).as("moves of the strobe, %s", port).isLessThanOrEqualTo(1);
        }
    }
}
