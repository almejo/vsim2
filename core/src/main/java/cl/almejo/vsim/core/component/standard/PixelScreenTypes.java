package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterProblem;
import cl.almejo.vsim.core.component.ParameterProfile;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.pixels.OwnPalette;
import cl.almejo.vsim.core.pixels.Palette;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.core.value.Value;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The «Pantalla de píxeles»: a screen any circuit can draw on, up to 640 × 480 and 65 536 colours (spec §3). See
 * {@link PixelScreenBehavior} for how it is written and {@link PixelScreenPinout} for its pins.
 *
 * <p>Some values do not go together: {@link #check} refuses them with a reason, for the inspector, for the AI and for a
 * file edited by hand alike. «Grises» goes with every number of bits, so changing one value at a time can always get
 * from a screen to any other.
 */
public final class PixelScreenTypes {

    /** «Perfil». */
    public static final String PROFILE = "profile";
    /** «Ancho», in pixels: not the width of a bus, although the parameter has the same name. */
    public static final String WIDTH = "width";
    /** «Alto», in pixels. */
    public static final String HEIGHT = "height";
    /** «Bits por píxel». */
    public static final String BITS = "bits";
    /** «Píxeles por escritura»; it counts only «en orden». */
    public static final String PIXELS_PER_WRITE = "pixels-per-write";
    /** «Entrada»: {@link #SEQUENCE} or {@link #COORDINATES}. */
    public static final String INPUT = "input";
    /** «Paleta»: one of {@link #PALETTES}; with 16 bits it does not count. */
    public static final String PALETTE = "palette";
    /** The colours of «Paleta propia», an {@link OwnPalette}. */
    public static final String OWN_PALETTE = "own-palette";
    /**
     * «Tamaño en la hoja», stored as the pixels in a grid unit: 8 is «Chica» and 1 «Muy grande». It sets the part's
     * size, so it is not display-only.
     */
    public static final String SCALE = "scale";
    /** «Mostrar el cursor». */
    public static final String SHOW_CURSOR = "show-cursor";

    /** «En orden». */
    public static final String SEQUENCE = "sequence";
    /** «Por coordenadas». */
    public static final String COORDINATES = "coordinates";

    /** With 1 bit, «Negro y blanco»; with 2, 4 or 8, «Grises». */
    public static final String PALETTE_GREYS = "greys";
    /** With 1 bit, «Verde»; with 2, «Verde clásico». */
    public static final String PALETTE_GREENS = "greens";
    /** With 4 bits, «16 colores»; with 8, «256 colores». */
    public static final String PALETTE_COLORS = "colors";
    /** «Paleta propia», with 1, 2 or 4 bits. */
    public static final String PALETTE_OWN = "own";
    public static final List<String> PALETTES = List.of(PALETTE_GREYS, PALETTE_GREENS, PALETTE_COLORS, PALETTE_OWN);

    public static final String PROFILE_STARTER = "starter";
    public static final String PROFILE_CHIP_8 = "chip-8";
    public static final String PROFILE_GAME_BOY = "game-boy";
    public static final String PROFILE_SIXTEEN_COLORS = "16-colors";
    public static final String PROFILE_256_COLORS = "256-colors";
    public static final String PROFILE_DIRECT_COLOR = "direct-color";
    public static final List<String> PROFILES = List.of(PROFILE_STARTER, PROFILE_CHIP_8, PROFILE_GAME_BOY,
            PROFILE_SIXTEEN_COLORS, PROFILE_256_COLORS, PROFILE_DIRECT_COLOR);

    /** Refusal of {@link #WIDTH}; arguments: the width, the pixels per write, the nearest widths that work. */
    public static final String WIDTH_NOT_MULTIPLE = "pixelScreen.widthNotMultiple";
    /** Refusal of {@link #PIXELS_PER_WRITE}; arguments: the bits, the pixels, and the most pixels that fit. */
    public static final String WRITE_TOO_WIDE = "pixelScreen.writeTooWide";
    /** Refusal of {@link #PALETTE_GREENS}; argument: the bits. */
    public static final String GREENS_NEED_FEW_BITS = "pixelScreen.greensNeedFewBits";
    /** Refusal of {@link #PALETTE_COLORS}; argument: the bits. */
    public static final String COLORS_NEED_MANY_BITS = "pixelScreen.colorsNeedManyBits";
    /** Refusal of {@link #PALETTE_OWN}; argument: the bits. */
    public static final String OWN_PALETTE_NEEDS_FEW_BITS = "pixelScreen.ownPaletteNeedsFewBits";
    /** Why each palette is refused; «Grises» goes with every number of bits. */
    private static final Map<String, String> PALETTE_REFUSALS = Map.of(PALETTE_GREENS, GREENS_NEED_FEW_BITS,
            PALETTE_COLORS, COLORS_NEED_MANY_BITS, PALETTE_OWN, OWN_PALETTE_NEEDS_FEW_BITS);
    /** Every bundle key of a refusal. */
    public static final List<String> MESSAGE_KEYS = List.of(WIDTH_NOT_MULTIPLE, WRITE_TOO_WIDE, GREENS_NEED_FEW_BITS,
            COLORS_NEED_MANY_BITS, OWN_PALETTE_NEEDS_FEW_BITS);

    public static final int MINIMUM_SIDE = 8;
    public static final int MAXIMUM_WIDTH = 640;
    public static final int MAXIMUM_HEIGHT = 480;
    private static final int DEFAULT_SIDE = 32;

    private static final String GROUP_PIECE = "piece";
    private static final String GROUP_SCREEN = "screen";
    private static final String GROUP_DATA = "data";
    private static final String GROUP_APPEARANCE = "appearance";

    private static final List<ParameterSpec> PARAMETERS = List.of(
            ParameterSpec.choice(PROFILE, PROFILE_STARTER, PROFILES).asDisplayOnly().inGroup(GROUP_PIECE),
            ParameterSpec.integer(WIDTH, DEFAULT_SIDE, MINIMUM_SIDE, MAXIMUM_WIDTH).inGroup(GROUP_SCREEN),
            ParameterSpec.integer(HEIGHT, DEFAULT_SIDE, MINIMUM_SIDE, MAXIMUM_HEIGHT).inGroup(GROUP_SCREEN),
            ParameterSpec.choice(BITS, "1", PixelFormat.BITS.stream().map(String::valueOf).toList())
                    .inGroup(GROUP_SCREEN),
            ParameterSpec.choice(INPUT, SEQUENCE, List.of(SEQUENCE, COORDINATES)).inGroup(GROUP_DATA),
            ParameterSpec.choice(PIXELS_PER_WRITE, "1", List.of("1", "2", "4", "8")).visibleWhen(INPUT, SEQUENCE)
                    .inGroup(GROUP_DATA),
            StandardParameters.EDGE.inGroup(GROUP_DATA),
            ParameterSpec.choice(SCALE, "2", List.of("8", "4", "2", "1")).inGroup(GROUP_APPEARANCE),
            ParameterSpec.bool(SHOW_CURSOR, false).asDisplayOnly().inGroup(GROUP_APPEARANCE),
            // last: the swatches of the own palette (a row of the inspector) come right under it
            ParameterSpec.choice(PALETTE, PALETTE_GREYS, PALETTES).asDisplayOnly().inGroup(GROUP_APPEARANCE),
            ParameterSpec.text(OWN_PALETTE, OwnPalette.DEFAULT, OwnPalette::normalize).asDisplayOnly().asHidden()
                    .inGroup(GROUP_APPEARANCE));

    private PixelScreenTypes() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(ComponentType.parameterized(StandardComponentTypes.PIXEL_SCREEN,
                ComponentCategory.INPUT_OUTPUT, PARAMETERS, PixelScreenTypes::shape, PixelScreenTypes::check,
                PixelScreenBehavior::new).withProfiles(PROFILE, profiles()));
    }

    /**
     * The palettes that go with {@code bits}, the one to use when nothing else is said first. With 16 bits the number
     * is the colour and none counts: «Grises» stands for it, and any other is let be.
     */
    public static List<String> palettesFor(int bits) {
        return switch (bits) {
            case 1 -> List.of(PALETTE_GREYS, PALETTE_GREENS, PALETTE_OWN);
            case 2 -> List.of(PALETTE_GREENS, PALETTE_GREYS, PALETTE_OWN);
            case 4 -> List.of(PALETTE_COLORS, PALETTE_GREYS, PALETTE_OWN);
            case 8 -> List.of(PALETTE_COLORS, PALETTE_GREYS);
            default -> List.of(PALETTE_GREYS);
        };
    }

    /** The bits per pixel {@code palette} goes with, from fewer to more. */
    public static List<Integer> bitsFor(String palette) {
        return PixelFormat.BITS.stream().filter(bits -> palettesFor(bits).contains(palette)).toList();
    }

    /** «Bits por píxel» in the resolved {@code parameters}. */
    public static int bits(Map<String, Object> parameters) {
        return number(parameters, BITS);
    }

    /** The pixels one write changes with the resolved {@code parameters}: always one «por coordenadas». */
    public static int pixelsPerWrite(Map<String, Object> parameters) {
        return isByCoordinates(parameters) ? 1 : number(parameters, PIXELS_PER_WRITE);
    }

    /** The pixels in a grid unit with the resolved {@code parameters}: the number behind «Tamaño en la hoja». */
    public static int pixelsPerUnit(Map<String, Object> parameters) {
        return number(parameters, SCALE);
    }

    private static boolean isByCoordinates(Map<String, Object> parameters) {
        return COORDINATES.equals(parameters.get(INPUT));
    }

    /** The colour of each number with the resolved {@code parameters}. */
    public static PixelFormat format(Map<String, Object> parameters) {
        int bits = bits(parameters);
        Palette palette = bits == PixelFormat.DIRECT_BITS ? Palette.DIRECT
                : switch (String.valueOf(parameters.get(PALETTE))) {
                    case PALETTE_GREENS -> Palette.greens(bits);
                    case PALETTE_COLORS -> Palette.colors(bits);
                    case PALETTE_OWN -> Palette.own(bits, String.valueOf(parameters.get(OWN_PALETTE)));
                    default -> Palette.greys(bits);
                };
        return new PixelFormat(bits, palette);
    }

    /** How a screen with the resolved {@code parameters} is written. */
    static PixelScreenSettings settings(Map<String, Object> parameters) {
        return new PixelScreenSettings((Integer) parameters.get(WIDTH), (Integer) parameters.get(HEIGHT),
                bits(parameters), pixelsPerWrite(parameters), isByCoordinates(parameters));
    }

    private static ComponentShape shape(Map<String, Object> parameters) {
        return PixelScreenPinout.shape(settings(parameters), pixelsPerUnit(parameters));
    }

    /** The value of a choice among numbers. */
    private static int number(Map<String, Object> parameters, String name) {
        return Integer.parseInt(String.valueOf(parameters.get(name)));
    }

    /**
     * What does not go together in {@code raw}. A value that cannot be read on its own is not judged here: its
     * parameter refuses it.
     */
    private static Optional<ParameterProblem> check(Map<String, Object> raw) {
        Map<String, Object> values = raw == null ? Map.of() : raw;
        Optional<Integer> bits = read(values, BITS).map(Integer::valueOf);
        return bits.flatMap(number -> checkWrite(values, number))
                .or(() -> checkWidth(values))
                .or(() -> bits.flatMap(number -> checkPalette(values, number)));
    }

    private static Optional<ParameterProblem> checkWrite(Map<String, Object> values, int bits) {
        int mostPixels = Value.MAXIMUM_WIDTH / bits;
        return pixelsInOrder(values).filter(pixels -> pixels > mostPixels)
                .map(pixels -> new ParameterProblem(PIXELS_PER_WRITE, WRITE_TOO_WIDE,
                        List.of(bits, pixels, mostPixels)));
    }

    private static Optional<ParameterProblem> checkWidth(Map<String, Object> values) {
        Optional<Integer> width = read(values, WIDTH).map(Integer::valueOf);
        Optional<Integer> pixels = pixelsInOrder(values);
        if (width.isEmpty() || pixels.isEmpty() || width.get() % pixels.get() == 0) {
            return Optional.empty();
        }
        // both are widths a screen can have: its least and its most are multiples of every number of pixels
        int below = width.get() - width.get() % pixels.get();
        return Optional.of(new ParameterProblem(WIDTH, WIDTH_NOT_MULTIPLE,
                List.of(width.get(), pixels.get(), below, below + pixels.get())));
    }

    private static Optional<ParameterProblem> checkPalette(Map<String, Object> values, int bits) {
        String palette = read(values, PALETTE).orElse(PALETTE_GREYS);
        if (bits == PixelFormat.DIRECT_BITS || palettesFor(bits).contains(palette)) {
            return Optional.empty();
        }
        return Optional.of(new ParameterProblem(PALETTE, PALETTE_REFUSALS.get(palette), List.of(bits)));
    }

    /** «Píxeles por escritura», empty «por coordenadas», where it does not count. */
    private static Optional<Integer> pixelsInOrder(Map<String, Object> values) {
        return read(values, INPUT).filter(SEQUENCE::equals).flatMap(input -> read(values, PIXELS_PER_WRITE))
                .map(Integer::valueOf);
    }

    /** The value of {@code name} as text, its default when it is missing, empty when it cannot be read. */
    private static Optional<String> read(Map<String, Object> values, String name) {
        ParameterSpec parameter = PARAMETERS.stream().filter(candidate -> candidate.name().equals(name)).findFirst()
                .orElseThrow();
        return parameter.normalizeIfValid(values.get(name)).map(String::valueOf);
    }

    /** The table of spec §3.3. The way in, the edge and the cursor are in none: they are the user's. */
    private static List<ParameterProfile> profiles() {
        return List.of(profile(PROFILE_STARTER, 32, 32, "1", "1", PALETTE_GREYS, "2"),
                profile(PROFILE_CHIP_8, 64, 32, "1", "8", PALETTE_GREYS, "2"),
                profile(PROFILE_GAME_BOY, 160, 144, "2", "8", PALETTE_GREENS, "4"),
                profile(PROFILE_SIXTEEN_COLORS, 160, 200, "4", "8", PALETTE_COLORS, "4"),
                profile(PROFILE_256_COLORS, 320, 200, "8", "8", PALETTE_COLORS, "4"),
                profile(PROFILE_DIRECT_COLOR, 320, 240, "16", "4", PALETTE_GREYS, "4"));
    }

    private static ParameterProfile profile(String name, int width, int height, String bits, String pixelsPerWrite,
                                            String palette, String scale) {
        return new ParameterProfile(name, Map.of(WIDTH, width, HEIGHT, height, BITS, bits,
                PIXELS_PER_WRITE, pixelsPerWrite, PALETTE, palette, SCALE, scale));
    }
}
