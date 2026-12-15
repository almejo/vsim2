package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.BlockHarness;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.memory.MemoryPages;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The saved state of a RAM or a ROM («volver atrás», spec §4.2, §4.7): words, undefined words, statistics and access
 * counters come back; photos share the pages nothing wrote.
 */
class MemoryBehaviorStateTest {

    private static final long SIXTY_FOUR_K = 65_536;

    private static Map<String, Object> ram(long words) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put(MemoryTypes.WORDS, String.valueOf(words));
        parameters.put(MemoryTypes.WIDTH, 8);
        return parameters;
    }

    private static int pin(BlockHarness harness, String name) {
        return MemoryTypesTest.pinIndex(harness.type(), name);
    }

    private static BlockHarness selectedRam(long words) {
        BlockHarness harness = new BlockHarness(StandardComponentTypes.RAM, ram(words));
        return harness.set(pin(harness, "CS"), 1).settle();
    }

    /** Writes {@code value} at {@code address} with a full clock cycle (WE back to 0 afterwards). */
    private static void write(BlockHarness harness, long address, Value value) {
        harness.set(pin(harness, "A"), address).set(pin(harness, "D"), value).set(pin(harness, "WE"), 1)
                .set(pin(harness, "CLK"), 1).settle().set(pin(harness, "CLK"), 0).settle()
                .set(pin(harness, "WE"), 0).settle();
    }

    private static void write(BlockHarness harness, long address, long value) {
        write(harness, address, Value.of(8, value));
    }

    private static Value read(BlockHarness harness, long address) {
        harness.set(pin(harness, "A"), address).settle();
        return harness.output(pin(harness, "Q"));
    }

    private static MemoryBehaviorState photo(BlockHarness harness) {
        return (MemoryBehaviorState) harness.memory().saveState();
    }

    @Test
    void aRamRewoundGetsBackItsWordsItsStatisticsAndItsCounters() {
        BlockHarness harness = selectedRam(16);
        write(harness, 2, 0x11);
        read(harness, 2);
        MemoryBehavior memory = harness.memory();
        BehaviorState saved = memory.saveState();
        VisibleState shownThen = memory.visibleState();

        write(harness, 2, 0x22);
        write(harness, 3, 0x33);
        read(harness, 3);
        memory.restoreState(saved);

        assertThat(memory.liveImage().word(2)).isEqualTo(0x11);
        assertThat(memory.liveImage().word(3)).isZero();
        assertThat(memory.visibleState()).isEqualTo(shownThen);
        assertThat(memory.accessLog().writes(2)).isEqualTo(1);
        assertThat(memory.accessLog().writes(3)).isZero();
        assertThat(memory.saveState()).isEqualTo(saved);
    }

    @Test
    void anUndefinedWordComesBackUndefined() {
        BlockHarness harness = selectedRam(16);
        write(harness, 4, Value.highImpedance(8));
        BehaviorState saved = harness.memory().saveState();

        write(harness, 4, 0x44);
        harness.memory().restoreState(saved);

        assertThat(harness.memory().saveState()).isEqualTo(saved);
        assertThat(((VisibleState.MemoryState) harness.memory().visibleState()).undefinedWindowWords())
                .as("the window shows address 4 undefined again").isNotZero();
    }

    @Test
    void twoPhotosOfABigRamShareEveryPageWhenNothingWasWritten() {
        BlockHarness harness = selectedRam(SIXTY_FOUR_K);
        write(harness, 0x10, 1);
        write(harness, 0x8000, 2);
        MemoryBehaviorState first = photo(harness);

        read(harness, 0x10);
        harness.memory().liveContents();
        MemoryBehaviorState second = photo(harness);

        assertThat(second.words()).isSameAs(first.words());
        assertThat(first.pagesDifferentFrom(second)).isEmpty();
    }

    @Test
    void writingTwoPagesMakesADeltaOfTwoPages() {
        BlockHarness harness = selectedRam(SIXTY_FOUR_K);
        write(harness, 0x10, 1);
        MemoryBehaviorState first = photo(harness);

        write(harness, 0x11, 2);
        write(harness, 0x12, 3);
        write(harness, 0x500, 4);
        MemoryBehaviorState second = photo(harness);

        assertThat(first.pagesDifferentFrom(second)).containsExactly(0L, 5L);
        assertThat(first.estimatedBytesNotSharedWith(second)).isGreaterThanOrEqualTo(2 * MemoryPages.PAGE_BYTES);
    }

    @Test
    void aRestoredRamSharesThePagesOfItsPhoto() {
        BlockHarness harness = selectedRam(SIXTY_FOUR_K);
        write(harness, 0x10, 1);
        MemoryBehaviorState saved = photo(harness);
        write(harness, 0x10, 9);

        harness.memory().restoreState(saved);

        assertThat(photo(harness).words()).isSameAs(saved.words());
        assertThat(harness.memory().liveContents().word(0x10)).isEqualTo(1);
    }

    @Test
    void aRomCostsNothingForItsWords() {
        Map<String, Object> full = Map.of(MemoryTypes.WORDS, "65536", MemoryTypes.WIDTH, 8,
                MemoryTypes.CONTENTS, "@0 1 @100 2 @8000 3");
        Map<String, Object> empty = Map.of(MemoryTypes.WORDS, "65536", MemoryTypes.WIDTH, 8);

        long withWords = new BlockHarness(StandardComponentTypes.ROM, full, 1).settle().memory().saveState()
                .estimatedBytes();
        long withoutWords = new BlockHarness(StandardComponentTypes.ROM, empty, 1).settle().memory().saveState()
                .estimatedBytes();

        assertThat(withWords).isEqualTo(withoutWords);
    }
}
