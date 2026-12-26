package cl.almejo.vsim.core.computer.riscv;

/** Every instruction of 32 bits the processor has, by its official name, and {@code ILLEGAL} for the rest. */
enum Rv32Operation {
    LUI(Format.UPPER), AUIPC(Format.UPPER), JAL(Format.JUMP), JALR(Format.JUMP_REGISTER),
    BEQ(Format.BRANCH), BNE(Format.BRANCH), BLT(Format.BRANCH), BGE(Format.BRANCH), BLTU(Format.BRANCH),
    BGEU(Format.BRANCH),
    LB(Format.LOAD), LH(Format.LOAD), LW(Format.LOAD), LBU(Format.LOAD), LHU(Format.LOAD),
    SB(Format.STORE), SH(Format.STORE), SW(Format.STORE),
    ADDI(Format.IMMEDIATE), SLTI(Format.IMMEDIATE), SLTIU(Format.IMMEDIATE), XORI(Format.IMMEDIATE),
    ORI(Format.IMMEDIATE), ANDI(Format.IMMEDIATE), SLLI(Format.SHIFT), SRLI(Format.SHIFT), SRAI(Format.SHIFT),
    ADD(Format.REGISTERS), SUB(Format.REGISTERS), SLL(Format.REGISTERS), SLT(Format.REGISTERS),
    SLTU(Format.REGISTERS), XOR(Format.REGISTERS), SRL(Format.REGISTERS), SRA(Format.REGISTERS),
    OR(Format.REGISTERS), AND(Format.REGISTERS),
    MUL(Format.REGISTERS), MULH(Format.REGISTERS), MULHSU(Format.REGISTERS), MULHU(Format.REGISTERS),
    DIV(Format.REGISTERS), DIVU(Format.REGISTERS), REM(Format.REGISTERS), REMU(Format.REGISTERS),
    LR_W(Format.LOAD_RESERVED), SC_W(Format.STORE_CONDITIONAL),
    AMOSWAP_W(Format.ATOMIC), AMOADD_W(Format.ATOMIC), AMOXOR_W(Format.ATOMIC), AMOAND_W(Format.ATOMIC),
    AMOOR_W(Format.ATOMIC), AMOMIN_W(Format.ATOMIC), AMOMAX_W(Format.ATOMIC), AMOMINU_W(Format.ATOMIC),
    AMOMAXU_W(Format.ATOMIC),
    CSRRW(Format.CONTROL), CSRRS(Format.CONTROL), CSRRC(Format.CONTROL), CSRRWI(Format.CONTROL_IMMEDIATE),
    CSRRSI(Format.CONTROL_IMMEDIATE), CSRRCI(Format.CONTROL_IMMEDIATE),
    FENCE(Format.FENCE), FENCE_I(Format.PLAIN), ECALL(Format.PLAIN), EBREAK(Format.PLAIN), MRET(Format.PLAIN),
    WFI(Format.PLAIN),
    ILLEGAL(Format.ILLEGAL);

    /** What an instruction takes and where its operands are: how it runs and how it is written. */
    enum Format {
        UPPER, JUMP, JUMP_REGISTER, BRANCH, LOAD, STORE, IMMEDIATE, SHIFT, REGISTERS, LOAD_RESERVED,
        STORE_CONDITIONAL, ATOMIC, CONTROL, CONTROL_IMMEDIATE, FENCE, PLAIN, ILLEGAL
    }

    private final Format format;

    Rv32Operation(Format format) {
        this.format = format;
    }

    Format format() {
        return format;
    }
}
