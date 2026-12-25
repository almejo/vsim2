package cl.almejo.vsim.core.component;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.riscv.Rv32Access;
import cl.almejo.vsim.core.computer.riscv.Rv32State;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Flags;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.computer.w65c02.W65c02Access;
import cl.almejo.vsim.core.computer.w65c02.W65c02Flags;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.core.pixels.OutOfRange;
import cl.almejo.vsim.core.pixels.PixelImage;
import cl.almejo.vsim.core.terminal.GlyphCache;
import cl.almejo.vsim.core.terminal.TerminalFrame;
import cl.almejo.vsim.core.value.Value;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public sealed interface VisibleState {

    VisibleState NONE = new None();

    /**
     * The Terminal screen {@code state} shows: a Terminal's own, or the integrated screen of a UART 16550; empty for
     * every other state (a UART with TX and RX pins too).
     */
    static Optional<TerminalState> terminalScreen(VisibleState state) {
        if (state instanceof TerminalState terminal) {
            return Optional.of(terminal);
        }
        return state instanceof UartState uart ? uart.screen() : Optional.empty();
    }

    record None() implements VisibleState {
    }

    record LedState(Value value) implements VisibleState {
    }

    /**
     * A «Máquina de estados»: its current state ({@code stateId} stable, {@code stateName} as shown) and where the
     * next clock edge takes it with today's inputs ({@code nextTransitionId} empty when no arrow is taken and it
     * stays; {@code nextStateId} empty only while {@code RST} holds it in the initial state). What the machine read
     * as 0 without wanting to: {@code undefinedInputsAtLastEdge}, the inputs its conditions read that were Z or in
     * conflict at the last clock edge, and {@code clockUndefined}, whether something drives {@code CLK} Z or in
     * conflict now, so the machine cannot advance (a {@code CLK} left free is not a problem).
     */
    record MachineVisibleState(String stateId, String stateName, Optional<String> nextStateId,
                               Optional<String> nextTransitionId, List<String> undefinedInputsAtLastEdge,
                               boolean clockUndefined) implements VisibleState {

        public MachineVisibleState {
            Objects.requireNonNull(stateId, "stateId");
            Objects.requireNonNull(stateName, "stateName");
            Objects.requireNonNull(nextStateId, "nextStateId");
            Objects.requireNonNull(nextTransitionId, "nextTransitionId");
            undefinedInputsAtLastEdge = List.copyOf(undefinedInputsAtLastEdge);
        }

        /** A machine that read every input and its clock as 0 or 1. */
        public MachineVisibleState(String stateId, String stateName, Optional<String> nextStateId,
                                   Optional<String> nextTransitionId) {
            this(stateId, stateName, nextStateId, nextTransitionId, List.of(), false);
        }
    }

    record SwitchState(Value value) implements VisibleState {
    }

    /**
     * What a Matriz LED shows: one {@code rows} entry per row, top to bottom, each as wide as the matrix has columns
     * (bit 0 is the rightmost LED). A bit that is 1 is lit, 0 is off and Z or X is unknown.
     */
    record LedMatrixState(List<Value> rows) implements VisibleState {

        public LedMatrixState {
            rows = List.copyOf(rows);
        }
    }

    /**
     * What a «Pantalla de píxeles» shows: an {@code image} that never changes, where the next write lands
     * ({@code cursorColumn} and {@code cursorRow}, both −1 when that is nowhere: X, Y outside or undefined) and the
     * points written outside since it was cleared. {@code owner} is a number unique to the behaviour that published it
     * and {@code version} grows with each of its changes. Equality and hash use those two only, never the pixels: the
     * canvas compares the states of every repaint. {@code writes} counts the writes since the image was blank, the
     * ones that landed outside included; it is what the AI reads besides the cursor, never the pixels.
     */
    record PixelScreenState(long owner, long version, PixelImage image, int cursorColumn, int cursorRow,
                            OutOfRange outOfRange, long writes) implements VisibleState {

        public PixelScreenState {
            Objects.requireNonNull(image, "image");
            Objects.requireNonNull(outOfRange, "outOfRange");
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof PixelScreenState state && owner == state.owner && version == state.version;
        }

        @Override
        public int hashCode() {
            return Objects.hash(owner, version);
        }
    }

    /**
     * A «CPU 6502 (W65C02S)» as its painter shows it: the processor's whole {@code state} after the last cycle, what
     * that cycle changed ({@code changed}, a bit per {@link Register}), the access the pins show for the next one
     * ({@code next}; the value of a read is not known yet), whether RDY held the last cycle back ({@code held}),
     * whether that cycle was not on the bus because BE was 0 ({@code offBus}), whether BE has let go of the bus now
     * ({@code busReleased}) and the names of the inputs that are not a 0 or a 1.
     */
    record Cpu6502State(W65c02State state, int changed, W65c02Access next, boolean held, boolean offBus,
                        boolean busReleased, List<String> undefinedInputs) implements VisibleState {

        /** What is lit when it changes, in the order of its bit in {@code changed}: the registers and each flag. */
        public enum Register { A, X, Y, PC, S, FLAG_N, FLAG_V, FLAG_D, FLAG_I, FLAG_Z, FLAG_C }

        public Cpu6502State {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(next, "next");
            undefinedInputs = List.copyOf(undefinedInputs);
        }

        /** The value of {@code register}: the byte or word of a register, 0 or its bit for a flag. */
        public int value(Register register) {
            return value(state.registers(), register);
        }

        private static int value(W65c02State.Registers registers, Register register) {
            return switch (register) {
                case A -> registers.a();
                case X -> registers.x();
                case Y -> registers.y();
                case PC -> registers.pc();
                case S -> registers.s();
                case FLAG_N -> registers.status() & W65c02Flags.NEGATIVE;
                case FLAG_V -> registers.status() & W65c02Flags.OVERFLOW;
                case FLAG_D -> registers.status() & W65c02Flags.DECIMAL;
                case FLAG_I -> registers.status() & W65c02Flags.INTERRUPTS_DISABLED;
                case FLAG_Z -> registers.status() & W65c02Flags.ZERO;
                case FLAG_C -> registers.status() & W65c02Flags.CARRY;
            };
        }

        /** The {@code changed} mask of the cycle that took the CPU from {@code before} to {@code after}. */
        public static int changedBetween(W65c02State before, W65c02State after) {
            int mask = 0;
            for (Register register : Register.values()) {
                if (value(before.registers(), register) != value(after.registers(), register)) {
                    mask |= 1 << register.ordinal();
                }
            }
            return mask;
        }

        /** Whether the last cycle changed {@code register}. */
        public boolean changed(Register register) {
            return (changed >>> register.ordinal() & 1) != 0;
        }
    }

    /**
     * A «Núcleo Game Boy (SM83)» as its painter shows it: the processor's whole {@code state} after the last machine
     * cycle (its registers, the instruction in progress and its cycle, the bus access of that cycle in
     * {@code state.progress().lastAccess()}), which registers that cycle changed ({@code changed}, a bit per
     * {@link Register}), the access the pins announce for the next cycle ({@code next}; a read's value is not known
     * yet, so 0), and what is wrong with the inputs it reads now: {@code clockUndefined} (CLK driven Z or in
     * conflict), {@code resetUndefined} and {@code interruptsUndefined} (RST or IRQ not 0 or 1 at the last edge).
     */
    record GameBoyCoreState(Sm83State state, int changed, Sm83Access next, boolean clockUndefined,
                            boolean resetUndefined, boolean interruptsUndefined, boolean busReleased,
                            boolean dmaUndefined) implements VisibleState {

        /** A state with the bus the core's own (no DMA) and DMA defined. */
        public GameBoyCoreState(Sm83State state, int changed, Sm83Access next, boolean clockUndefined,
                                boolean resetUndefined, boolean interruptsUndefined) {
            this(state, changed, next, clockUndefined, resetUndefined, interruptsUndefined, false, false);
        }

        /**
         * The registers whose change is lit, in the order of their bit in {@code changed}; the four flags of F
         * each on their own, so a flag that went out this cycle can be lit too.
         */
        public enum Register { A, F, B, C, D, E, H, L, PC, SP, FLAG_Z, FLAG_N, FLAG_H, FLAG_C }

        public GameBoyCoreState {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(next, "next");
        }

        /**
         * The value of {@code register} in {@code state}: the byte or word of a register, 0 or 1 for a flag. The one
         * mapping from {@link Register} to the core's state, for the part's «changed» marks and the painter.
         */
        public static int value(Sm83State state, Register register) {
            Sm83State.Registers registers = state.registers();
            return switch (register) {
                case A -> registers.a();
                case F -> registers.f();
                case B -> registers.b();
                case C -> registers.c();
                case D -> registers.d();
                case E -> registers.e();
                case H -> registers.h();
                case L -> registers.l();
                case PC -> registers.pc();
                case SP -> registers.sp();
                case FLAG_Z -> flagBit(registers, Sm83Flags.ZERO);
                case FLAG_N -> flagBit(registers, Sm83Flags.SUBTRACT);
                case FLAG_H -> flagBit(registers, Sm83Flags.HALF_CARRY);
                case FLAG_C -> flagBit(registers, Sm83Flags.CARRY);
            };
        }

        private static int flagBit(Sm83State.Registers registers, int mask) {
            return registers.flag(mask) ? 1 : 0;
        }

        /** The {@code changed} mask for the cycle that took the core from {@code before} to {@code after}. */
        public static int changedBetween(Sm83State before, Sm83State after) {
            int mask = 0;
            for (Register register : Register.values()) {
                if (value(before, register) != value(after, register)) {
                    mask |= 1 << register.ordinal();
                }
            }
            return mask;
        }

        /** The value of {@code register} in this state; see {@link #value(Sm83State, Register)}. */
        public int value(Register register) {
            return value(state, register);
        }

        /** Whether the last cycle changed {@code register}. */
        public boolean changed(Register register) {
            return (changed >>> register.ordinal() & 1) != 0;
        }

        /** The bus access of the last cycle. */
        public Sm83Access access() {
            return state.progress().lastAccess();
        }

        /** The bit of the interrupt the last cycle took, 0 when none. */
        public int interruptTaken() {
            return state.progress().interruptTaken();
        }
    }

    /**
     * A «CPU RISC-V» as its painter and Propiedades show it: the processor's whole {@code state} after the last clock
     * (its registers, the instruction, what the pins show now, its control registers and why it stopped), what that
     * clock did ({@code last}) and which inputs are not a 0 or a 1.
     */
    record RiscvCoreState(Rv32State state, LastClock last, Undefined undefined) implements VisibleState {

        /**
         * What the last clock did.
         *
         * @param taken             the access whose answer it took, empty before the first clock and after a reset
         * @param word              the word DI gave, for a read
         * @param wordUndefined     whether a byte the read needed was not defined
         * @param cycle             which clock of its instruction it was, from 1; 0 when it belongs to none
         * @param cycles            how many clocks that instruction takes
         * @param counterChanged    whether the program counter moved
         * @param permissionChanged whether interrupts became allowed or forbidden
         */
        public record LastClock(Optional<Rv32Access> taken, int word, boolean wordUndefined, int cycle, int cycles,
                                boolean counterChanged, boolean permissionChanged) {

            /** Nothing yet: what a processor that has not run shows. */
            public static final LastClock NONE =
                    new LastClock(Optional.empty(), 0, false, 0, 0, false, false);

            public LastClock {
                Objects.requireNonNull(taken, "taken");
            }
        }

        /** The inputs that are not a 0 or a 1: CLK now, RST and the three requests at the last clock. */
        public record Undefined(boolean clock, boolean reset, boolean external, boolean timer, boolean software) {

            /** Every input as it should be. */
            public static final Undefined NONE = new Undefined(false, false, false, false, false);

            /** Whether any input is wrong. */
            public boolean any() {
                return clock || reset || external || timer || software;
            }
        }

        public RiscvCoreState {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(last, "last");
            Objects.requireNonNull(undefined, "undefined");
        }
    }

    /**
     * A «Video Game Boy» as its painter and inspector show it: the video's whole {@code video} state after the last
     * machine cycle (registers, LY, mode, DMA, VRAM and OAM shared, not copied), the {@code last} thing it did on its
     * pins, and the interrupt requests of that cycle ({@code interrupts}: bit 0 frame, bit 1 line).
     */
    record GameBoyVideoPartState(GameBoyVideoEvent last, int interrupts, GameBoyVideoState video)
            implements VisibleState {

        public GameBoyVideoPartState {
            Objects.requireNonNull(last, "last");
            Objects.requireNonNull(video, "video");
        }
    }

    /**
     * A «Sistema Game Boy» as its painter shows it: the registers it keeps after the last cycle, the gamepad's bus
     * as it is now ({@code buttons}, bit 0 right … bit 7 start, 1 = held) and what is wrong with the inputs:
     * {@code clockUndefined} (CLK driven Z or in conflict), {@code resetUndefined} (RST at the last edge) and
     * {@code accessUndefined} (A, RD or WR not 0 or 1 at the last edge: no access was made).
     */
    record GameBoySystemState(GameBoySystem.State registers, int buttons, boolean clockUndefined,
                              boolean resetUndefined, boolean accessUndefined) implements VisibleState {

        public GameBoySystemState {
            Objects.requireNonNull(registers, "registers");
        }
    }

    /**
     * A «Cartucho Game Boy» as its painter shows it: where its banks are and what its registers hold after the last
     * cycle, and what is wrong with its inputs ({@code clockUndefined}, {@code resetUndefined} at the last edge,
     * {@code accessUndefined}: no access was made) or with its image ({@code noImage}: nothing is loaded).
     */
    record GameBoyCartridgeState(GameBoyCartridge.Shown shown, boolean clockUndefined, boolean resetUndefined,
                                 boolean accessUndefined, boolean noImage) implements VisibleState {

        public GameBoyCartridgeState {
            Objects.requireNonNull(shown, "shown");
        }
    }

    /**
     * A «Sonido Game Boy» as its painter shows it: the chip as the last cycle left it (registers, channels, scopes) and
     * what is wrong with the inputs: {@code clockUndefined} (CLK driven Z or in conflict), {@code resetUndefined} (RST
     * at the last edge), {@code dividerUndefined} (DIV driven Z or in conflict) and {@code accessUndefined} (A, RD or
     * WR not 0 or 1 at the last edge: no access was made).
     */
    record GameBoySoundState(GameBoySound.State sound, boolean clockUndefined, boolean resetUndefined,
                             boolean dividerUndefined, boolean accessUndefined) implements VisibleState {

        public GameBoySoundState {
            Objects.requireNonNull(sound, "sound");
        }
    }

    /**
     * A «DMG-CPU», the Game Boy's chip in one part: what each of its blocks shows, the same as the loose part that
     * does its work.
     */
    record DmgCpuState(GameBoyCoreState core, GameBoyVideoPartState video, GameBoySystemState system,
                       GameBoySoundState sound) implements VisibleState {

        public DmgCpuState {
            Objects.requireNonNull(core, "core");
            Objects.requireNonNull(video, "video");
            Objects.requireNonNull(system, "system");
            Objects.requireNonNull(sound, "sound");
        }
    }

    /** The value a constant drives, for its painter. */
    record ConstantState(Value value) implements VisibleState {
    }

    record ClockState(Value value) implements VisibleState {
    }

    /** Value with one bit per display input; pin 0 is the least significant bit. */
    record SevenSegmentsState(Value value) implements VisibleState {
    }

    /** The operation an ALU block is doing now: its OP code (0..7), or -1 while OP is undefined. */
    record AluState(int operation) implements VisibleState {
    }

    /** The value a register or counter block holds now (all Z after loading an undefined D). */
    record StoredValueState(Value value) implements VisibleState {
    }

    /**
     * A Teclado's queue: {@code version} grows with every change of it, {@code queue} holds the first
     * {@link #SHOWN_BYTES} bytes (0 to 255) not read yet, {@code size} all of them and {@code cursor} the typing
     * cursor (0 to {@code size}).
     */
    record KeyboardState(long version, List<Integer> queue, int size, int cursor) implements VisibleState {

        /** How many bytes of the queue a state carries. */
        public static final int SHOWN_BYTES = 64;

        public KeyboardState {
            queue = List.copyOf(queue);
        }
    }

    /**
     * A Terminal as its painter shows it: an immutable {@code frame} of its screen, the screen's {@code version},
     * whether it draws with an external character ROM and the {@code glyphs} read from it so far (spec §8.8; empty
     * with the internal generator). {@code owner} is a number unique to the behaviour that published it, so a screen
     * started over («Reiniciar», a rebuilt part) never looks like an older one with the same version. Equality and hash
     * use {@code owner}, {@code version}, {@code externalGlyphs} and the glyphs' generation only, never the cells or
     * the bitmaps: the canvas compares the states of every part on every frame, and a version is enough to know the
     * screen changed.
     */
    record TerminalState(long owner, long version, TerminalFrame frame, boolean externalGlyphs, GlyphCache glyphs)
            implements VisibleState {

        public TerminalState {
            Objects.requireNonNull(frame, "frame");
            Objects.requireNonNull(glyphs, "glyphs");
        }

        /** A state without glyphs from a character ROM. */
        public TerminalState(long owner, long version, TerminalFrame frame, boolean externalGlyphs) {
            this(owner, version, frame, externalGlyphs, GlyphCache.EMPTY);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof TerminalState state && owner == state.owner && version == state.version
                    && externalGlyphs == state.externalGlyphs
                    && glyphs.generation() == state.glyphs.generation();
        }

        @Override
        public int hashCode() {
            return Objects.hash(owner, version, externalGlyphs, glyphs.generation());
        }
    }

    /**
     * A UART 16550's eight registers as its painter shows them (spec §12, mockup «uart0»), behind DLAB or not.
     * {@code receiver} is the byte RBR would give now and {@code transmitter} the last byte written to THR, both -1
     * when there is none; the others are the register values (0 to 255) a CPU would read, {@code fifoControl} the last
     * one written to FCR.
     */
    record UartRegisters(int receiver, int transmitter, int interruptEnable, int interruptIdentification,
                         int fifoControl, int lineControl, int modemControl, int lineStatus, int modemStatus,
                         int scratch, int divisorLow, int divisorHigh) {
    }

    /**
     * A UART 16550: its {@code registers}, how many received bytes wait to be read ({@code received}: the FIFO with
     * pins, the typed bytes with the integrated keyboard) and, with the integrated screen, that screen as a Terminal
     * shows it (equal by its owner and version, so comparing states never compares cells).
     */
    record UartState(UartRegisters registers, int received, Optional<TerminalState> screen) implements VisibleState {

        public UartState {
            Objects.requireNonNull(registers, "registers");
            Objects.requireNonNull(screen, "screen");
        }
    }

    record TimeDiagramState(List<TimeDiagramSample> samples) implements VisibleState {
        public TimeDiagramState {
            samples = List.copyOf(samples);
        }
    }

    /** What a memory did last: nothing yet (or since its contents were restored), a read or a write. */
    enum MemoryAccess { NONE, READ, WRITE }

    /**
     * A RAM or ROM as its painter shows it: whether it is selected ({@code CS} = 1), its last access and that access's
     * address ({@code -1} before the first one), and the content window: the words from {@code firstWindowAddress} on
     * (five, or every word of a smaller memory), placed around the last address and kept inside the memory. A word the
     * simulation stored as undefined (all Z) is 0 in {@code window} and has its bit set in {@code undefinedWindowWords}
     * (bit {@code row} for {@code window.get(row)}), so the painter shows it as «Z».
     *
     * <p>{@code lastRead} and {@code lastWrite} tell the last read and the last write apart from the last access, each
     * with a count that only grows, so a view that compares them with the state it showed before can tell which
     * accesses happened in between (a counter that moves the address right after each write would otherwise hide
     * every write behind the next read).
     */
    record MemoryState(boolean enabled, MemoryAccess lastAccess, long lastAddress, long firstWindowAddress,
                       List<Long> window, long undefinedWindowWords, LastRead lastRead, LastWrite lastWrite)
            implements VisibleState {
        public MemoryState {
            window = List.copyOf(window);
            Objects.requireNonNull(lastRead, "lastRead");
            Objects.requireNonNull(lastWrite, "lastWrite");
        }

        /** A state without the read and write tallies (none so far). */
        public MemoryState(boolean enabled, MemoryAccess lastAccess, long lastAddress, long firstWindowAddress,
                           List<Long> window, long undefinedWindowWords) {
            this(enabled, lastAccess, lastAddress, firstWindowAddress, window, undefinedWindowWords, LastRead.NONE,
                    LastWrite.NONE);
        }

        /** A state whose window words are all defined. */
        public MemoryState(boolean enabled, MemoryAccess lastAccess, long lastAddress, long firstWindowAddress,
                           List<Long> window) {
            this(enabled, lastAccess, lastAddress, firstWindowAddress, window, 0);
        }

        /** Whether the word in window row {@code row} has something written undefined. */
        public boolean undefinedAt(int row) {
            return row >= 0 && row < Long.SIZE && (undefinedWindowWords >>> row & 1L) != 0;
        }

        /** Whether the window holds the word at {@code address}. */
        public boolean windowHolds(long address) {
            return address >= firstWindowAddress && address < firstWindowAddress + window.size();
        }

        /**
         * This state as if its last write were its last access: the write, its address and the window around it.
         * Itself when there is no write to show.
         */
        public MemoryState showingWrite() {
            if (lastWrite.address() < 0) {
                return this;
            }
            return new MemoryState(enabled, MemoryAccess.WRITE, lastWrite.address(), lastWrite.firstWindowAddress(),
                    lastWrite.window(), lastWrite.undefinedWindowWords(), lastRead, lastWrite);
        }
    }

    /**
     * A memory's last read: how many reads it has counted in all ({@code count}, it only grows, also across a
     * restore), and the simulation time and address of the last one ({@code -1} before the first one and since a
     * restore).
     */
    record LastRead(long count, long time, long address) {

        /** No read yet. */
        public static final LastRead NONE = new LastRead(0, -1, -1);
    }

    /**
     * A memory's last write, like {@link LastRead}, plus the content window around its address as it is now (like
     * {@link MemoryState}'s), so a view can show the written word even when the last access was a read far from it.
     *
     * <p>{@code writtenBits} are the bits of the word that write wrote: all of them, or with «Escritura por bytes»
     * those of the chosen bytes (0: no write yet).
     */
    record LastWrite(long count, long time, long address, long firstWindowAddress, List<Long> window,
                     long undefinedWindowWords, long writtenBits) {

        /** No write yet. */
        public static final LastWrite NONE = new LastWrite(0, -1, -1, 0, List.of(), 0, 0);

        public LastWrite {
            window = List.copyOf(window);
        }
    }
}
