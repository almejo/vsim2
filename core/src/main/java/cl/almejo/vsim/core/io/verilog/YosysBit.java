package cl.almejo.vsim.core.io.verilog;

/** One bit of a Yosys connection: a numbered net, or a constant. */
public sealed interface YosysBit {

    /** A wire bit, identified by the number Yosys gave it. */
    record Net(int number) implements YosysBit {
    }

    /** A constant bit: {@code '0'}, {@code '1'}, {@code 'x'} or {@code 'z'}. */
    record Constant(char value) implements YosysBit {
    }
}
