package cl.almejo.vsim.core.computer.riscv;

import java.util.HashMap;
import java.util.Map;

/** A memory of 64 KB that repeats all over the 32-bit addresses, where chosen words can lack some of their bytes. */
final class Rv32TestBus implements Rv32Bus {

    private static final int WORDS = 0x4000;

    private final int[] memory = new int[WORDS];
    private final Map<Integer, Integer> undefinedBytes = new HashMap<>();
    private int accesses;

    void load(int address, int... words) {
        for (int index = 0; index < words.length; index++) {
            memory[position(address) + index] = words[index];
        }
    }

    int at(int address) {
        return memory[position(address)];
    }

    int[] contents() {
        return memory.clone();
    }

    void restoreContents(int[] contents) {
        System.arraycopy(contents, 0, memory, 0, WORDS);
    }

    /** From now on a read of the word at {@code address} lacks the bytes of {@code mask}. */
    void leaveUndefined(int address, int mask) {
        undefinedBytes.put(position(address), mask);
    }

    int accesses() {
        return accesses;
    }

    @Override
    public long read(int address) {
        accesses++;
        int position = position(address);
        int undefined = undefinedBytes.isEmpty() ? 0 : undefinedBytes.getOrDefault(position, 0);
        return Rv32Bus.answer(memory[position], undefined);
    }

    @Override
    public void write(int address, int value, int mask) {
        accesses++;
        int position = position(address);
        for (int lane = 0; lane < Integer.BYTES; lane++) {
            if ((mask >> lane & 1) != 0) {
                int bits = 0xFF << lane * Byte.SIZE;
                memory[position] = memory[position] & ~bits | value & bits;
            }
        }
    }

    private static int position(int address) {
        if ((address & 3) != 0) {
            throw new AssertionError("Not a word address: " + Integer.toHexString(address));
        }
        return address >>> 2 & WORDS - 1;
    }
}
