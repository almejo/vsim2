package cl.almejo.vsim.core.computer.w65c02;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A core with 64 KB of memory for the tests: the program at 0200, past its reset. */
final class W65c02Bench implements W65c02Bus {

    static final int PROGRAM = 0x0200;
    static final W65c02Inputs INTERRUPT = new W65c02Inputs(false, false, true, false);
    static final W65c02Inputs NON_MASKABLE = new W65c02Inputs(false, false, false, true);
    static final W65c02Inputs HOLD = new W65c02Inputs(false, true, false, false);

    final W65c02Core core = new W65c02Core();
    final int[] memory = new int[0x10000];
    /** Addresses whose reads fail, with the failure they give. */
    final Map<Integer, Integer> failures = new HashMap<>();

    /** A bench whose program is {@code bytes}, about to fetch its first opcode. */
    static W65c02Bench running(int... bytes) {
        W65c02Bench bench = new W65c02Bench();
        bench.put(PROGRAM, bytes);
        bench.put(0xFFFC, 0x00, 0x02);
        bench.cycles(7);
        return bench;
    }

    void put(int address, int... bytes) {
        System.arraycopy(bytes, 0, memory, address, bytes.length);
    }

    @Override
    public int read(int address) {
        return failures.getOrDefault(address, memory[address]);
    }

    @Override
    public void write(int address, int value) {
        memory[address] = value;
    }

    void cycles(int count) {
        cycles(count, W65c02Inputs.NONE);
    }

    void cycles(int count, W65c02Inputs inputs) {
        for (int index = 0; index < count; index++) {
            core.cycle(this, inputs);
        }
    }

    /** Runs one whole instruction (or interrupt) and tells how many cycles it took. */
    int instruction() {
        return instruction(W65c02Inputs.NONE);
    }

    int instruction(W65c02Inputs inputs) {
        int count = 0;
        do {
            core.cycle(this, inputs);
            count++;
        } while (!core.state().isBetweenInstructions());
        return count;
    }

    void instructions(int count) {
        for (int index = 0; index < count; index++) {
            instruction();
        }
    }

    /** The addresses of the next {@code count} cycles. */
    List<Integer> addresses(int count) {
        List<Integer> addresses = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            cycles(1);
            addresses.add(core.lastAccess().address());
        }
        return addresses;
    }

    W65c02State.Registers registers() {
        return core.state().registers();
    }
}
