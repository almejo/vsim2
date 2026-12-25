package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundFrame;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.ArrayList;
import java.util.List;

/**
 * The «Sonido Game Boy» part: the sound chip (FF10–FF3F) on the same bus as the core, with the system's DIV as its
 * frame sequencer's clock (see {@link GameBoySoundBehavior}). It lives in «Computadoras ▸ Game Boy». The bus is on
 * the left edge; the clock, reset and DIV are at the bottom.
 *
 * <p>Its parameters are the listening controls: whether the whole part and each channel sound and how loud (0–100 %).
 * They are hidden (the part's own rows in «Propiedades» and its face edit them) and display only: the behaviour never
 * reads them, only what the computer plays is scaled, so changing one restarts nothing.
 */
public final class GameBoySoundTypes {

    /** «Toda la pieza» silenced: the part plays nothing. */
    public static final String MUTED = "muted";
    /** The part's general volume, 0–100 %. */
    public static final String VOLUME = "volume";
    /**
     * «Sonido continuo», on unless turned off: the part's sound is stretched to the steady speed the simulation keeps,
     * without gaps (decided by the user 2026-12-23: off, at «Máxima» a free machine ran past real speed and stumbled).
     */
    public static final String CONTINUOUS = "continuous";
    /** The channels' parameters are this plus the channel's number, 1 to 4, then {@link #MUTED_SUFFIX}. */
    public static final String CHANNEL_PREFIX = "channel";
    public static final String MUTED_SUFFIX = "-muted";
    public static final String VOLUME_SUFFIX = "-volume";
    public static final int MAXIMUM_VOLUME = 100;

    /** The size of the part, in grid units. */
    public static final int WIDTH = 50;
    public static final int HEIGHT = 32;

    private static final int CLOCK_COLUMN = 17;
    private static final int RESET_COLUMN = 29;
    private static final int DIVIDER_COLUMN = 37;

    private GameBoySoundTypes() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(new ComponentType(StandardComponentTypes.GAME_BOY_SOUND, ComponentCategory.COMPUTERS,
                new GridSize(WIDTH, HEIGHT), pins(), listeningParameters(), values -> new GameBoySoundBehavior())
                .inSubcategory(ComponentSubcategory.GAME_BOY));
    }

    /** The name of the parameter that silences {@code channel} (0 to 3). */
    public static String channelMuted(int channel) {
        return CHANNEL_PREFIX + (channel + 1) + MUTED_SUFFIX;
    }

    /** The name of the parameter holding {@code channel}'s volume (0 to 3), 0–100. */
    public static String channelVolume(int channel) {
        return CHANNEL_PREFIX + (channel + 1) + VOLUME_SUFFIX;
    }

    /** The listening controls, for every part with the sound chip inside: hidden and display only. */
    static List<ParameterSpec> listeningParameters() {
        List<ParameterSpec> specs = new ArrayList<>();
        specs.add(listening(ParameterSpec.bool(MUTED, false)));
        specs.add(listening(ParameterSpec.integer(VOLUME, MAXIMUM_VOLUME, 0, MAXIMUM_VOLUME)));
        specs.add(listening(ParameterSpec.bool(CONTINUOUS, true)));
        for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
            specs.add(listening(ParameterSpec.bool(channelMuted(channel), false)));
            specs.add(listening(ParameterSpec.integer(channelVolume(channel), MAXIMUM_VOLUME, 0, MAXIMUM_VOLUME)));
        }
        return List.copyOf(specs);
    }

    private static ParameterSpec listening(ParameterSpec spec) {
        return spec.asHidden().asDisplayOnly();
    }

    /** The pins, in the order {@link GameBoySoundBehavior} numbers them (CLK first, DIV last). */
    private static List<PinSpec> pins() {
        List<PinSpec> pins = new ArrayList<>(GameBoySystemTypes.busPins(HEIGHT, CLOCK_COLUMN, RESET_COLUMN));
        pins.add(PinSpec.input(GameBoySystemTypes.PIN_DIV, DIVIDER_COLUMN, HEIGHT));
        return pins;
    }
}
