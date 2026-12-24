package cl.almejo.vsim.core.computer.w65c02;

import java.util.Map;
import java.util.Objects;

/**
 * One of the 256 opcodes: what it does, where its operand is and, for the instructions that work on one bit
 * ({@code RMB3}), which one. The table is the chip's opcode matrix (datasheet, table 5-2), the only place that says
 * what an opcode means: the core and the disassembler both read it.
 *
 * @param code      the opcode, 0–255
 * @param operation what it does
 * @param mode      where its operand is
 * @param bit       the bit of RMB, SMB, BBR and BBS, 0 for the rest
 */
public record W65c02Opcode(int code, W65c02Operation operation, W65c02Mode mode, int bit) {

    static final int BREAK = 0x00;
    private static final int OPCODES = 256;
    private static final int COLUMNS = 16;
    private static final int HIGH_DIGIT_SHIFT = 4;
    private static final int BIT_MASK = 0b111;
    /** The length of a plain mnemonic; what follows it in a cell is its bit. */
    private static final int MNEMONIC_LENGTH = 3;

    /** How the matrix below writes each mode. */
    private static final Map<String, W65c02Mode> MODES = Map.ofEntries(
            Map.entry("i", W65c02Mode.IMPLIED), Map.entry("A", W65c02Mode.ACCUMULATOR),
            Map.entry("#", W65c02Mode.IMMEDIATE), Map.entry("zp", W65c02Mode.ZERO_PAGE),
            Map.entry("zp,x", W65c02Mode.ZERO_PAGE_X), Map.entry("zp,y", W65c02Mode.ZERO_PAGE_Y),
            Map.entry("(zp)", W65c02Mode.ZERO_PAGE_INDIRECT), Map.entry("(zp,x)", W65c02Mode.ZERO_PAGE_X_INDIRECT),
            Map.entry("(zp),y", W65c02Mode.ZERO_PAGE_INDIRECT_Y), Map.entry("a", W65c02Mode.ABSOLUTE),
            Map.entry("a,x", W65c02Mode.ABSOLUTE_X), Map.entry("a,y", W65c02Mode.ABSOLUTE_Y),
            Map.entry("(a)", W65c02Mode.ABSOLUTE_INDIRECT), Map.entry("(a,x)", W65c02Mode.ABSOLUTE_X_INDIRECT),
            Map.entry("r", W65c02Mode.RELATIVE), Map.entry("zp,r", W65c02Mode.ZERO_PAGE_RELATIVE));

    /** The matrix: a row per high digit, sixteen cells «mnemonic mode» by low digit; «-» is reserved. */
    private static final String[] MATRIX = {
        "BRK i|ORA (zp,x)|- #|- i|TSB zp|ORA zp|ASL zp|RMB0 zp|PHP i|ORA #|ASL A|- i|TSB a|ORA a|ASL a|BBR0 zp,r",
        "BPL r|ORA (zp),y|ORA (zp)|- i|TRB zp|ORA zp,x|ASL zp,x|RMB1 zp|CLC i|ORA a,y|INC A|- i|TRB a|ORA a,x"
            + "|ASL a,x|BBR1 zp,r",
        "JSR a|AND (zp,x)|- #|- i|BIT zp|AND zp|ROL zp|RMB2 zp|PLP i|AND #|ROL A|- i|BIT a|AND a|ROL a|BBR2 zp,r",
        "BMI r|AND (zp),y|AND (zp)|- i|BIT zp,x|AND zp,x|ROL zp,x|RMB3 zp|SEC i|AND a,y|DEC A|- i|BIT a,x|AND a,x"
            + "|ROL a,x|BBR3 zp,r",
        "RTI i|EOR (zp,x)|- #|- i|- zp|EOR zp|LSR zp|RMB4 zp|PHA i|EOR #|LSR A|- i|JMP a|EOR a|LSR a|BBR4 zp,r",
        "BVC r|EOR (zp),y|EOR (zp)|- i|- zp,x|EOR zp,x|LSR zp,x|RMB5 zp|CLI i|EOR a,y|PHY i|- i|- a|EOR a,x"
            + "|LSR a,x|BBR5 zp,r",
        "RTS i|ADC (zp,x)|- #|- i|STZ zp|ADC zp|ROR zp|RMB6 zp|PLA i|ADC #|ROR A|- i|JMP (a)|ADC a|ROR a|BBR6 zp,r",
        "BVS r|ADC (zp),y|ADC (zp)|- i|STZ zp,x|ADC zp,x|ROR zp,x|RMB7 zp|SEI i|ADC a,y|PLY i|- i|JMP (a,x)|ADC a,x"
            + "|ROR a,x|BBR7 zp,r",
        "BRA r|STA (zp,x)|- #|- i|STY zp|STA zp|STX zp|SMB0 zp|DEY i|BIT #|TXA i|- i|STY a|STA a|STX a|BBS0 zp,r",
        "BCC r|STA (zp),y|STA (zp)|- i|STY zp,x|STA zp,x|STX zp,y|SMB1 zp|TYA i|STA a,y|TXS i|- i|STZ a|STA a,x"
            + "|STZ a,x|BBS1 zp,r",
        "LDY #|LDA (zp,x)|LDX #|- i|LDY zp|LDA zp|LDX zp|SMB2 zp|TAY i|LDA #|TAX i|- i|LDY a|LDA a|LDX a|BBS2 zp,r",
        "BCS r|LDA (zp),y|LDA (zp)|- i|LDY zp,x|LDA zp,x|LDX zp,y|SMB3 zp|CLV i|LDA a,y|TSX i|- i|LDY a,x|LDA a,x"
            + "|LDX a,y|BBS3 zp,r",
        "CPY #|CMP (zp,x)|- #|- i|CPY zp|CMP zp|DEC zp|SMB4 zp|INY i|CMP #|DEX i|WAI i|CPY a|CMP a|DEC a|BBS4 zp,r",
        "BNE r|CMP (zp),y|CMP (zp)|- i|- zp,x|CMP zp,x|DEC zp,x|SMB5 zp|CLD i|CMP a,y|PHX i|STP i|- a|CMP a,x"
            + "|DEC a,x|BBS5 zp,r",
        "CPX #|SBC (zp,x)|- #|- i|CPX zp|SBC zp|INC zp|SMB6 zp|INX i|SBC #|NOP i|- i|CPX a|SBC a|INC a|BBS6 zp,r",
        "BEQ r|SBC (zp),y|SBC (zp)|- i|- zp,x|SBC zp,x|INC zp,x|SMB7 zp|SED i|SBC a,y|PLX i|- i|- a|SBC a,x"
            + "|INC a,x|BBS7 zp,r"};

    private static final W65c02Opcode[] TABLE = new W65c02Opcode[OPCODES];

    static {
        for (int code = 0; code < OPCODES; code++) {
            TABLE[code] = parse(code, MATRIX[code / COLUMNS].split("\\|")[code % COLUMNS]);
        }
    }

    public W65c02Opcode {
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(mode, "mode");
    }

    /** What the opcode {@code code} (0–255) means. */
    public static W65c02Opcode of(int code) {
        return TABLE[code];
    }

    /** Whether it is one the chip keeps for later: it does nothing, and a program that runs it is likely lost. */
    public boolean isReserved() {
        return operation == W65c02Operation.RESERVED;
    }

    /** The mask of {@link #bit()}. */
    int bitMask() {
        return 1 << bit;
    }

    private static W65c02Opcode parse(int code, String cell) {
        String[] words = cell.split(" ");
        W65c02Mode mode = Objects.requireNonNull(MODES.get(words[1]), cell);
        if ("-".equals(words[0])) {
            return new W65c02Opcode(code, W65c02Operation.RESERVED, mode, 0);
        }
        String mnemonic = words[0].substring(0, MNEMONIC_LENGTH);
        int bit = words[0].length() > MNEMONIC_LENGTH ? code >> HIGH_DIGIT_SHIFT & BIT_MASK : 0;
        return new W65c02Opcode(code, W65c02Operation.valueOf(mnemonic), mode, bit);
    }
}
