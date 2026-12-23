package cl.almejo.vsim.core.bundled.sm83;

/**
 * What each field of a microcode word can say. The first value of every field is what happens when a row says nothing,
 * and its code is 0. With nothing said the ALU lets the byte just read through (0 + the data), so a load needs no
 * signal of its own.
 */
final class MicroSignals {

    private MicroSignals() {
    }

    /** One value of one field. */
    interface Signal {

        /** Its code in the word. */
        int ordinal();

        /** How the readable table names it, in Spanish: the table is part of the circuit. */
        String text();
    }

    /** What the 16-bit adder starts from. */
    enum Base implements Signal {
        PROGRAM_COUNTER("PC"),
        STACK_POINTER("SP"),
        LATCHES("WZ"),
        PAIR("par"),
        HIGH_PAGE_LATCH("FF:Z"),
        HIGH_PAGE_C("FF:C");

        private final String text;

        Base(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the 16-bit adder adds. */
    enum Step implements Signal {
        ZERO("+0"),
        PLUS_ONE("+1"),
        MINUS_ONE("−1"),
        /** Z as a signed byte. */
        OFFSET("+e");

        private final String text;

        Step(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the address pins show. */
    enum Address implements Signal {
        LAST("A = última"),
        BASE("A = base"),
        SUM("A = suma");

        private final String text;

        Address(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the cycle does on the bus. A write sends the ALU's result. */
    enum Bus implements Signal {
        NONE("sin acceso"),
        READ("lee"),
        WRITE("escribe");

        private final String text;

        Bus(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** Which pair leaves the registers, and which one {@link PairStore#SELECTED} stores. */
    enum PairSelect implements Signal {
        /** Bits 5–4 of the opcode: BC, DE, HL or SP. */
        OPCODE("par rr"),
        /** The same with AF in SP's place (PUSH and POP). */
        STACK("par rr (AF)"),
        HL("par HL"),
        SP("par SP");

        private final String text;

        PairSelect(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** The first operand of the ALU. */
    enum OperandA implements Signal {
        ZERO("0"),
        ONES("FF"),
        ACCUMULATOR("A"),
        H("H"),
        L("L"),
        STACK_POINTER_LOW("SP bajo");

        private final String text;

        OperandA(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return "a = " + text;
        }
    }

    /** The second operand of the ALU. */
    enum OperandB implements Signal {
        DATA("dato"),
        /** Z, the low latch. */
        LATCH("Z"),
        /** The register of bits 2–0 of the opcode. */
        REGISTER_LOW("r"),
        /** The register of bits 5–3 of the opcode. */
        REGISTER_MIDDLE("r′"),
        ACCUMULATOR("A"),
        PAIR_LOW("par bajo"),
        PAIR_HIGH("par alto"),
        PROGRAM_COUNTER_LOW("PC bajo"),
        PROGRAM_COUNTER_HIGH("PC alto"),
        /** 00, 06, 60 or 66, what DAA adds or subtracts. */
        DECIMAL_CORRECTION("corrección");

        private final String text;

        OperandB(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return "b = " + text;
        }
    }

    /** What the ALU does. */
    enum Operation implements Signal {
        ADD("a + b"),
        ADD_ONE("a + b + 1"),
        /** With the carry kept from the low half of ADD HL,rr. */
        ADD_KEPT_CARRY("a + b + acarreo guardado"),
        XOR("a XOR b"),
        /** Adds, or subtracts when N is 1. */
        DECIMAL("a ± b"),
        /** Bits 5–3 of the opcode: ADD ADC SUB SBC AND XOR OR CP. */
        OPCODE("a op b"),
        /** Bits 5–3 of the opcode: RLC RRC RL RR SLA SRA SWAP SRL of b. */
        ROTATE("giro de b"),
        /** Bits 7–6 of the opcode, on the bit of bits 5–3: BIT, RES or SET of b. */
        BITS("bit de b");

        private final String text;

        Operation(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** The 8-bit register that takes the ALU's result. */
    enum ByteStore implements Signal {
        NONE(""),
        ACCUMULATOR("A ← ALU"),
        /** Nothing when the opcode's operation is CP. */
        ACCUMULATOR_UNLESS_COMPARE("A ← ALU, salvo CP"),
        REGISTER_LOW("r ← ALU"),
        REGISTER_MIDDLE("r′ ← ALU");

        private final String text;

        ByteStore(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** The pair that takes a 16-bit value. */
    enum PairStore implements Signal {
        NONE(""),
        SELECTED("par ←"),
        HL("HL ←");

        private final String text;

        PairStore(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** Where the 16-bit value of a pair comes from. */
    enum PairSource implements Signal {
        SUM("suma"),
        /** The ALU's result as the high byte and Z as the low one. */
        RESULT_AND_LATCH("ALU:Z");

        private final String text;

        PairSource(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** Whether SP takes the sum. */
    enum StackPointer implements Signal {
        KEEP(""),
        SUM("SP ← suma");

        private final String text;

        StackPointer(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What PC takes. While fetching, KEEP means the sum: the opcode was read. */
    enum ProgramCounter implements Signal {
        KEEP(""),
        SUM("PC ← suma"),
        LATCHES("PC ← WZ"),
        HL("PC ← HL"),
        /** Bits 5–3 of the opcode: 00, 08 … 38. */
        RESTART("PC ← vector de RST"),
        /** 40, 48, 50, 58 or 60. */
        INTERRUPT("PC ← vector");

        private final String text;

        ProgramCounter(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** Which latch takes the ALU's result. Z also keeps the ALU's carry. */
    enum LatchStore implements Signal {
        NONE(""),
        LOW("Z ← ALU"),
        HIGH("W ← ALU");

        private final String text;

        LatchStore(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the Z flag takes. */
    enum ZeroFlag implements Signal {
        KEEP(""),
        CLEAR("Z=0"),
        RESULT("Z=*");

        private final String text;

        ZeroFlag(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the N flag takes. */
    enum SubtractFlag implements Signal {
        KEEP(""),
        CLEAR("N=0"),
        SET("N=1"),
        /** 1 when the opcode's operation is SUB, SBC or CP. */
        RESULT("N=*");

        private final String text;

        SubtractFlag(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the H flag takes. */
    enum HalfCarryFlag implements Signal {
        KEEP(""),
        CLEAR("H=0"),
        SET("H=1"),
        /** The carry out of bit 3, inverted when the new N is 1: a borrow. */
        RESULT("H=*");

        private final String text;

        HalfCarryFlag(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the C flag takes. */
    enum CarryFlag implements Signal {
        KEEP(""),
        SET("C=1"),
        FLIP("C=no C"),
        RESULT("C=*");

        private final String text;

        CarryFlag(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the next cycle is. */
    enum Next implements Signal {
        CONTINUE("sigue"),
        /** A fetch, or an interrupt, or the wait of HALT and STOP. */
        END("fin"),
        END_UNLESS_CONDITION("fin si no se cumple"),
        /** A fetch in the CB page. */
        PREFIXED_FETCH("busca en la página CB"),
        STAY("se queda");

        private final String text;

        Next(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }

    /** What the cycle does to the mode and the interrupts. */
    enum Effect implements Signal {
        NONE(""),
        HALT("espera"),
        STOP("parada"),
        DISABLE_INTERRUPTS("IME ← 0"),
        ENABLE_INTERRUPTS_LATER("IME ← 1 en la próxima búsqueda"),
        ENABLE_INTERRUPTS("IME ← 1"),
        /** Also forgets an EI that had not acted yet. */
        ACKNOWLEDGE("IACK, IME ← 0"),
        /** Lights the LED and pauses the simulation. */
        ILLEGAL("instrucción ilegal");

        private final String text;

        Effect(String text) {
            this.text = text;
        }

        @Override
        public String text() {
            return text;
        }
    }
}
