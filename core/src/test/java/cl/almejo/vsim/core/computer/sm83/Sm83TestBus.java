package cl.almejo.vsim.core.computer.sm83;

import java.util.HashMap;
import java.util.Map;

/** A flat 64 KB memory on the bus, where chosen addresses can instead answer Z, a conflict or X. */
final class Sm83TestBus implements Sm83Bus {

    private static final int SIZE = 0x10000;

    private final int[] memory = new int[SIZE];
    private final Map<Integer, Integer> badAnswers = new HashMap<>();
    private int reads;
    private int writes;

    void load(int address, int... bytes) {
        for (int index = 0; index < bytes.length; index++) {
            memory[(address + index) & 0xFFFF] = bytes[index];
        }
    }

    int at(int address) {
        return memory[address];
    }

    /** From now on a read of {@code address} answers {@code answer} (one of the negative constants). */
    void answer(int address, int answer) {
        badAnswers.put(address, answer);
    }

    int reads() {
        return reads;
    }

    int writes() {
        return writes;
    }

    @Override
    public int read(int address) {
        reads++;
        return badAnswers.getOrDefault(address, memory[address]);
    }

    @Override
    public void write(int address, int value) {
        writes++;
        memory[address] = value;
    }
}
