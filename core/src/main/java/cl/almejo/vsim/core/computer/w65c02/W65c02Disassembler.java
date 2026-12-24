package cl.almejo.vsim.core.computer.w65c02;

import java.util.Locale;

/**
 * The text of an instruction as the part shows it, in the usual assembler words: «LDA #$48», «STA $6000,X»,
 * «BBR3 $10,$8010». A byte not read yet is «??»; a reserved opcode is «NOP» with its code, «NOP ($5C)». The words are
 * the same in every language, so they are not in the bundles.
 */
public final class W65c02Disassembler {

    private static final int WORD = 0xFFFF;
    private static final String UNKNOWN_BYTE = "??";
    private static final String UNKNOWN_WORD = "????";

    private W65c02Disassembler() {
    }

    /** The instruction in progress in {@code state}, with what it has read; empty for an interrupt or a reset. */
    public static String text(W65c02State state) {
        W65c02State.Sequence sequence = state.sequence();
        if (sequence.kind() != W65c02State.Kind.INSTRUCTION) {
            return "";
        }
        return text(sequence.address(), sequence.opcode(), state.operands().first(), state.operands().second());
    }

    /**
     * The instruction {@code code} at {@code address} followed by the bytes {@code first} and {@code second}, each
     * {@link W65c02State.Operands#NOT_READ} when not read yet.
     */
    public static String text(int address, int code, int first, int second) {
        W65c02Opcode opcode = W65c02Opcode.of(code);
        if (opcode.isReserved()) {
            return "NOP ($" + hexByte(code) + ")";
        }
        String operand = operand(opcode.mode(), address, first, second);
        return operand.isEmpty() ? mnemonic(opcode) : mnemonic(opcode) + " " + operand;
    }

    private static String mnemonic(W65c02Opcode opcode) {
        return switch (opcode.operation()) {
            case RMB, SMB, BBR, BBS -> opcode.operation().name() + opcode.bit();
            default -> opcode.operation().name();
        };
    }

    private static String operand(W65c02Mode mode, int address, int first, int second) {
        String low = "$" + hexByte(first);
        String whole = "$" + hexByte(second) + hexByte(first);
        return switch (mode) {
            case IMPLIED -> "";
            case ACCUMULATOR -> "A";
            case IMMEDIATE -> "#" + low;
            case ZERO_PAGE -> low;
            case ZERO_PAGE_X -> low + ",X";
            case ZERO_PAGE_Y -> low + ",Y";
            case ZERO_PAGE_INDIRECT -> "(" + low + ")";
            case ZERO_PAGE_X_INDIRECT -> "(" + low + ",X)";
            case ZERO_PAGE_INDIRECT_Y -> "(" + low + "),Y";
            case ABSOLUTE -> whole;
            case ABSOLUTE_X -> whole + ",X";
            case ABSOLUTE_Y -> whole + ",Y";
            case ABSOLUTE_INDIRECT -> "(" + whole + ")";
            case ABSOLUTE_X_INDIRECT -> "(" + whole + ",X)";
            case RELATIVE -> "$" + destination(address + mode.bytes(), first);
            case ZERO_PAGE_RELATIVE -> low + ",$" + destination(address + mode.bytes(), second);
        };
    }

    /** Where a branch goes: the signed {@code offset} counts from the {@code next} instruction. */
    private static String destination(int next, int offset) {
        return offset < 0 ? UNKNOWN_WORD : String.format(Locale.ROOT, "%04X", next + (byte) offset & WORD);
    }

    private static String hexByte(int value) {
        return value < 0 ? UNKNOWN_BYTE : String.format(Locale.ROOT, "%02X", value);
    }
}
