package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.memory.MemoryContents;
import java.util.List;

/** The two control ROMs, made from {@link Microcode}, and the same table as text for people. */
final class MicrocodeRoms {

    /** The words of the map: the base opcodes and then the ones after CB. */
    static final int MAP_WORDS = 512;
    /** The words of the microcode, one row each. */
    static final int MICROCODE_WORDS = 256;

    private static final int OPCODES = 256;
    /** The line of a row that only fetches, or only waits. */
    private static final String NOTHING_SAID = "sin señales";

    private MicrocodeRoms() {
    }

    /** «Mapa»: at each opcode (plus 256 after CB), the first row of its instruction. */
    static MemoryContents map() {
        MemoryContents contents = MemoryContents.empty();
        for (int address = 0; address < MAP_WORDS; address++) {
            contents = contents.with(address, Microcode.rowOf(address >= OPCODES, address % OPCODES));
        }
        return contents;
    }

    /** «Microcódigo»: each row's word, {@link MicroField#WORD_WIDTH} bits. */
    static MemoryContents microcode() {
        MemoryContents contents = MemoryContents.empty();
        List<MicroRow> rows = Microcode.rows();
        for (int address = 0; address < rows.size(); address++) {
            contents = contents.with(address, rows.get(address).encode());
        }
        return contents;
    }

    /** The table for people, in Spanish: a heading and one line per row. */
    static String table() {
        StringBuilder text = new StringBuilder("Fila  Ciclo  Instrucción          Código    Señales\n");
        for (Microcode.Family family : Microcode.families()) {
            for (int index = 0; index < family.rows().size(); index++) {
                String said = family.rows().get(index).text();
                String signals = said.isEmpty() ? NOTHING_SAID : said;
                text.append(String.format("%02X    %d      %-20s %-9s %s%n", family.firstRow() + index, index + 1,
                        family.name(), family.pattern(), signals).replace(System.lineSeparator(), "\n"));
            }
        }
        return text.toString();
    }
}
