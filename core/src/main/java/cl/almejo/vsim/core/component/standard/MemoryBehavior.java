package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.MemoryAccess;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.memory.MemoryPages;
import cl.almejo.vsim.core.memory.MutableMemoryContents;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * A RAM or a ROM while simulating (memory spec §2). Reading is combinational: Q (or a shared D) shows the word at A
 * {@code delay} after A changes. A RAM writes D at A on the clock's edge (falling unless «Flanco» says rising), A, D,
 * WE and CS sampled at the edge, or, writing «sin reloj», all the time WE = 1. Only with CS = 1 (unconnected counts as
 * 1) and WE = 1 (unconnected counts as 0); a conflict on either, or an address with a Z bit, writes nothing and reads
 * all Z; an undefined D stores an undefined word, which reads back all Z.
 *
 * <p>With «Escritura por bytes» WE has a bit per byte, bit 0 the lowest, each with the rules of WE; only the bytes
 * written must be defined in D, and what is undefined is kept, and read back as Z, byte by byte.
 *
 * <p>With «un solo bus D» the memory drives D only while CS = 1 and WE = 0, and lets go of it at once (no delay)
 * otherwise, cancelling a read still on its way, so a student's driver can take the bus to write.
 *
 * <p>Belongs to the simulation thread. Other threads see it through {@link #visibleState()} (immutable, built only
 * when something changed) and copies made on that thread ({@link #liveContents()}).
 */
public final class MemoryBehavior implements Behavior {

    /** How many words the content window shows. */
    static final int WINDOW_WORDS = 5;

    private final MemoryPinout pinout;
    private final long words;
    private final int delay;
    /** The initial contents, cut to what this memory addresses (the parameter keeps the rest). */
    private final MemoryContents initial;
    /** {@code initial} as pages, what every saved state measures its words against. */
    private final MemoryPages initialPages;
    private final MemoryAccessLog accessLog;
    private MutableMemoryContents live;
    /** The bits of each address written undefined; they read Z until written again. */
    private final Map<Long, Long> undefinedBits = new HashMap<>();
    /** Every bit of a word. */
    private final long wordMask;

    private final ClockEdgeDetector edgeDetector;
    /** The address of the last counted read, or -1 when the next defined read counts whatever its address. */
    private long lastReadAddress = -1;
    /** The last write «sin reloj»: address and value, so a level write is counted once while nothing changes. */
    private long lastLevelWriteAddress = -1;
    /** The bits that last write «sin reloj» wrote. */
    private long lastLevelWrittenBits;
    /** The word that last write left (Z on its undefined bits). */
    private Value lastLevelWrite = Value.HIGH_IMPEDANCE;
    private boolean enabled;
    private MemoryAccess lastAccess = MemoryAccess.NONE;
    private long lastAddress = -1;
    /** Reads counted in all (never reset), and the time and address of the last one (-1: none since the start). */
    private long readCount;
    private long latestReadTime = -1;
    private long latestReadAddress = -1;
    /** Writes made in all (never reset), and the time and address of the last one (-1: none since the start). */
    private long writeCount;
    private long lastWriteTime = -1;
    private long lastWriteAddress = -1;
    /** The bits of its word the last write wrote: all of them, or those of the chosen bytes. */
    private long lastWrittenBits;
    /** What the outputs (Q, or a shared D) were last told to show; null before the first time. */
    private Value requestedOutput;
    /** Bumped on each shared-D request, so a read still on its way never drives after a release. */
    private long dataGeneration;
    private VisibleState.MemoryState visibleState;

    MemoryBehavior(MemoryPinout pinout, long words, int delay, MemoryContents contents,
                   ClockEdgeDetector edgeDetector) {
        this.edgeDetector = edgeDetector;
        this.pinout = pinout;
        this.wordMask = Value.maskFor(pinout.width());
        this.words = words;
        this.delay = delay;
        this.initial = fitted(contents, words, pinout.width());
        this.initialPages = MemoryPages.of(initial);
        this.accessLog = new MemoryAccessLog(words);
        this.live = new MutableMemoryContents(initialPages);
    }

    /** {@code contents} without the words past the last address and the bits past the width. */
    private static MemoryContents fitted(MemoryContents contents, long words, int width) {
        long mask = Value.maskFor(width);
        if (contents.highestAddress() < words && contents.widestBits() <= width) {
            return contents;
        }
        MutableMemoryContents fitted = new MutableMemoryContents();
        contents.forEachNonZero((address, value) -> {
            if (address < words) {
                fitted.set(address, value & mask);
            }
        });
        return fitted.snapshot();
    }

    /** The reads and writes so far, for the memory map. */
    public MemoryAccessLog accessLog() {
        return accessLog;
    }

    /** This memory now as the memory map draws it, without copying: good until something runs. */
    public MemoryImage liveImage() {
        return accessLog.liveImage(live);
    }

    /** A photo of this memory now as the memory map draws it, sharing the pages nothing touched since the last. */
    public MemoryImage photoImage() {
        return accessLog.photoImage(live.frozenPages());
    }

    /** The words now (writes included; an undefined word as 0), as immutable contents sharing unchanged pages. */
    public MemoryContents liveContents() {
        return live.snapshot();
    }

    @Override
    public void initialize(BehaviorContext context) {
        if (pinout.clocked()) {
            edgeDetector.start(context.input(pinout.clock()));
        }
        refresh(context, true);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        boolean clockMoved = pinout.clocked() && pinIndex == pinout.clock();
        boolean clockEdge = clockMoved && edgeDetector.step(context.input(pinIndex));
        if (clockMoved && !clockEdge && !readPending()) {
            return;
        }
        boolean wrote = pinout.isRam() && writeIfDue(context, clockEdge);
        // While writing «sin reloj» every evaluation is part of the write, never a read.
        boolean levelWriting = pinout.isRam() && !pinout.clocked() && writtenBits(context) != 0;
        refresh(context, !wrote && !levelWriting);
    }

    /**
     * Whether the memory is selected and the word at A does not count as read yet (after a write, the next change does
     * it): the only thing a clock change that is not the edge can bring, as every other pin was heard when it moved.
     */
    private boolean readPending() {
        return enabled && lastReadAddress < 0;
    }

    @Override
    public void restoreInitialState(BehaviorContext context) {
        live = new MutableMemoryContents(initial);
        undefinedBits.clear();
        lastReadAddress = -1;
        lastLevelWriteAddress = -1;
        lastAccess = MemoryAccess.NONE;
        lastAddress = -1;
        latestReadTime = -1;
        latestReadAddress = -1;
        lastWriteTime = -1;
        lastWriteAddress = -1;
        lastWrittenBits = 0;
        visibleState = null;
        refresh(context, false);
    }

    /**
     * The words (a photo sharing the pages nothing wrote since the last one), the undefined bits, the counters, the
     * statistics and what reads and writes keep between events.
     */
    @Override
    public BehaviorState saveState() {
        return new MemoryBehaviorState(initialPages, live.frozenPages(), undefinedBits, accessLog.counts(),
                new MemoryBehaviorState.Statistics(readCount, latestReadTime, latestReadAddress, writeCount,
                        lastWriteTime, lastWriteAddress, lastWrittenBits, lastAccess, lastAddress),
                new MemoryBehaviorState.Tracking(edgeDetector.previousClock(), enabled, lastReadAddress,
                        lastLevelWriteAddress, lastLevelWrittenBits, lastLevelWrite,
                        Optional.ofNullable(requestedOutput), dataGeneration));
    }

    /** Puts back a {@link MemoryBehaviorState}: the words share the photo's pages until the next write. */
    @Override
    public void restoreState(BehaviorState state) {
        MemoryBehaviorState saved = (MemoryBehaviorState) state;
        live = new MutableMemoryContents(saved.words());
        undefinedBits.clear();
        undefinedBits.putAll(saved.undefinedBits());
        accessLog.restore(saved.counts());
        restoreStatistics(saved.statistics());
        restoreTracking(saved.tracking());
        visibleState = null;
    }

    private void restoreStatistics(MemoryBehaviorState.Statistics statistics) {
        readCount = statistics.readCount();
        latestReadTime = statistics.latestReadTime();
        latestReadAddress = statistics.latestReadAddress();
        writeCount = statistics.writeCount();
        lastWriteTime = statistics.lastWriteTime();
        lastWriteAddress = statistics.lastWriteAddress();
        lastWrittenBits = statistics.lastWrittenBits();
        lastAccess = statistics.lastAccess();
        lastAddress = statistics.lastAddress();
    }

    private void restoreTracking(MemoryBehaviorState.Tracking tracking) {
        edgeDetector.restorePreviousClock(tracking.clock());
        enabled = tracking.enabled();
        lastReadAddress = tracking.lastReadAddress();
        lastLevelWriteAddress = tracking.lastLevelWriteAddress();
        lastLevelWrittenBits = tracking.lastLevelWrittenBits();
        lastLevelWrite = tracking.lastLevelWrite();
        requestedOutput = tracking.requestedOutput().orElse(null);
        dataGeneration = tracking.dataGeneration();
    }

    /** Writes D at A when this is the moment to (the chosen clock edge, or WE ≠ 0 «sin reloj»); true when it wrote. */
    private boolean writeIfDue(BehaviorContext context, boolean clockEdge) {
        long written = writtenBits(context);
        if (written == 0) {
            lastLevelWriteAddress = -1;
            return false;
        }
        if (pinout.clocked() ? !clockEdge : sharedDataStillDriven()) {
            return false;
        }
        OptionalLong address = address(context);
        if (address.isEmpty()) {
            return false;
        }
        Value stored = storedWord(context, address.getAsLong(), written);
        if (!pinout.clocked() && address.getAsLong() == lastLevelWriteAddress && written == lastLevelWrittenBits
                && stored.equals(lastLevelWrite)) {
            return false;
        }
        store(context, address.getAsLong(), written, stored);
        return true;
    }

    /** The bits of the word a write reaches now, none unless CS = 1 and some WE is 1. */
    private long writtenBits(BehaviorContext context) {
        if (!selected(context)) {
            return 0;
        }
        if (!pinout.byteWrites()) {
            return BlockSignals.control(context.input(pinout.writeEnable()), false).orElse(false) ? wordMask : 0;
        }
        return bitsOfBytes(chosenBytes(context));
    }

    /**
     * WE with «Escritura por bytes», a bit per byte. An unconnected bit counts as 0; a conflict chooses nothing of its
     * pin, so on the one bus pin, where the value does not say which bit it is on, of the whole word.
     */
    private long chosenBytes(BehaviorContext context) {
        if (!pinout.loose()) {
            Value writeEnable = context.input(pinout.writeEnable());
            return writeEnable.conflict() ? 0 : writeEnable.bits();
        }
        long chosen = 0;
        for (int lane = 0; lane < pinout.lanes(); lane++) {
            if (BlockSignals.control(context.input(pinout.writeEnable() + lane), false).orElse(false)) {
                chosen |= 1L << lane;
            }
        }
        return chosen;
    }

    /** The bits of the bytes whose bit in {@code bytes} is 1. */
    private long bitsOfBytes(long bytes) {
        long bits = 0;
        for (int lane = 0; lane < pinout.lanes(); lane++) {
            if ((bytes >>> lane & 1L) != 0) {
                bits |= ByteLanes.maskOf(lane);
            }
        }
        return bits;
    }

    /**
     * The word {@code address} holds after writing D's {@code written} bits, Z where it is undefined: without
     * «Escritura por bytes» D or an undefined word, with it byte by byte.
     */
    private Value storedWord(BehaviorContext context, long address, long written) {
        if (!pinout.byteWrites()) {
            Value input = word(context, pinout.firstData());
            return input.isFullyDefined() ? input : Value.highImpedance(pinout.width());
        }
        Value data = dataBytes(context);
        long undefined = undefinedBits.getOrDefault(address, 0L) & ~written
                | wholeBytes(data.highImpedanceMask() & written);
        long stored = live.word(address) & ~written | data.bits() & written;
        return new Value(pinout.width(), stored, undefined, false);
    }

    /**
     * D with «Escritura por bytes»: Z on the bits that are not 0 or 1. A conflict on the one bus pin does not say
     * where it is, so it leaves every bit undefined.
     */
    private Value dataBytes(BehaviorContext context) {
        if (!pinout.loose()) {
            Value input = context.input(pinout.firstData());
            return input.conflict() ? Value.highImpedance(pinout.width()) : input;
        }
        return gathered(context, pinout.firstData(), pinout.width());
    }

    /** {@code bits} spread to the whole of every byte that has one of them. */
    private long wholeBytes(long bits) {
        long whole = 0;
        for (int lane = 0; lane < pinout.lanes(); lane++) {
            if (ByteLanes.touches(bits, lane)) {
                whole |= ByteLanes.maskOf(lane);
            }
        }
        return whole;
    }

    private boolean selected(BehaviorContext context) {
        return BlockSignals.control(context.input(pinout.chipSelect()), true).orElse(false);
    }

    /** A shared D the memory has not let go of yet: what the net shows is partly the memory's own read. */
    private boolean sharedDataStillDriven() {
        return pinout.shared() && requestedOutput != null && !requestedOutput.isFullyHighImpedance();
    }

    /** Stores {@code stored}, the word as {@code address} now holds it, of which {@code written} bits were written. */
    private void store(BehaviorContext context, long address, long written, Value stored) {
        live.set(address, stored.bits());
        if (stored.highImpedanceMask() == 0) {
            undefinedBits.remove(address);
        } else {
            undefinedBits.put(address, stored.highImpedanceMask());
        }
        lastLevelWriteAddress = pinout.clocked() ? -1 : address;
        lastLevelWrittenBits = written;
        lastLevelWrite = stored;
        lastWrittenBits = written;
        accessLog.write(address, context.now());
        lastAccess = MemoryAccess.WRITE;
        lastAddress = address;
        writeCount++;
        lastWriteTime = context.now();
        lastWriteAddress = address;
        lastReadAddress = -1;
        visibleState = null;
    }

    /**
     * Puts on the outputs what they must show now and counts a read when {@code countRead} and it is one (spec §2:
     * a new address, or the first read after a write or after CS came back).
     */
    private void refresh(BehaviorContext context, boolean countRead) {
        boolean nowEnabled = selected(context);
        if (nowEnabled != enabled) {
            enabled = nowEnabled;
            visibleState = null;
        }
        if (!nowEnabled) {
            lastReadAddress = -1;
            release(context);
            return;
        }
        OptionalLong address = address(context);
        if (address.isEmpty() || pinout.shared() && !readingOnSharedData(context)) {
            release(context);
            return;
        }
        long at = address.getAsLong();
        drive(context, wordAt(at));
        if (countRead && at != lastReadAddress) {
            accessLog.read(at, context.now());
            lastReadAddress = at;
            readCount++;
            latestReadTime = context.now();
            latestReadAddress = at;
            lastAccess = MemoryAccess.READ;
            lastAddress = at;
            visibleState = null;
        }
    }

    /** The word {@code address} holds, Z on its undefined bits. */
    private Value wordAt(long address) {
        Long undefined = undefinedBits.get(address);
        if (undefined == null) {
            return Value.of(pinout.width(), live.word(address));
        }
        return undefined == wordMask ? Value.highImpedance(pinout.width())
                : new Value(pinout.width(), live.word(address), undefined, false);
    }

    /**
     * A shared D is driven only while every WE is surely 0 (unconnected counts as 0; a conflict lets go of the bus).
     */
    private boolean readingOnSharedData(BehaviorContext context) {
        for (int pin = 0; pin < pinout.writeEnablePins(); pin++) {
            Value writeEnable = context.input(pinout.writeEnable() + pin);
            // a bit in Z reads as 0 in bits(), the rest value of WE
            if (writeEnable.conflict() || writeEnable.bits() != 0) {
                return false;
            }
        }
        return true;
    }

    private void release(BehaviorContext context) {
        Value released = Value.highImpedance(pinout.width());
        if (pinout.shared()) {
            if (requestedOutput != null && requestedOutput.equals(released)) {
                return;
            }
            requestedOutput = released;
            dataGeneration++;
            driveWord(context, pinout.firstData(), released, 0);
            return;
        }
        drive(context, released);
    }

    /** Shows {@code value} on the data out ({@code delay} later), unless that is already what it was told. */
    private void drive(BehaviorContext context, Value value) {
        if (value.equals(requestedOutput)) {
            return;
        }
        requestedOutput = value;
        if (!pinout.shared()) {
            driveWord(context, pinout.firstOutput(), value, delay);
            return;
        }
        long generation = ++dataGeneration;
        context.schedule(delay, () -> {
            if (generation == dataGeneration) {
                driveWord(context, pinout.firstData(), value, 0);
            }
        });
    }

    /** Drives a word on its bus pin, or bit by bit on loose pins from {@code firstPin}. */
    private void driveWord(BehaviorContext context, int firstPin, Value value, long driveDelay) {
        if (!pinout.loose()) {
            context.drive(firstPin, value, driveDelay);
            return;
        }
        for (int bit = 0; bit < pinout.width(); bit++) {
            Value bitValue = (value.highImpedanceMask() >>> bit & 1L) != 0 ? Value.HIGH_IMPEDANCE
                    : Value.of((value.bits() >>> bit & 1L) != 0);
            context.drive(firstPin + bit, bitValue, driveDelay);
        }
    }

    /** The address on A, empty unless every bit is 0 or 1. */
    private OptionalLong address(BehaviorContext context) {
        Value address = word(context, pinout.firstAddress());
        return address.isFullyDefined() ? OptionalLong.of(address.bits()) : OptionalLong.empty();
    }

    /**
     * The word on a bus pin, or gathered from the loose pins from {@code firstPin} (one bit each). With loose pins only
     * whether it is fully defined and its bits matter: any Z or conflict makes it undefined.
     */
    private Value word(BehaviorContext context, int firstPin) {
        int bits = firstPin == pinout.firstAddress() ? pinout.addressBits() : pinout.width();
        if (!pinout.loose()) {
            return context.input(firstPin);
        }
        Value gathered = gathered(context, firstPin, bits);
        return gathered.isFullyDefined() ? gathered : Value.highImpedance(bits);
    }

    /** The word on {@code bits} loose pins from {@code firstPin}, Z on the bits that are not 0 or 1. */
    private static Value gathered(BehaviorContext context, int firstPin, int bits) {
        long value = 0;
        long undefined = 0;
        for (int bit = 0; bit < bits; bit++) {
            Value input = context.input(firstPin + bit);
            if (input.isFullyDefined()) {
                value |= input.bits() << bit;
            } else {
                undefined |= 1L << bit;
            }
        }
        return new Value(bits, value, undefined, false);
    }

    @Override
    public VisibleState visibleState() {
        VisibleState.MemoryState state = visibleState;
        if (state == null) {
            state = buildVisibleState();
            visibleState = state;
        }
        return state;
    }

    private VisibleState.MemoryState buildVisibleState() {
        long first = windowStart(lastAddress);
        List<Long> window = window(first);
        VisibleState.LastRead lastRead = readCount == 0 ? VisibleState.LastRead.NONE
                : new VisibleState.LastRead(readCount, latestReadTime, latestReadAddress);
        VisibleState.LastWrite lastWrite = VisibleState.LastWrite.NONE;
        if (lastWriteAddress >= 0) {
            long writeFirst = windowStart(lastWriteAddress);
            lastWrite = new VisibleState.LastWrite(writeCount, lastWriteTime, lastWriteAddress, writeFirst,
                    writeFirst == first ? window : window(writeFirst), undefinedRows(writeFirst), lastWrittenBits);
        } else if (writeCount > 0) {
            lastWrite = new VisibleState.LastWrite(writeCount, -1, -1, 0, List.of(), 0, 0);
        }
        return new VisibleState.MemoryState(enabled, lastAccess, lastAddress, first, window, undefinedRows(first),
                lastRead, lastWrite);
    }

    /** The first address of the content window placed around {@code address} (0 when it is -1). */
    private long windowStart(long address) {
        int shown = (int) Math.min(WINDOW_WORDS, words);
        long center = Math.max(0, address);
        return Math.max(0, Math.min(center - WINDOW_WORDS / 2, words - shown));
    }

    private List<Long> window(long first) {
        int shown = (int) Math.min(WINDOW_WORDS, words);
        List<Long> window = new ArrayList<>(shown);
        for (int offset = 0; offset < shown; offset++) {
            window.add(live.word(first + offset));
        }
        return window;
    }

    private long undefinedRows(long first) {
        int shown = (int) Math.min(WINDOW_WORDS, words);
        long undefinedRows = 0;
        for (int offset = 0; offset < shown; offset++) {
            if (undefinedBits.containsKey(first + offset)) {
                undefinedRows |= 1L << offset;
            }
        }
        return undefinedRows;
    }
}
