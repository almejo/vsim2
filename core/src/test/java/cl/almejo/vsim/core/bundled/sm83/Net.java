package cl.almejo.vsim.core.bundled.sm83;

/**
 * The signals that travel between the sheets of the CPU, with the name of their pins and tunnels (in Spanish: it is
 * part of the circuit). A sheet's pin of a signal always has this name and this width. Everything not said otherwise
 * is about the cycle being announced, the one the next rising edge of CLK will finish.
 */
enum Net {
    CLK("CLK", 1),
    RST("RST", 1),
    /** RST AND CLK: clears the registers right after the edge at which RST was 1. Made on the CPU's own sheet. */
    CLEAR("CLR", 1),
    DATA_IN("DI", 8),
    INTERRUPT_REQUESTS("IRQ", 5),
    /** 1 while the video's copy owns the bus. */
    DMA("DMA", 1),

    /** The first half of the microcode's word for this cycle ({@link MicroField#isInFirstHalf}): access and ALU. */
    COMPUTE("CALCULA", MicroField.HALF_WIDTH),
    /** The second half: what is stored, the flags, what comes next and the effect. */
    STORE("GUARDA", MicroField.HALF_WIDTH),
    /** The opcode: while {@link #FETCHING}, DATO itself; after it, the one kept. */
    OPCODE("IR", 8),
    /** 1 in a cycle that reads an opcode, the second one of CB too. It forces PC on the address, a read and PC + 1. */
    FETCHING("BUSCA", 1),

    /** What the cycle read: DI, or the high RAM or IE inside, or FF when nobody answers or the bus is not ours. */
    DATA("DATO", 8),
    /** The low five bits of IE (FFFF). */
    INTERRUPT_ENABLE("IE", 5),

    /** The ALU's result: for the registers, Z, W and DO. */
    RESULT("RES", 8),
    /** The raw carry out of bit 7 of the ALU, for the low half of ADD HL,rr. */
    CARRY("ACARREO", 1),
    /** The whole new F, Z N H C from bit 3 to bit 0; equal to F where the row keeps it. */
    NEW_FLAGS("BANDERAS", 4),

    ACCUMULATOR("ACUM", 8),
    /** Z N H C, from bit 3 to bit 0. */
    FLAGS("F", 4),
    /** The register of bits 2–0 of the opcode; 0 for code 6. */
    REGISTER_LOW("R", 8),
    /** The register of bits 5–3 of the opcode; 0 for code 6. */
    REGISTER_MIDDLE("R2", 8),
    /** The pair the row selects: rr, rr with AF, HL or SP. */
    PAIR("PAR", 16),
    PAIR_HL("HL", 16),
    /** Register C, for FF00 + C. */
    REGISTER_C("C", 8),

    PROGRAM_COUNTER("PC", 16),
    STACK_POINTER("SP", 16),
    /** The low latch. */
    LATCH("Z", 8),
    /** The carry kept when Z took the ALU's result. */
    KEPT_CARRY("GUARDADO", 1),
    /** The 16-bit adder. */
    SUM("SUMA", 16),
    /** The address of the cycle, before the tri-states: the last one again when there is no access. */
    ADDRESS("DIR", 16),

    /** An interrupt can start: IME is 1 and somebody asks (IRQ taken at the edge, AND IE). */
    INTERRUPT_READY("PIDE", 1),
    /** This fetch does not add one to PC: the HALT bug, or a HALT right after EI with a request waiting. */
    HOLD("RETIENE", 1),
    /** 40, 48, 50, 58 or 60: where the interrupt being served jumps. */
    VECTOR("VECTOR", 8),

    ADDRESS_PINS("A", 16),
    DATA_OUT("DO", 8),
    READ("RD", 1),
    WRITE("WR", 1),
    /** 1 while HALT or STOP waits. */
    WAITING("HALT", 1),
    ACKNOWLEDGE("IACK", 5),
    /** Always 1: the CPU starts at 0000. Made on the CPU's own sheet. */
    BOOT("BOOT", 1);

    private final String text;
    private final int width;

    Net(String text, int width) {
        this.text = text;
        this.width = width;
    }

    /** The name of its pins and tunnels. */
    String text() {
        return text;
    }

    int width() {
        return width;
    }
}
