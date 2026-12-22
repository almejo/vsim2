package cl.almejo.vsim.core.computer.gameboy;

import java.util.Objects;
import java.util.Optional;

/**
 * The Game Boy's «system», one machine cycle at a time and headless: the divider and the timer (FF04–FF07), the
 * interrupt flags (FF0F), the joypad (FF00) and the switch that turns the BIOS off (FF50). It knows no pins; the part
 * {@code GameBoySystemBehavior} feeds it a {@link Cycle} per rising edge of the clock. Adapted in spirit from the
 * timers, interrupts and joypad of the author's own emulator (OSOM); the facts are Pan Docs'.
 *
 * <p>The divider is one 14-bit counter of machine cycles: DIV is its top eight bits (+1 every 64 cycles), a write
 * clears it, and TIMA counts the falling edges of the counter's bit chosen by TAC while the timer is on, so that a
 * write to DIV or TAC can itself make TIMA count, as in the real chip. When TIMA overflows it reads 00 for one cycle;
 * at the next edge it is loaded from TMA (the value TMA had before that edge's write) and the timer flag is set; a
 * write to TIMA in the cycle it reads 00 stays and cancels both.
 *
 * <p>Unused bits read 1 (IF bits 7–5, FF00 bits 7–6, TAC bits 7–3, FF50 bits 7–1: not in Pan Docs, from memory).
 * An interrupt request ({@link #requestInterrupts}) or an acknowledge at the same edge: the request wins.
 */
public final class GameBoySystem {

    /**
     * The system's registers by name. Which addresses the system answers is {@link GameBoyMap}'s (the one address
     * table); {@code GameBoyMapTest} checks that these registers cover exactly its rows of the system.
     */
    public enum Register {
        JOYPAD(0xFF00), DIV(0xFF04), TIMA(0xFF05), TMA(0xFF06), TAC(0xFF07), INTERRUPT_FLAGS(0xFF0F),
        BIOS_OFF(0xFF50);

        private final int address;

        Register(int address) {
            this.address = address;
        }

        /** Where the register is on the bus. */
        public int address() {
            return address;
        }

        /** The register at {@code address}, if the system answers there. */
        public static Optional<Register> at(int address) {
            for (Register register : values()) {
                if (register.address == address) {
                    return Optional.of(register);
                }
            }
            return Optional.empty();
        }
    }

    /** What the bus and the pins say at one rising edge: the access of the cycle, IACK and the gamepad's bus. */
    public record Cycle(int address, int dataOut, boolean read, boolean write, int acknowledged, int buttons) {
    }

    /** Whether the last access to a register of the system was a read or a write. */
    public enum Kind { NONE, READ, WRITE }

    /** The last access to one of the system's registers, with the byte read or written. */
    public record Access(Kind kind, int address, int value) {

        static final Access NONE = new Access(Kind.NONE, 0, 0);
    }

    /** Everything the system keeps between cycles: immutable, for «volver atrás». */
    public record State(int counter, int tima, int tma, int tac, int flags, int select, boolean reloadPending,
                        boolean biosOn, int pressedCount, int requested, Access lastAccess, int lastAcknowledged) {

        public State {
            Objects.requireNonNull(lastAccess, "lastAccess");
        }

        /** DIV: the counter's top eight bits. */
        public int div() {
            return counter >> DIV_SHIFT & BYTE;
        }
    }

    /** IF bit 2: the timer. */
    public static final int TIMER_FLAG = 0x04;
    /** IF bit 4: the joypad. */
    public static final int JOYPAD_FLAG = 0x10;
    /** The five interrupt sources: VBlank, STAT, timer, serial (never set), joypad. */
    public static final int FLAG_COUNT = 5;
    private static final int FLAGS_MASK = (1 << FLAG_COUNT) - 1;
    private static final int COUNTER_MASK = 0x3FFF;
    private static final int DIV_SHIFT = 6;
    private static final int DIV_TICK_BIT = 10;
    private static final int BYTE = 0xFF;
    private static final int TAC_MASK = 0x07;
    private static final int TAC_ENABLE = 0x04;
    private static final int TAC_RATE_MASK = 0x03;
    /** The counter bit TAC's rate picks: 256, 4, 16 and 64 cycles per count. */
    private static final int[] RATE_BITS = {7, 1, 3, 5};
    /** How many machine cycles TIMA takes to count once, for TAC's rates 00, 01, 10 and 11. */
    private static final int[] CYCLES_PER_COUNT = {256, 4, 16, 64};
    private static final int SELECT_MASK = 0x30;
    private static final int SELECT_DIRECTIONS = 0x10;
    private static final int SELECT_BUTTONS = 0x20;
    private static final int JOYPAD_UNUSED = 0xC0;
    private static final int NIBBLE = 0x0F;
    private static final int TAC_UNUSED = 0xF8;
    private static final int FLAGS_UNUSED = 0xE0;
    private static final int BIOS_UNUSED = 0xFE;
    private static final int GAMEPAD_BUTTONS_SHIFT = 4;

    private int counter;
    private int tima;
    private int tma;
    private int tac;
    private int flags;
    private int select = SELECT_MASK;
    private boolean reloadPending;
    private boolean biosOn;
    private int pressedCount;
    private int requested;
    private Access lastAccess = Access.NONE;
    private int lastAcknowledged = -1;

    /** How many machine cycles TIMA takes to count once at the rate {@code tac} (bits 1–0) picks. */
    public static int cyclesPerCount(int tac) {
        return CYCLES_PER_COUNT[tac & TAC_RATE_MASK];
    }

    /** Whether the system answers at {@code address}: only its own registers. */
    public static boolean answers(int address) {
        return GameBoyMap.isSystem(address);
    }

    /** Power on or RST: everything at its start, the BIOS on only when {@code bootFromBios}. */
    public void reset(boolean bootFromBios) {
        restore(new State(0, 0, 0, 0, 0, SELECT_MASK, false, bootFromBios, 0, 0, Access.NONE, -1));
    }

    /** Remembers interrupt requests (bit 0 VBlank, bit 1 STAT) for the next edge, which sets their flags. */
    public void requestInterrupts(int bits) {
        requested |= bits & FLAGS_MASK;
    }

    /** One machine cycle: the access, the timer, the joypad, the requests and the acknowledge, in that order. */
    public void step(Cycle cycle) {
        Objects.requireNonNull(cycle, "cycle");
        Optional<Register> register = Register.at(cycle.address());
        recordAccess(cycle, register);
        boolean timerSignal = timerSignal();
        int sets = requested;
        requested = 0;
        Register written = cycle.write() ? register.orElse(null) : null;
        sets |= resolveReload(written);
        if (written != null) {
            write(written, cycle.dataOut());
        }
        counter = (counter + 1) & COUNTER_MASK;
        if (timerSignal && !timerSignal()) {
            countTima();
        }
        sets |= joypadRequest(cycle.buttons());
        acknowledge(cycle.acknowledged());
        flags |= sets & FLAGS_MASK;
    }

    private void recordAccess(Cycle cycle, Optional<Register> register) {
        if (register.isEmpty() || cycle.read() == cycle.write()) {
            return;
        }
        lastAccess = cycle.read()
                ? new Access(Kind.READ, cycle.address(), read(cycle.address(), cycle.buttons()))
                : new Access(Kind.WRITE, cycle.address(), cycle.dataOut() & BYTE);
    }

    /** The timer flag when the pending reload happens now; a TIMA write at this edge keeps its value instead. */
    private int resolveReload(Register written) {
        if (!reloadPending) {
            return 0;
        }
        reloadPending = false;
        if (written == Register.TIMA) {
            return 0;
        }
        tima = tma;
        return TIMER_FLAG;
    }

    private void write(Register register, int value) {
        int byteValue = value & BYTE;
        switch (register) {
            case JOYPAD -> select = byteValue & SELECT_MASK;
            case DIV -> counter = 0;
            case TIMA -> tima = byteValue;
            case TMA -> tma = byteValue;
            case TAC -> tac = byteValue & TAC_MASK;
            case INTERRUPT_FLAGS -> flags = byteValue & FLAGS_MASK;
            case BIOS_OFF -> biosOn = false;
        }
    }

    private boolean timerSignal() {
        return (tac & TAC_ENABLE) != 0 && (counter >> RATE_BITS[tac & TAC_RATE_MASK] & 1) != 0;
    }

    private void countTima() {
        tima = (tima + 1) & BYTE;
        reloadPending = tima == 0;
    }

    /** The joypad flag when the number of pressed buttons in the selected groups goes from zero to some. */
    private int joypadRequest(int buttons) {
        int before = pressedCount;
        pressedCount = Integer.bitCount(pressed(buttons));
        return before == 0 && pressedCount > 0 ? JOYPAD_FLAG : 0;
    }

    private void acknowledge(int acknowledged) {
        int cleared = acknowledged & FLAGS_MASK;
        flags &= ~cleared;
        if (cleared != 0) {
            lastAcknowledged = Integer.numberOfTrailingZeros(cleared);
        }
    }

    /** The four lines of the selected groups, 1 = pressed: bit 0 A or right … bit 3 start or down. */
    private int pressed(int buttons) {
        int directions = buttons & NIBBLE;
        int actions = buttons >> GAMEPAD_BUTTONS_SHIFT & NIBBLE;
        return ((select & SELECT_DIRECTIONS) == 0 ? directions : 0) | ((select & SELECT_BUTTONS) == 0 ? actions : 0);
    }

    /** What the bus shows when {@code address} is read now with the gamepad's bus at {@code buttons}. */
    public int read(int address, int buttons) {
        Register register = Register.at(address).orElse(null);
        if (register == null) {
            return BYTE;
        }
        return switch (register) {
            case JOYPAD -> JOYPAD_UNUSED | select | (~pressed(buttons) & NIBBLE);
            case DIV -> div();
            case TIMA -> tima;
            case TMA -> tma;
            case TAC -> TAC_UNUSED | tac;
            case INTERRUPT_FLAGS -> FLAGS_UNUSED | flags;
            case BIOS_OFF -> BIOS_UNUSED | (biosOn ? 0 : 1);
        };
    }

    /** DIV: the divider's top eight bits. */
    public int div() {
        return state().div();
    }

    /** The timer's counter. */
    public int tima() {
        return tima;
    }

    /** What TIMA is loaded with after an overflow. */
    public int tma() {
        return tma;
    }

    /** The timer's control: bit 2 on, bits 1–0 the rate. */
    public int tac() {
        return tac;
    }

    /** The five interrupt flags, bit 0 VBlank … bit 4 joypad. */
    public int interruptFlags() {
        return flags;
    }

    /** What FF00's bits 5–4 were last written (the groups selected, 0 = selected). */
    public int joypadSelect() {
        return select;
    }

    /** Whether the BIOS is on: it was at the last reset and nothing wrote FF50 since. */
    public boolean biosOn() {
        return biosOn;
    }

    /** DIV's bit 4: its falling edge is the 512 Hz tick the sound will use. */
    public int divTick() {
        return counter >> DIV_TICK_BIT & 1;
    }

    /** The last read or write of one of the system's registers. */
    public Access lastAccess() {
        return lastAccess;
    }

    /** The flag (0–4) the last acknowledge cleared, or -1 before any. */
    public int lastAcknowledged() {
        return lastAcknowledged;
    }

    /** A copy of everything the system keeps. */
    public State state() {
        return new State(counter, tima, tma, tac, flags, select, reloadPending, biosOn, pressedCount, requested,
                lastAccess, lastAcknowledged);
    }

    /** Puts back a {@link #state()}. */
    public void restore(State saved) {
        counter = saved.counter();
        tima = saved.tima();
        tma = saved.tma();
        tac = saved.tac();
        flags = saved.flags();
        select = saved.select();
        reloadPending = saved.reloadPending();
        biosOn = saved.biosOn();
        pressedCount = saved.pressedCount();
        requested = saved.requested();
        lastAccess = saved.lastAccess();
        lastAcknowledged = saved.lastAcknowledged();
    }
}
