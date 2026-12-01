package cl.almejo.vsim.core.io.verilog;

/** How an imported Verilog module is drawn. */
public enum VerilogLevel {
    /** Word-level parts: adders, multiplexers, registers, state machines. */
    BLOCKS,
    /** One-bit AND, OR, XOR and NOT gates and flip-flops. */
    BASIC_GATES
}
