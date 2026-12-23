package cl.almejo.vsim.core.computer.gameboy;

import java.util.Arrays;
import java.util.Objects;

/**
 * The Game Boy's sound chip, one machine cycle at a time and headless: the registers FF10–FF26 with their read-back,
 * the wave RAM FF30–FF3F, four channels (two pulses with sweep on the first, the wave, the noise), the frame sequencer
 * the system's DIV drives, and the mix as a stream of {@link GameBoySoundFrame}s on simulated time. It knows no pins:
 * the part feeds it {@link #step()} per rising edge of the clock, {@link #divFell()} per falling edge of DIV's bit 4
 * (512 Hz) and the bus accesses. Facts are Pan Docs' (Audio Registers, Audio details); the code is our own.
 *
 * <p>A sample is made every {@code 1 048 576 ÷ 44 100} cycles (a fractional accumulator, so a second of cycles makes
 * exactly 44 100 samples), also while the chip is off (silence): the stream keeps simulated time. {@link #takeFrames()}
 * hands them over; what nobody takes is dropped beyond {@link #MAXIMUM_PENDING_FRAMES}.
 *
 * <p>Left out of this version (they are the obscure behaviours): the extra length clock on a trigger, the wave RAM
 * access while channel 3 plays (the CPU reads and writes it always), the zombie envelope, the DC filter of the chip.
 */
public final class GameBoySound {

    /** The sound rate the samples are made at. */
    public static final int SAMPLE_RATE = 44_100;
    /** How many samples each channel's scope keeps: about 11.6 ms. */
    public static final int SCOPE_LENGTH = 512;
    /** Machine cycles per second. */
    public static final int CYCLES_PER_SECOND = 1_048_576;
    /** The most samples held for whoever takes them (about 0.75 s); the rest are dropped. */
    public static final int MAXIMUM_PENDING_FRAMES = 1 << 15;

    public static final int FIRST_REGISTER = 0xFF10;
    public static final int NR50 = 0xFF24;
    public static final int NR51 = 0xFF25;
    public static final int NR52 = 0xFF26;
    public static final int WAVE_RAM = 0xFF30;
    public static final int WAVE_RAM_SIZE = 16;

    private static final int REGISTER_COUNT = NR52 - FIRST_REGISTER;
    private static final int CHANNEL_REGISTERS = 5;
    private static final int BYTE = 0xFF;
    private static final int POWER_BIT = 0x80;
    private static final int NR52_UNUSED = 0x70;
    private static final int FRAME_STEPS = 8;
    private static final int SWEEP_STEPS_MASK = 0b01000100;
    private static final int ENVELOPE_STEP = 7;
    private static final int LEFT_VOLUME_SHIFT = 4;
    private static final int VOLUME_MASK = 7;
    private static final int PERIOD_HIGH_REGISTER = 4;
    private static final int PERIOD_LOW_REGISTER = 3;
    private static final int PERIOD_HIGH_BITS = 0x07;
    /** What each register reads with (unused and write-only bits read 1); from memory, not in the Pan Docs pages. */
    private static final int[] READ_MASKS = {
        0x80, 0x3F, 0x00, 0xFF, 0xBF,
        0xFF, 0x3F, 0x00, 0xFF, 0xBF,
        0x7F, 0xFF, 0x9F, 0xFF, 0xBF,
        0xFF, 0xFF, 0x00, 0x00, 0xBF,
        0x00, 0x00};
    /** The registers that load a length timer (NRx1): they stay writable while the chip is off, as on the DMG. */
    private static final int[] LENGTH_REGISTERS = {0xFF11, 0xFF16, 0xFF1B, 0xFF20};
    private static final int PULSE_ONE = 0;
    private static final int WAVE = 2;
    private static final int NOISE = 3;
    private static final int NOISE_BASE = 0xFF1F;

    /**
     * Everything the chip keeps, to restore it («volver atrás») and to draw it. The arrays are never changed after
     * it is made. {@code registers} are the values as written (FF10 to FF25), {@code channelData} each channel's
     * own counters.
     */
    public record State(int[] registers, byte[] waveRam, boolean power, int frameStep, long fraction,
                        int[][] channelData, int channelFlags, int[] volumes, byte[] scopes, int scopeHead) {

        @Override
        public boolean equals(Object other) {
            return other instanceof State state && power == state.power && frameStep == state.frameStep
                    && fraction == state.fraction && scopeHead == state.scopeHead
                    && channelFlags == state.channelFlags && Arrays.equals(registers, state.registers)
                    && Arrays.equals(waveRam, state.waveRam) && Arrays.deepEquals(channelData, state.channelData)
                    && Arrays.equals(volumes, state.volumes) && Arrays.equals(scopes, state.scopes);
        }

        @Override
        public int hashCode() {
            return Objects.hash(power, frameStep, fraction, scopeHead, channelFlags, Arrays.hashCode(registers),
                    Arrays.hashCode(waveRam), Arrays.deepHashCode(channelData), Arrays.hashCode(volumes),
                    Arrays.hashCode(scopes));
        }

        /** The contents of the arrays, not their identities, so two equal states read the same. */
        @Override
        public String toString() {
            return "State[registers=" + Arrays.toString(registers) + ", waveRam=" + Arrays.toString(waveRam)
                    + ", power=" + power + ", frameStep=" + frameStep + ", fraction=" + fraction
                    + ", channelData=" + Arrays.deepToString(channelData) + ", channelFlags=" + channelFlags
                    + ", volumes=" + Arrays.toString(volumes) + ", scopes=" + Arrays.toString(scopes)
                    + ", scopeHead=" + scopeHead + "]";
        }

        /** The register at {@code address} as it was written, 0 beyond FF25. */
        public int register(int address) {
            int index = address - FIRST_REGISTER;
            return index >= 0 && index < registers.length ? registers[index] : 0;
        }

        /** The 11-bit period of {@code channel} (0, 1 or 2), as the registers hold it now. */
        public int periodOf(int channel) {
            int base = channel * CHANNEL_REGISTERS;
            return (registers[base + PERIOD_HIGH_REGISTER] & PERIOD_HIGH_BITS) << Byte.SIZE
                    | registers[base + PERIOD_LOW_REGISTER] & BYTE;
        }

        /** Whether {@code channel} (0 to 3) is on, as NR52's low bits say. */
        public boolean isOn(int channel) {
            return (channelFlags >> channel & 1) != 0;
        }

        /** The latest outputs of {@code channel}, oldest first: {@link #SCOPE_LENGTH} values of 0 to 15. */
        public byte[] scopeOf(int channel) {
            byte[] ordered = new byte[SCOPE_LENGTH];
            int start = channel * SCOPE_LENGTH;
            int firstPart = SCOPE_LENGTH - scopeHead;
            System.arraycopy(scopes, start + scopeHead, ordered, 0, firstPart);
            System.arraycopy(scopes, start, ordered, firstPart, scopeHead);
            return ordered;
        }

        /** The note of {@code channel} in hertz as its registers say (0 when it cannot sound: noise shift 14, 15). */
        public double hertz(int channel) {
            if (channel == NOISE) {
                return noiseHertz(register(NOISE_BASE + PERIOD_LOW_REGISTER));
            }
            double numerator = channel == WAVE ? WAVE_TONE_NUMERATOR : PULSE_TONE_NUMERATOR;
            return numerator / (SoundChannel.PERIOD_RANGE - periodOf(channel));
        }
    }

    private static final double PULSE_TONE_NUMERATOR = 131_072.0;
    private static final double WAVE_TONE_NUMERATOR = 65_536.0;
    private static final double NOISE_NUMERATOR = 262_144.0;
    private static final double HALF = 0.5;
    private static final int STOPPED_SHIFT = 14;
    private static final int NOISE_SHIFT_SHIFT = 4;
    private static final int NOISE_DIVIDER_MASK = 7;

    private static double noiseHertz(int polynomial) {
        int shift = polynomial >> NOISE_SHIFT_SHIFT;
        if (shift >= STOPPED_SHIFT) {
            return 0;
        }
        int divider = polynomial & NOISE_DIVIDER_MASK;
        return NOISE_NUMERATOR / ((divider == 0 ? HALF : divider) * (1 << shift));
    }

    private final int[] registers = new int[REGISTER_COUNT];
    private final byte[] waveRam = new byte[WAVE_RAM_SIZE];
    private final SoundChannel[] channels = {new PulseChannel(true), new PulseChannel(false),
        new WaveChannel(waveRam), new NoiseChannel()};
    private final byte[] scopes = new byte[GameBoySoundFrame.CHANNELS * SCOPE_LENGTH];
    private final int[] outputs = new int[GameBoySoundFrame.CHANNELS];
    private int[] frames = new int[SCOPE_LENGTH];
    private int frameCount;
    private boolean power;
    private int frameStep;
    private long fraction;
    private int scopeHead;

    /** Power on of the console: everything cleared and the chip off (the BIOS or the game turns it on). */
    public void reset() {
        Arrays.fill(registers, 0);
        Arrays.fill(waveRam, (byte) 0);
        Arrays.fill(scopes, (byte) 0);
        for (SoundChannel channel : channels) {
            channel.powerOff();
        }
        power = false;
        frameStep = 0;
        fraction = 0;
        scopeHead = 0;
        frameCount = 0;
    }

    /** The byte a read of {@code address} (FF10–FF3F) gives; FF27–FF2F read FF. */
    public int read(int address) {
        if (address >= WAVE_RAM) {
            return waveRam[address - WAVE_RAM] & BYTE;
        }
        if (address == NR52) {
            return (power ? POWER_BIT : 0) | NR52_UNUSED | channelFlags();
        }
        int index = address - FIRST_REGISTER;
        return index < REGISTER_COUNT ? (registers[index] | READ_MASKS[index]) & BYTE : BYTE;
    }

    /** A write of {@code value} to {@code address}: off, only NR52, the lengths and the wave RAM take it. */
    public void write(int address, int value) {
        int written = value & BYTE;
        if (address >= WAVE_RAM) {
            waveRam[address - WAVE_RAM] = (byte) written;
        } else if (address == NR52) {
            writePower((written & POWER_BIT) != 0);
        } else if (address >= FIRST_REGISTER && address < NR52) {
            writeRegister(address, written);
        }
    }

    private void writeRegister(int address, int value) {
        if (!power) {
            for (int lengthRegister : LENGTH_REGISTERS) {
                if (address == lengthRegister) {
                    channelAt(address).writeLength(value);
                }
            }
            return;
        }
        registers[address - FIRST_REGISTER] = value;
        if (address < NR50) {
            channelAt(address).write((address - FIRST_REGISTER) % CHANNEL_REGISTERS, value);
        }
    }

    private SoundChannel channelAt(int address) {
        return channels[Math.min((address - FIRST_REGISTER) / CHANNEL_REGISTERS, NOISE)];
    }

    private void writePower(boolean on) {
        if (on == power) {
            return;
        }
        power = on;
        frameStep = 0;
        if (!on) {
            Arrays.fill(registers, 0);
            for (SoundChannel channel : channels) {
                channel.powerOff();
            }
        }
    }

    private int channelFlags() {
        int flags = 0;
        for (int channel = 0; channel < channels.length; channel++) {
            flags |= channels[channel].isOn() ? 1 << channel : 0;
        }
        return flags;
    }

    /** One machine cycle: the channels count and, when a sample is due, one is made. */
    public void step() {
        if (power) {
            for (SoundChannel channel : channels) {
                channel.tick();
            }
        }
        fraction += SAMPLE_RATE;
        if (fraction >= CYCLES_PER_SECOND) {
            fraction -= CYCLES_PER_SECOND;
            makeSample();
        }
    }

    private void makeSample() {
        int routing = 0;
        for (int channel = 0; channel < channels.length; channel++) {
            outputs[channel] = channels[channel].output();
            scopes[channel * SCOPE_LENGTH + scopeHead] = (byte) outputs[channel];
            routing |= channels[channel].dacOn() ? 0x11 << channel : 0;
        }
        scopeHead = (scopeHead + 1) % SCOPE_LENGTH;
        int panning = registers[NR51 - FIRST_REGISTER];
        int volumes = registers[NR50 - FIRST_REGISTER];
        addFrame(GameBoySoundFrame.pack(outputs, power ? panning & routing : 0,
                volumes >> LEFT_VOLUME_SHIFT & VOLUME_MASK, volumes & VOLUME_MASK));
    }

    private void addFrame(int frame) {
        if (frameCount >= MAXIMUM_PENDING_FRAMES) {
            return;
        }
        if (frameCount == frames.length) {
            frames = Arrays.copyOf(frames, Math.min(frames.length * 2, MAXIMUM_PENDING_FRAMES));
        }
        frames[frameCount++] = frame;
    }

    /** DIV's bit 4 went from 1 to 0: one tick of the 512 Hz frame sequencer (length, sweep and envelope clocks). */
    public void divFell() {
        if (!power) {
            return;
        }
        int step = frameStep;
        frameStep = step + 1 & FRAME_STEPS - 1;
        if ((step & 1) == 0) {
            for (SoundChannel channel : channels) {
                channel.clockLength();
            }
        }
        if ((SWEEP_STEPS_MASK >> step & 1) != 0) {
            channels[PULSE_ONE].clockSweep();
            writePeriodBack();
        }
        if (step == ENVELOPE_STEP) {
            for (SoundChannel channel : channels) {
                channel.clockEnvelope();
            }
        }
    }

    /** The sweep moved channel 1's period: NR13 and NR14's high bits read it. */
    private void writePeriodBack() {
        int period = channels[PULSE_ONE].period();
        registers[PERIOD_LOW_REGISTER] = period & SoundChannel.PERIOD_LOW_MASK;
        registers[PERIOD_HIGH_REGISTER] = registers[PERIOD_HIGH_REGISTER] & ~PERIOD_HIGH_BITS
                | period >> Byte.SIZE & PERIOD_HIGH_BITS;
    }

    /** The samples made since the last call, in order; none are kept. */
    public int[] takeFrames() {
        int[] taken = Arrays.copyOf(frames, frameCount);
        frameCount = 0;
        return taken;
    }

    /** Drops the samples not taken (a rewind, or a walk nobody listens to). */
    public void discardFrames() {
        frameCount = 0;
    }

    /** The digital output (0–15) of {@code channel} now (0 to 3: pulse 1, pulse 2, wave, noise). */
    public int channelOutput(int channel) {
        return channels[channel].output();
    }

    /** The envelope's volume of a pulse or the noise, or the wave's level code (0 mute, 1 full, 2 half, 3 quarter). */
    public int channelVolume(int channel) {
        return channels[channel].volume();
    }

    public boolean isChannelOn(int channel) {
        return channels[channel].isOn();
    }

    /** Whether the chip is on (NR52 bit 7). */
    public boolean isPowered() {
        return power;
    }

    /** The chip as it is now, for the face and for «volver atrás». */
    public State state() {
        int[][] channelData = new int[channels.length][];
        int[] volumes = new int[channels.length];
        for (int channel = 0; channel < channels.length; channel++) {
            channelData[channel] = channels[channel].save();
            volumes[channel] = channels[channel].volume();
        }
        return new State(registers.clone(), waveRam.clone(), power, frameStep, fraction, channelData,
                channelFlags(), volumes, scopes.clone(), scopeHead);
    }

    /** Puts back a state this chip gave; the samples not taken are dropped. */
    public void restore(State state) {
        System.arraycopy(state.registers(), 0, registers, 0, registers.length);
        System.arraycopy(state.waveRam(), 0, waveRam, 0, waveRam.length);
        System.arraycopy(state.scopes(), 0, scopes, 0, scopes.length);
        for (int channel = 0; channel < channels.length; channel++) {
            channels[channel].restore(state.channelData()[channel]);
        }
        power = state.power();
        frameStep = state.frameStep();
        fraction = state.fraction();
        scopeHead = state.scopeHead();
        frameCount = 0;
    }

    /** Whether the sound part answers {@code address}: FF10–FF3F (the sound row of the map). */
    public static boolean answers(int address) {
        return GameBoyMap.isSound(address);
    }
}
