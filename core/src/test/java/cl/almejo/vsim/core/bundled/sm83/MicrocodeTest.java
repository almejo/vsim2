package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.memory.MemoryContents;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The microcode table and its ROMs: complete, without leftovers, and readable back from their words. */
class MicrocodeTest {

    private static final int OPCODES = 256;
    /** The eleven opcodes the SM83 does not have, from the published tables. */
    private static final Set<Integer> ILLEGAL_OPCODES = Set.of(0xD3, 0xDB, 0xDD, 0xE3, 0xE4, 0xEB, 0xEC, 0xED, 0xF4,
            0xFC, 0xFD);

    @Test
    void everyCodeHasARowAndOnlyTheElevenMissingOnesAreIllegal() {
        Set<Integer> illegal = new HashSet<>();
        for (int opcode = 0; opcode < OPCODES; opcode++) {
            if (Microcode.rowOf(false, opcode) == Microcode.ILLEGAL) {
                illegal.add(opcode);
            }
            assertThat(Microcode.rowOf(true, opcode)).as("CB %02X", opcode).isNotEqualTo(Microcode.ILLEGAL);
        }
        assertThat(illegal).isEqualTo(ILLEGAL_OPCODES);
    }

    @Test
    void noFamilyIsNeverUsed() {
        Set<Integer> firstRows = new HashSet<>(Set.of(Microcode.INTERRUPT, Microcode.WAIT));
        for (int opcode = 0; opcode < OPCODES; opcode++) {
            firstRows.add(Microcode.rowOf(false, opcode));
            firstRows.add(Microcode.rowOf(true, opcode));
        }
        assertThat(Microcode.families()).allSatisfy(family ->
                assertThat(firstRows).as(family.name()).contains(family.firstRow()));
    }

    @Test
    void noSignalIsNeverUsed() {
        Map<MicroField, Set<MicroSignals.Signal>> used = new EnumMap<>(MicroField.class);
        for (MicroRow row : Microcode.rows()) {
            for (MicroField field : MicroField.values()) {
                used.computeIfAbsent(field, key -> new HashSet<>()).add(row.get(field));
            }
        }
        assertThat(used).allSatisfy((field, signals) ->
                assertThat(signals).as(field.name()).containsExactlyInAnyOrderElementsOf(field.signals()));
    }

    /** What the fetch forces must not come from the ROM, or the address would depend on the byte it reads. */
    @Test
    void theRowOfAFetchLeavesTheAddressAndTheBusAlone() {
        List<MicroField> forced = List.of(MicroField.BASE, MicroField.STEP, MicroField.ADDRESS, MicroField.BUS);
        for (Microcode.Family family : Microcode.families()) {
            if (!family.hasOpcode()) {
                continue;
            }
            for (MicroField field : forced) {
                assertThat(family.rows().getFirst().get(field)).as(family.name() + " " + field)
                        .isEqualTo(field.signals().getFirst());
            }
        }
    }

    @Test
    void theFieldsFillTheWordWithoutOverlapping() {
        long taken = 0;
        for (MicroField field : MicroField.values()) {
            long mask = (1L << field.width()) - 1 << field.firstBit();
            assertThat(taken & mask).as(field.name()).isZero();
            assertThat(field.signals().size()).as(field.name()).isLessThanOrEqualTo(1 << field.width());
            assertThat(field.firstBitInHalf() + field.width()).as(field.name())
                    .isLessThanOrEqualTo(MicroField.HALF_WIDTH);
            taken |= mask;
        }
        assertThat(taken).as("all but the top bit").isEqualTo((1L << MicroField.WORD_WIDTH - 1) - 1);
    }

    @Test
    void theRomsHoldTheTable() {
        List<MicroRow> readBack = new ArrayList<>();
        for (int row = 0; row < Microcode.rows().size(); row++) {
            readBack.add(MicroRow.decode(MicrocodeRoms.compute().word(row), MicrocodeRoms.store().word(row)));
        }
        assertThat(readBack).isEqualTo(Microcode.rows());
        assertThat(Microcode.rows()).hasSizeLessThanOrEqualTo(MicrocodeRoms.MICROCODE_WORDS);
        MemoryContents map = MicrocodeRoms.map();
        for (int opcode = 0; opcode < OPCODES; opcode++) {
            assertThat(map.word(opcode)).isEqualTo(Microcode.rowOf(false, opcode));
            assertThat(map.word(OPCODES + opcode)).isEqualTo(Microcode.rowOf(true, opcode));
        }
    }

    @Test
    void theReadableTableHasOneLineForEachRow() {
        assertThat(MicrocodeRoms.table().lines()).hasSize(Microcode.rows().size() + 1)
                .anySatisfy(line -> assertThat(line).contains("LD A,(HL+)"));
    }
}
