package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.BlockHarness;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState.MemoryState;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** «Escritura por bytes»: WE has a bit per byte of the word, bit 0 the lowest one. */
class RamByteWritesTest {

    private static final long OLD = 0x44332211L;
    private static final long NEW = 0xDDCCBBAAL;

    private static Map<String, Object> ram(int width, Object... extra) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put(MemoryTypes.WORDS, "16");
        parameters.put(MemoryTypes.WIDTH, width);
        parameters.put(MemoryTypes.BYTE_WRITES, MemoryTypes.BYTE_WRITES_YES);
        for (int index = 0; index < extra.length; index += 2) {
            parameters.put((String) extra[index], extra[index + 1]);
        }
        return parameters;
    }

    private static int pin(BlockHarness harness, String name) {
        return MemoryTypesTest.pinIndex(harness.type(), name);
    }

    private static BlockHarness selected(Map<String, Object> parameters) {
        BlockHarness harness = new BlockHarness(StandardComponentTypes.RAM, parameters);
        return harness.set(pin(harness, "CS"), 1).settle();
    }

    private static BlockHarness edge(BlockHarness harness) {
        return harness.set(pin(harness, "CLK"), 1).settle().set(pin(harness, "CLK"), 0).settle();
    }

    private static void write(BlockHarness harness, long address, Value data, long writeEnable) {
        harness.set(pin(harness, "A"), address).set(pin(harness, "D"), data).set(pin(harness, "WE"), writeEnable);
        edge(harness).set(pin(harness, "WE"), 0).settle();
    }

    private static void write(BlockHarness harness, long address, long data, long writeEnable) {
        write(harness, address, Value.of(harness.type().pin(pin(harness, "D")).width(), data), writeEnable);
    }

    private static Value read(BlockHarness harness, long address) {
        harness.set(pin(harness, "A"), address).settle();
        return harness.output(pin(harness, "Q"));
    }

    private static MemoryState shown(BlockHarness harness) {
        return (MemoryState) harness.memory().visibleState();
    }

    /** The bits of the bytes whose bit in {@code mask} is 1. */
    private static long bytes(int mask) {
        long bits = 0;
        for (int lane = 0; lane < Long.BYTES; lane++) {
            if ((mask >> lane & 1) != 0) {
                bits |= 0xFFL << lane * Byte.SIZE;
            }
        }
        return bits;
    }

    @Test
    void everyMaskWritesOnlyItsBytesOfA32BitWord() {
        BlockHarness harness = selected(ram(32));
        for (int mask = 0; mask < 16; mask++) {
            write(harness, 3, OLD, 0xF);
            write(harness, 3, NEW, mask);
            long expected = OLD & ~bytes(mask) | NEW & bytes(mask);
            assertThat(read(harness, 3)).as("mask %s", mask).isEqualTo(Value.of(32, expected));
            assertThat(shown(harness).lastWrite().writtenBits()).as("written by mask %s", mask)
                    .isEqualTo(mask == 0 ? 0xFFFF_FFFFL : bytes(mask));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {16, 64})
    void theHighestByteOfTheWidthHasTheHighestBitOfWe(int width) {
        BlockHarness harness = selected(ram(width));
        int lanes = width / Byte.SIZE;
        assertThat(harness.type().pin(pin(harness, "WE")).width()).isEqualTo(lanes);
        write(harness, 1, 0, (1L << lanes) - 1);
        write(harness, 1, -1L, 1L << lanes - 1);
        assertThat(read(harness, 1)).isEqualTo(Value.of(width, 0xFFL << width - Byte.SIZE));
    }

    @Test
    void theRisingEdgeWritesTheBytesToo() {
        BlockHarness harness = selected(ram(32, StandardParameters.EDGE.name(), StandardParameters.RISING));
        harness.set(pin(harness, "A"), 2).set(pin(harness, "D"), NEW).set(pin(harness, "WE"), 0b0101)
                .set(pin(harness, "CLK"), 1).settle();
        assertThat(read(harness, 2)).isEqualTo(Value.of(32, NEW & bytes(0b0101)));
    }

    @Test
    void levelWritingCountsOneWriteWhileAddressBytesAndWordStayTheSame() {
        BlockHarness harness = selected(ram(32, MemoryTypes.WRITE, MemoryTypes.WRITE_LEVEL));
        harness.set(pin(harness, "A"), 5).set(pin(harness, "D"), NEW).set(pin(harness, "WE"), 0b0001).settle();
        harness.set(pin(harness, "D"), 0x11CCBBAAL).settle();
        assertThat(shown(harness).lastWrite().count()).as("the written byte did not change").isEqualTo(1);
        harness.set(pin(harness, "WE"), 0b0011).settle();
        assertThat(shown(harness).lastWrite().count()).as("other bytes").isEqualTo(2);
        harness.set(pin(harness, "D"), 0x11CCBBABL).settle();
        assertThat(shown(harness).lastWrite().count()).as("another word").isEqualTo(3);
        assertThat(read(harness, 5)).isEqualTo(Value.of(32, 0xBBABL));
    }

    @Test
    void onlyTheWrittenBytesOfDNeedToBeDefinedAndAnUndefinedOneReadsZ() {
        BlockHarness harness = selected(ram(32));
        write(harness, 4, OLD, 0xF);
        // bytes 2 and 3 of D are in Z; only byte 2 is written
        write(harness, 4, new Value(32, 0x0000_00AAL, 0xFFFF_0000L, false), 0b0101);
        assertThat(read(harness, 4)).isEqualTo(new Value(32, 0x4400_22AAL, 0x00FF_0000L, false));
        assertThat(shown(harness).undefinedWindowWords()).isNotZero();

        write(harness, 4, NEW, 0b0100);
        assertThat(read(harness, 4)).isEqualTo(Value.of(32, 0x44CC_22AAL));
        assertThat(shown(harness).undefinedWindowWords()).isZero();
    }

    @Test
    void aConflictOnWeWritesNothingAndAWeInZCountsAsZero() {
        BlockHarness harness = selected(ram(32));
        write(harness, 2, OLD, 0xF);
        harness.set(pin(harness, "D"), NEW).conflict(pin(harness, "WE"));
        edge(harness);
        assertThat(read(harness, 2)).isEqualTo(Value.of(32, OLD));
        harness.set(pin(harness, "WE"), new Value(4, 0b0001, 0b1110, false));
        edge(harness);
        assertThat(read(harness, 2)).isEqualTo(Value.of(32, OLD & ~0xFFL | 0xAAL));
    }

    @Test
    void looseWePinsTakeThePlaceOfWeOnePerByteAndWorkOneByOne() {
        BlockHarness harness = selected(ram(16, MemoryTypes.CONNECTION, MemoryTypes.CONNECTION_PINS));
        List<String> names = harness.type().pins().stream().map(PinSpec::name).toList();
        int first = names.indexOf("WE0");
        assertThat(names.subList(first, first + 4)).containsExactly("WE0", "WE1", "CS", "CLK");
        assertThat(names).doesNotContain("WE");

        harness.set(pin(harness, "D0"), 1).set(pin(harness, "D8"), 1).set(pin(harness, "WE1"), 1);
        edge(harness);
        assertThat(harness.memory().liveContents().word(0)).isEqualTo(0x0100);

        harness.set(pin(harness, "WE0"), 1).conflict(pin(harness, "WE1")).set(pin(harness, "D8"), 0);
        edge(harness);
        assertThat(harness.memory().liveContents().word(0)).as("the byte of the conflict stays").isEqualTo(0x0101);

        harness.set(pin(harness, "WE1"), 1).release(pin(harness, "D9"));
        edge(harness);
        assertThat(shown(harness).undefinedWindowWords()).isNotZero();
        assertThat(harness.memory().liveContents().word(0)).as("the undefined byte is kept as 0").isEqualTo(0x0001);
    }

    @Test
    void bothSidesOfARewindKeepTheUndefinedBytesAndTheBytesOfTheLastWrite() {
        BlockHarness harness = selected(ram(32));
        write(harness, 4, new Value(32, 0x11L, 0xFFFF_FF00L, false), 0b0011);
        BehaviorState before = harness.memory().saveState();
        Object shownBefore = shown(harness);

        write(harness, 4, NEW, 0b1110);
        BehaviorState after = harness.memory().saveState();
        Object shownAfter = shown(harness);

        harness.memory().restoreState(before);
        assertThat(harness.memory().saveState()).isEqualTo(before);
        assertThat(shown(harness)).isEqualTo(shownBefore);
        assertThat(shown(harness).lastWrite().writtenBits()).isEqualTo(0xFFFFL);
        harness.memory().restoreState(after);
        assertThat(harness.memory().saveState()).isEqualTo(after);
        assertThat(shown(harness)).isEqualTo(shownAfter);
    }

    @Test
    void offOrOnAWidthWithoutBytesThePinsAreTheSameAsEver() {
        ComponentType ram = StandardComponentTypes.registry().require(StandardComponentTypes.RAM);
        for (int width : new int[] {1, 8, 12, 16, 32, 64}) {
            for (String connection : List.of(MemoryTypes.CONNECTION_BUS, MemoryTypes.CONNECTION_PINS)) {
                Map<String, Object> plain = Map.of(MemoryTypes.WIDTH, width, MemoryTypes.CONNECTION, connection);
                Map<String, Object> off = ram(width, MemoryTypes.CONNECTION, connection, MemoryTypes.BYTE_WRITES,
                        MemoryTypes.BYTE_WRITES_NO);
                off.put(MemoryTypes.WORDS, "256");
                assertThat(ram.specializedFor(off).pins()).isEqualTo(ram.specializedFor(plain).pins());
                if (width < 16 || width == 12) {
                    Map<String, Object> ignored = new HashMap<>(off);
                    ignored.put(MemoryTypes.BYTE_WRITES, MemoryTypes.BYTE_WRITES_YES);
                    assertThat(ram.specializedFor(ignored).pins()).isEqualTo(ram.specializedFor(plain).pins());
                }
            }
        }
    }

    @Test
    void theParameterIsOfferedOnlyForWordsOf16And32And64Bits() {
        ComponentType ram = StandardComponentTypes.registry().require(StandardComponentTypes.RAM);
        assertThat(ram.parameterNamed(MemoryTypes.BYTE_WRITES)).hasValueSatisfying(parameter -> {
            assertThat(parameter.defaultValue()).isEqualTo(MemoryTypes.BYTE_WRITES_NO);
            assertThat(List.of(1, 8, 16, 24, 32, 64).stream()
                    .filter(width -> ram.isEnabled(parameter, Map.of(MemoryTypes.WIDTH, width))))
                    .containsExactly(16, 32, 64);
        });
    }
}
