package cl.almejo.vsim.core.io.verilog;

import java.util.ArrayList;
import java.util.List;

/**
 * The tables of a Yosys {@code $fsm} cell, decoded. States are referred to by their <em>index</em> in
 * {@code STATE_TABLE}, never by their code; {@code codes} gives the code of each index ({@code -norecode} keeps the
 * source's codes).
 * <p>
 * How Yosys writes them (checked against the fixtures, yowasp-yosys 0.71): every table is a bit vector stored least
 * significant bit first and written in the JSON most significant first, so the text reads backwards.
 * <ul>
 *     <li>{@code STATE_TABLE} holds {@code STATE_NUM} codes of {@code STATE_BITS} bits; index 0 is the
 *     <em>last</em> {@code STATE_BITS} characters. The detector's {@code "011000"} is {@code 01 10 00}: index 0 is
 *     code 0, index 1 code 2, index 2 code 1.</li>
 *     <li>{@code STATE_RST} is the index (not the code) of the reset state.</li>
 *     <li>{@code TRANS_TABLE} holds {@code TRANS_NUM} rows of {@code 2 · STATE_NUM_LOG2 + CTRL_IN_WIDTH +
 *     CTRL_OUT_WIDTH} bits; row 0 is the last group of characters. Inside a row, read left to right: the source
 *     state's index, the {@code CTRL_IN} bits, the target state's index and the {@code CTRL_OUT} bits, each field
 *     most significant first. An input bit may be {@code -} («any value»).</li>
 * </ul>
 * {@link Transition#inputs()} and {@link Transition#outputs()} are turned around on reading, so character {@code k}
 * is bit {@code k} of {@code CTRL_IN} / {@code CTRL_OUT} (the order of the cell's connections).
 *
 * @param stateBits   the width of a state code
 * @param codes       the code of each state index
 * @param resetIndex  the index of the reset state ({@code STATE_RST})
 * @param inputWidth  the number of {@code CTRL_IN} bits
 * @param outputWidth the number of {@code CTRL_OUT} bits
 * @param transitions the rows of {@code TRANS_TABLE}, row 0 first
 */
record FsmTable(int stateBits, List<Long> codes, int resetIndex, int inputWidth, int outputWidth,
                List<FsmTable.Transition> transitions) {

    FsmTable {
        codes = List.copyOf(codes);
        transitions = List.copyOf(transitions);
    }

    /**
     * One row: from the state {@code fromIndex}, when the inputs match {@code inputs} ({@code 0}, {@code 1} or
     * {@code -} per {@code CTRL_IN} bit, bit 0 first), the machine goes to {@code toIndex} and gives {@code outputs}
     * (per {@code CTRL_OUT} bit, bit 0 first; Yosys may write {@code x} or {@code -} for «undefined»).
     */
    record Transition(int fromIndex, String inputs, int toIndex, String outputs) {
    }

    /** The tables of {@code fsm}, a {@code $fsm} cell. */
    static FsmTable of(YosysCell fsm) {
        int stateBits = (int) fsm.parameterNumber("STATE_BITS");
        int stateCount = (int) fsm.parameterNumber("STATE_NUM");
        int indexBits = (int) fsm.parameterNumber("STATE_NUM_LOG2");
        int inputWidth = (int) fsm.parameterNumber("CTRL_IN_WIDTH");
        int outputWidth = (int) fsm.parameterNumber("CTRL_OUT_WIDTH");
        int transitionCount = (int) fsm.parameterNumber("TRANS_NUM");
        List<String> codeFields = fields(fsm.parameterBits("STATE_TABLE"), stateCount, stateBits);
        List<Long> codes = codeFields.stream().map(FsmTable::number).toList();
        int rowWidth = 2 * indexBits + inputWidth + outputWidth;
        List<Transition> transitions = new ArrayList<>();
        for (String row : fields(fsm.parameterBits("TRANS_TABLE"), transitionCount, rowWidth)) {
            transitions.add(transition(row, indexBits, inputWidth));
        }
        return new FsmTable(stateBits, codes, (int) fsm.parameterNumber("STATE_RST"), inputWidth, outputWidth,
                transitions);
    }

    /** The {@code count} fields of {@code width} characters of {@code text}, field 0 being the last one. */
    private static List<String> fields(String text, int count, int width) {
        if (text.length() != count * width) {
            throw new IllegalArgumentException("A table of " + count + " fields of " + width + " bits has "
                    + text.length() + " bits");
        }
        List<String> fields = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            int end = text.length() - index * width;
            fields.add(text.substring(end - width, end));
        }
        return fields;
    }

    private static Transition transition(String row, int indexBits, int inputWidth) {
        int inputsEnd = indexBits + inputWidth;
        int targetEnd = inputsEnd + indexBits;
        return new Transition((int) number(row.substring(0, indexBits)),
                reversed(row.substring(indexBits, inputsEnd)),
                (int) number(row.substring(inputsEnd, targetEnd)),
                reversed(row.substring(targetEnd)));
    }

    /** A field as a number; an undefined bit ({@code x}, {@code -}) counts as 0. */
    private static long number(String bits) {
        long value = 0;
        for (int index = 0; index < bits.length(); index++) {
            value = value << 1 | (bits.charAt(index) == '1' ? 1 : 0);
        }
        return value;
    }

    private static String reversed(String bits) {
        return new StringBuilder(bits).reverse().toString();
    }
}
