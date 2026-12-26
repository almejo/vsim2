package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundFrame;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/** The words the «Sonido Game Boy» says on its face, in «Propiedades» and in the Problemas list. */
public final class GameBoySoundTexts {

    /** The start of the Problemas list's sentences, one per cause. */
    private static final String PROBLEM_PREFIX = "gameBoySound.problem.";
    private static final String KEY = "gameBoySound.";

    /** The registers the table lists, in address order: the unused FF15 and FF1F are not there. */
    public static final int[] REGISTERS = {0xFF10, 0xFF11, 0xFF12, 0xFF13, 0xFF14, 0xFF16, 0xFF17, 0xFF18, 0xFF19,
        0xFF1A, 0xFF1B, 0xFF1C, 0xFF1D, 0xFF1E, 0xFF20, 0xFF21, 0xFF22, 0xFF23, 0xFF24, 0xFF25, 0xFF26};

    /** What a channel's volume line says for the wave's level codes 0 to 3 (mute, full, half, quarter). */
    private static final int[] WAVE_PERCENTS = {0, 100, 50, 25};
    private static final int NOISE = 3;
    private static final int WAVE = 2;
    private static final int NOISE_SHORT_BIT = 0x08;
    private static final int SHORT_BITS = 7;
    private static final int LONG_BITS = 15;
    private static final int BYTE_DIGITS = 2;
    private static final int ADDRESS_DIGITS = 4;
    private static final int FRAME_STEPS = 8;
    private static final String DASH = "–";
    private static final String NONE = "·";
    private static final String LIST_SEPARATOR = ", ";

    private GameBoySoundTexts() {
    }

    /**
     * The switch's line for a part with {@code listening}: what {@link #continuous(boolean)} says, or that a silent
     * part leaves it without effect.
     */
    public static String continuous(Listening listening) {
        return listening.silent() ? Messages.text("gameBoySound.face.continuousSilent")
                : continuous(listening.continuous());
    }

    /**
     * The first line of the «Sonido continuo» row: off; on and set aside by a speed picked by hand; on and still
     * finding the speed; or on and the share of real speed it sounds at.
     */
    public static String continuous(boolean on) {
        if (!on) {
            return Messages.text("gameBoySound.face.continuousOff");
        }
        SteadySoundShown.Shown shown = SteadySoundShown.shown();
        if (shown.setAside()) {
            return Messages.text("gameBoySound.face.continuousSetAside");
        }
        if (shown.share().isEmpty()) {
            return Messages.text("gameBoySound.face.continuousFinding");
        }
        return Messages.format("gameBoySound.face.continuousShare", shown.share().getAsDouble());
    }

    /** The second line, for a few seconds after the share went down: the share it came from. */
    public static Optional<String> continuousDrop() {
        OptionalDouble from = SteadySoundShown.recentDrop();
        return from.isPresent()
                ? Optional.of(Messages.format("gameBoySound.face.continuousDropped", from.getAsDouble()))
                : Optional.empty();
    }

    /** The channel's title: «1 pulso + barrido», «2 pulso», «3 onda», «4 ruido». */
    public static String channelName(int channel) {
        return Messages.text(KEY + "channel." + channel);
    }

    /** The note: «512 Hz» for a pulse or the wave that sounds, the noise's bits, a dash for a channel that is off. */
    public static String note(GameBoySound.State state, int channel) {
        if (channel == NOISE) {
            boolean shortMode = (state.register(0xFF22) & NOISE_SHORT_BIT) != 0;
            return Messages.format(KEY + "noiseBits", String.valueOf(shortMode ? SHORT_BITS : LONG_BITS));
        }
        return state.isOn(channel) ? Messages.format(KEY + "hertz", String.valueOf(Math.round(state.hertz(channel))))
                : DASH;
    }

    /** The volume: «vol 12» for the envelope of a pulse or the noise, «100 %» for the wave's level. */
    public static String level(GameBoySound.State state, int channel) {
        int volume = state.volumes()[channel];
        return channel == WAVE ? Messages.format(KEY + "wavePercent", String.valueOf(WAVE_PERCENTS[volume]))
                : Messages.format(KEY + "volume", String.valueOf(volume));
    }

    /** Where the channel goes: «L R», «L ·», «· R» or «· ·». */
    public static String routing(GameBoySound.State state, int channel) {
        int panning = state.register(GameBoySound.NR51);
        String left = (panning >> GameBoySoundFrame.CHANNELS + channel & 1) != 0 ? "L" : NONE;
        String right = (panning >> channel & 1) != 0 ? "R" : NONE;
        return left + " " + right;
    }

    /** «encendido» or «apagado». */
    public static String power(GameBoySound.State state) {
        return Messages.text(state.power() ? KEY + "face.on" : KEY + "face.off");
    }

    /** «paso 5 de 8»: the frame sequencer. */
    public static String step(GameBoySound.State state) {
        return Messages.format(KEY + "face.step", String.valueOf(state.frameStep() + 1), String.valueOf(FRAME_STEPS));
    }

    /** The line of a channel on the face: its note, volume and routing. */
    public static String channelLine(GameBoySound.State state, int channel) {
        return note(state, channel) + PartPanels.NOTES_SEPARATOR + level(state, channel) + PartPanels.NOTES_SEPARATOR
                + routing(state, channel);
    }

    /** The notes about inputs the part cannot read, or empty when all is well. */
    public static List<String> notes(GameBoySoundState shown) {
        List<String> notes = new ArrayList<>();
        if (shown.clockUndefined()) {
            notes.add(Messages.text(KEY + "face.clockUndefined"));
        }
        if (shown.resetUndefined()) {
            notes.add(Messages.text(KEY + "face.resetUndefined"));
        }
        if (shown.dividerUndefined()) {
            notes.add(Messages.text(KEY + "face.dividerUndefined"));
        }
        if (shown.accessUndefined()) {
            notes.add(Messages.text(KEY + "face.accessUndefined"));
        }
        return notes;
    }

    /** The technical name of the register at {@code address}: «NR10» … «NR52». */
    public static String registerName(int address) {
        return switch (address) {
            case 0xFF10, 0xFF11, 0xFF12, 0xFF13, 0xFF14 -> "NR1" + (address - 0xFF10);
            case 0xFF16, 0xFF17, 0xFF18, 0xFF19 -> "NR2" + (address - 0xFF15);
            case 0xFF1A, 0xFF1B, 0xFF1C, 0xFF1D, 0xFF1E -> "NR3" + (address - 0xFF1A);
            case 0xFF20, 0xFF21, 0xFF22, 0xFF23 -> "NR4" + (address - 0xFF1F);
            case GameBoySound.NR50 -> "NR50";
            case GameBoySound.NR51 -> "NR51";
            default -> "NR52";
        };
    }

    /** {@code value} as two hexadecimal digits, capitals. */
    public static String byteText(int value) {
        return GameBoyCoreTexts.hex(value, BYTE_DIGITS);
    }

    /** The address as four hexadecimal digits. */
    public static String addressText(int address) {
        return GameBoyCoreTexts.hex(address, ADDRESS_DIGITS);
    }

    /** What the register at {@code address} says now, as it was written, for the table of «Propiedades». */
    public static String meaning(int address, GameBoySound.State state) {
        int value = state.register(address);
        return switch (address) {
            case 0xFF10 -> Messages.format(KEY + "meaning.sweep", String.valueOf(value >> 4 & 7),
                    Messages.text((value & 8) != 0 ? KEY + "meaning.subtract" : KEY + "meaning.add"),
                    String.valueOf(value & 7));
            case 0xFF11, 0xFF16 -> Messages.format(KEY + "meaning.duty", dutyText(value >> 6));
            case 0xFF12, 0xFF17, 0xFF21 -> envelope(value);
            case 0xFF13, 0xFF18, 0xFF1D -> Messages.text(KEY + "meaning.periodLow");
            case 0xFF14, 0xFF19, 0xFF1E -> Messages.format(KEY + "meaning.period", String.valueOf(value & 7),
                    onOff((value & 0x40) != 0));
            case 0xFF1A -> Messages.format(KEY + "meaning.dac", onOff((value & 0x80) != 0));
            case 0xFF1B, 0xFF20 -> Messages.text(KEY + "meaning.length");
            case 0xFF1C -> Messages.format(KEY + "meaning.level", String.valueOf(WAVE_PERCENTS[value >> 5 & 3]));
            case 0xFF22 -> Messages.format(KEY + "meaning.polynomial", String.valueOf(value >> 4),
                    String.valueOf((value & NOISE_SHORT_BIT) != 0 ? SHORT_BITS : LONG_BITS),
                    String.valueOf(value & 7));
            case 0xFF23 -> Messages.format(KEY + "meaning.control", onOff((value & 0x40) != 0));
            case GameBoySound.NR50 -> Messages.format(KEY + "meaning.master", String.valueOf((value >> 4 & 7) + 1),
                    String.valueOf((value & 7) + 1));
            case GameBoySound.NR51 -> Messages.format(KEY + "meaning.panning", channels(value >> 4),
                    channels(value));
            default -> Messages.format(KEY + "meaning.power", onOff(state.power()), channels(state.channelFlags()));
        };
    }

    private static String envelope(int value) {
        return Messages.format(KEY + "meaning.envelope", String.valueOf(value >> 4),
                Messages.text((value & 8) != 0 ? KEY + "meaning.rises" : KEY + "meaning.falls"),
                String.valueOf(value & 7));
    }

    private static String dutyText(int duty) {
        return switch (duty) {
            case 0 -> "12,5";
            case 1 -> "25";
            case 2 -> "50";
            default -> "75";
        };
    }

    private static String onOff(boolean on) {
        return Messages.text(on ? KEY + "meaning.yes" : KEY + "meaning.no");
    }

    /** The numbers of the channels whose bit is set in {@code bits} (bit 0 is channel 1), or «ninguno». */
    private static String channels(int bits) {
        List<String> numbers = new ArrayList<>();
        for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
            if ((bits >> channel & 1) != 0) {
                numbers.add(String.valueOf(channel + 1));
            }
        }
        return numbers.isEmpty() ? Messages.text(KEY + "meaning.nobody") : String.join(LIST_SEPARATOR, numbers);
    }

    /** The Problemas list's sentence for {@code problem} on the part called {@code name}. */
    public static String sentence(GameBoySoundProblem problem, String name) {
        return Messages.format(PROBLEM_PREFIX + problem.cause().name(), name);
    }
}
