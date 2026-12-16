package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.NoteColor;
import cl.almejo.vsim.core.document.NoteStyle;
import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.machine.StateColor;
import cl.almejo.vsim.ui.theme.ReadableColors;

import java.awt.Color;
import java.util.List;
import java.util.Optional;

/**
 * Colors of the circuit drawing, independent of the Swing theme. M4-D adds the other schemes; painters read the
 * scheme they are given on every paint and never cache colors. {@code pad} is the colour of the pin marks (the dot
 * of a 1-bit pin, the square of a bus pin); leads, outlines, wire junctions and open-pin rings stay
 * {@code componentStroke}. {@code memoryRead} and {@code memoryWrite} colour the activity of a RAM or ROM (its light,
 * the row of the content window and the badge) for a read and for a write.
 */
public record ColorScheme(Color background, Color grid, Color gridLine, Color wireZero, Color wireOne, Color wireHighImpedance,
                          Color wireConflict, Color wireUnknown, Color componentStroke, Color componentFill,
                          Color componentShade, Color shadow, Color text, Color selection, Color preview,
                          Color displayBackground, Color segmentOn, Color segmentOff,
                          Color diagramBackground, Color diagramGrid, Color diagramTrace, Color pad,
                          Color memoryRead, Color memoryWrite) {

    /** The activity colours of a scheme that gives none: a blue for a read, an orange for a write (on a light fill). */
    private static final Color DEFAULT_MEMORY_READ = new Color(0x1E88E5);
    private static final Color DEFAULT_MEMORY_WRITE = new Color(0xF57C00);
    private static final Color NOW_ON_DARK = new Color(0xD96666);
    private static final Color NOW_ON_LIGHT = new Color(0xA83232);
    private static final List<Color> OFF_GREYS = List.of(new Color(0x9AA1AB), new Color(0x6B7280),
            new Color(0xC4C9D1), new Color(0x4B5563));
    /**
     * The contrast a grey of {@link #OFF_GREYS} needs against the diagram background: above the 3 of WCAG 2.1's
     * non-text contrast (graphics), with a margin. The spec of the drag does not give it: a choice of this code.
     */
    private static final double OFF_CONTRAST = 3.5;

    /**
     * A scheme whose pins are drawn like its outlines ({@code pad = componentStroke}) and whose memory activity has
     * the default blue and orange: used by tests and by schemes that name only the older colours.
     */
    public ColorScheme(Color background, Color grid, Color gridLine, Color wireZero, Color wireOne,
                       Color wireHighImpedance, Color wireConflict, Color wireUnknown, Color componentStroke,
                       Color componentFill, Color componentShade, Color shadow, Color text, Color selection,
                       Color preview, Color displayBackground, Color segmentOn, Color segmentOff,
                       Color diagramBackground, Color diagramGrid, Color diagramTrace) {
        this(background, grid, gridLine, wireZero, wireOne, wireHighImpedance, wireConflict, wireUnknown,
                componentStroke, componentFill, componentShade, shadow, text, selection, preview, displayBackground,
                segmentOn, segmentOff, diagramBackground, diagramGrid, diagramTrace, componentStroke,
                DEFAULT_MEMORY_READ, DEFAULT_MEMORY_WRITE);
    }

    /** A scheme whose pins are drawn like its outlines ({@code pad = componentStroke}): every scheme but «Placa». */
    public ColorScheme(Color background, Color grid, Color gridLine, Color wireZero, Color wireOne,
                       Color wireHighImpedance, Color wireConflict, Color wireUnknown, Color componentStroke,
                       Color componentFill, Color componentShade, Color shadow, Color text, Color selection,
                       Color preview, Color displayBackground, Color segmentOn, Color segmentOff,
                       Color diagramBackground, Color diagramGrid, Color diagramTrace, Color memoryRead,
                       Color memoryWrite) {
        this(background, grid, gridLine, wireZero, wireOne, wireHighImpedance, wireConflict, wireUnknown,
                componentStroke, componentFill, componentShade, shadow, text, selection, preview, displayBackground,
                segmentOn, segmentOff, diagramBackground, diagramGrid, diagramTrace, componentStroke, memoryRead,
                memoryWrite);
    }

    public static final ColorScheme LIGHT = new ColorScheme(
            new Color(0xF7F8FA),
            new Color(0xC9CED6),
            derivedGridLine(new Color(0xC9CED6)),
            new Color(0x1B5E20),
            new Color(0x3CC23C),
            new Color(0x2962FF),
            new Color(0xE53935),
            new Color(0x8A8F98),
            new Color(0x263238),
            new Color(0xFFFFFF),
            new Color(0xE3E8EE),
            new Color(0, 0, 0, 40),
            new Color(0x263238),
            new Color(0x1E88E5),
            new Color(0x1E88E5),
            new Color(0x22272E),
            new Color(0xFF3B30),
            new Color(255, 255, 255, 28),
            new Color(0x22272E),
            new Color(255, 255, 255, 40),
            new Color(0x3CC23C),
            DEFAULT_MEMORY_READ,
            DEFAULT_MEMORY_WRITE);

    private static final int LIGHT_TINT_ALPHA = 40;
    private static final int DARK_TINT_ALPHA = 56;
    private static final int BORDER_ALPHA = 170;
    private static final int LIGHT_VEIL_ALPHA = 115;
    private static final int DARK_VEIL_ALPHA = 140;
    /** How much of the dots' colour a derived grid line keeps (spec §4.6: very faint, 35–45 %). */
    private static final double GRID_LINE_OPACITY = 0.4;
    /** The ten-unit line is the grid line at about twice its alpha. */
    private static final int MAJOR_GRID_LINE_FACTOR = 2;
    private static final int GUIDE_ALPHA = 220;
    private static final int SHEET_ALPHA = 190;
    private static final int SHEET_BAND_ALPHA = 28;
    private static final int SHEET_CUT_ALPHA = 220;
    /** A little above the 3:1 the sheets must reach, so rounding never brings them under it. */
    private static final double STANDING_OUT_CONTRAST = 3.2;
    /** Tenths of the way to black or white: enough to reach any board. */
    private static final int STANDING_OUT_STEPS = 10;
    private static final double STICKY_FOLD_SHARE = 0.18;
    private static final Color STICKY_DARK_TEXT = new Color(0x1F1F1F);
    private static final Color STICKY_LIGHT_TEXT = new Color(0xF5F5F5);
    private static final int STICKY_LIGHT_SHADOW_ALPHA = 60;
    private static final int STICKY_DARK_SHADOW_ALPHA = 130;
    private static final int LIGHT_ALIGNMENT_GUIDE = 0xB4008C;
    private static final int DARK_ALIGNMENT_GUIDE = 0xFF66E0;
    /** The warning gold on a light board and on a dark one (before {@link #standingOut}, which may deepen it). */
    private static final int LIGHT_WARNING = 0xB58200;
    private static final int DARK_WARNING = 0xFFC933;
    /** A machine's test mode (violet) and a passing test (green), on a light board and on a dark one. */
    private static final int LIGHT_TEST_MODE = 0x6A1B9A;
    private static final int DARK_TEST_MODE = 0xCE93D8;
    private static final int LIGHT_TEST_PASS = 0x2E7D32;
    private static final int DARK_TEST_PASS = 0x66BB6A;
    /** How much of the test mode's violet tints its bar. */
    private static final double TEST_MODE_BAR_SHARE = 0.15;

    /**
     * The grid line of a scheme that has none of its own (a custom scheme stored before the grid of lines): the
     * dots' colour {@code grid} at 40 % of its alpha, so it is drawn over the board as a faint line.
     */
    public static Color derivedGridLine(Color grid) {
        int alpha = (int) Math.round(grid.getAlpha() * GRID_LINE_OPACITY);
        return new Color((grid.getRGB() & 0xFFFFFF) | (alpha << 24), true);
    }

    /** The stronger line drawn every ten units: {@link #gridLine()} at twice its alpha (derived, not a role). */
    public Color gridLineMajor() {
        int alpha = Math.min(255, gridLine.getAlpha() * MAJOR_GRID_LINE_FACTOR);
        return new Color((gridLine.getRGB() & 0xFFFFFF) | (alpha << 24), true);
    }

    /** This scheme with {@code role} painted in {@code color} (M6.8 scheme editor). */
    public ColorScheme with(ColorRole role, Color color) {
        return ColorRole.scheme(each -> each == role ? color : each.get(this));
    }

    /** True when the board is dark, which picks the dark variant of the frame tints. */
    public boolean isDark() {
        return ReadableColors.perceivedBrightness(background) < 0.5;
    }

    /**
     * The fill of a frame of that tint: a hue at low alpha, so what lies under it stays readable. Each tint has a
     * light and a dark variant (chosen by {@link #isDark}); {@code NONE} is fully transparent.
     */
    public Color frameTint(FrameTint tint) {
        int rgb = switch (tint) {
            case NONE -> -1;
            case BLUE -> isDark() ? 0x4C8DFF : 0x1E78E6;
            case GREEN -> isDark() ? 0x4CC470 : 0x2EA043;
            case YELLOW -> isDark() ? 0xE6C84A : 0xE0A800;
            case RED -> isDark() ? 0xFF6B6B : 0xE5484D;
            case PURPLE -> isDark() ? 0xB07CFF : 0x8347AD;
            case GRAY -> isDark() ? 0xA0A6B0 : 0x7A808A;
        };
        if (rgb < 0) {
            return new Color(0, 0, 0, 0);
        }
        return new Color((rgb & 0xFFFFFF) | ((isDark() ? DARK_TINT_ALPHA : LIGHT_TINT_ALPHA) << 24), true);
    }

    /**
     * The fill behind a note with that background ({@link NotePalette}): a pale tint on a light board, a deep one on a
     * dark board, always apart from the board; empty for {@code NONE}.
     */
    public Optional<Color> noteBackground(NoteColor color) {
        return NotePalette.background(color, background);
    }

    /**
     * The fill behind a note in {@code style}: as {@link #noteBackground(NoteColor)}, but deep under white text and
     * pale under black text whatever the board, so the text chosen reads on it.
     */
    public Optional<Color> noteBackground(NoteStyle style) {
        return NotePalette.background(style, background);
    }

    /**
     * The colour of a note's text: its colour made readable on its background (or the board), or for «Automático»
     * this scheme's text colour, black or white when that does not read on the note's background.
     */
    public Color noteText(NoteStyle style) {
        return NotePalette.text(style, background, text);
    }

    /** The border of a note in that colour, readable on the board; empty for {@code NONE}. */
    public Optional<Color> noteBorder(NoteColor color) {
        return NotePalette.border(color, background);
    }

    /**
     * The line around a note's box in {@code style}: its border, or, when it has none and its background is the
     * board's own colour (a black note on Twilight, a white one on Claro or on a white print), a quiet line that shows
     * where the box is. Empty when the note needs no line (a plain note keeps its look).
     */
    public Optional<Color> noteOutline(NoteStyle style) {
        return NotePalette.outline(style, background);
    }

    /**
     * The paper of a sticky note of that colour: a post-it, so a bright one on any board. On a light board it is pale;
     * on a dark board it is saturated and a little deeper (like the frame tints, derived from {@link #isDark}, so
     * every built-in scheme and the user's own get both). Its text and fold follow the paper's own brightness.
     */
    public Color stickyPaper(StickyColor color) {
        boolean dark = isDark();
        return new Color(switch (color) {
            case YELLOW -> dark ? 0xF0D44A : 0xFFF176;
            case PINK -> dark ? 0xEE9DB7 : 0xF8BBD0;
            case BLUE -> dark ? 0x7CC1F0 : 0xBBDEFB;
            case GREEN -> dark ? 0x86CE8C : 0xC8E6C9;
            case ORANGE -> dark ? 0xF4AD5E : 0xFFCC80;
        });
    }

    /**
     * The inside of a state of a machine's diagram the user gave {@code color} (hito 3): a soft shade on a light board
     * and a deep one on a dark board, chosen with the user from the swatch sheets (2026-11-17). Its name is written
     * in {@link #stateFillText}.
     */
    public Color stateFill(StateColor color) {
        return stateFill(color, isDark());
    }

    /** The name of a state filled with {@link #stateFill}: near black or near white, whichever reads on it. */
    public Color stateFillText(StateColor color) {
        return readableTextOn(stateFill(color));
    }

    /**
     * The line of «now» in the waveforms: a muted red, so it is not taken for the bright one of a conflict, light or
     * dark enough to be seen on the scheme's diagram background.
     */
    public Color waveNow() {
        return ReadableColors.perceivedBrightness(diagramBackground) < 0.5 ? NOW_ON_DARK : NOW_ON_LIGHT;
    }

    /**
     * The grey of the handle of «now» (and its line) while it cannot be used, the history being off: the first of a
     * mid grey, a darker one, a lighter one and a deeper one that reads on the scheme's diagram background, or the
     * best of them when none does.
     */
    public Color waveNowOff() {
        Color best = OFF_GREYS.getFirst();
        double bestContrast = 0;
        for (Color grey : OFF_GREYS) {
            double contrast = ReadableColors.contrast(grey, diagramBackground);
            if (contrast >= OFF_CONTRAST) {
                return grey;
            }
            if (contrast > bestContrast) {
                best = grey;
                bestContrast = contrast;
            }
        }
        return best;
    }

    /**
     * The thin lines that bound the saved history in the waveforms (its oldest instant, the newest one simulated) and
     * what is written about them: near white or near black, whichever reads on the diagram background, so they are
     * not taken for the edge of a signal, which has the trace's colour.
     */
    public Color waveEdge() {
        return readableTextOn(diagramBackground);
    }

    /**
     * The band of a machine's state in the waves, in the shade that suits the waves' own background (Claro draws its
     * waves on a dark screen, so its bands take the dark shades).
     */
    public Color waveStateFill(StateColor color) {
        return stateFill(color, ReadableColors.perceivedBrightness(diagramBackground) < 0.5);
    }

    /** The name written on a {@link #waveStateFill} band. */
    public Color waveStateFillText(StateColor color) {
        return readableTextOn(waveStateFill(color));
    }

    private static Color stateFill(StateColor color, boolean dark) {
        return new Color(switch (color) {
            case RED -> dark ? 0x7A2E2E : 0xF4B6B6;
            case PINK -> dark ? 0x8C2D69 : 0xF7B5DD;
            case YELLOW -> dark ? 0xA89A28 : 0xF7EAA0;
            case GREEN -> dark ? 0x2E6B35 : 0xB7E1B5;
            case TURQUOISE -> dark ? 0x1F6B66 : 0xA8E0DC;
            case BLUE -> dark ? 0x2D4F85 : 0xB3D1F2;
            case VIOLET -> dark ? 0x55398A : 0xD2BFEA;
            case GREY -> dark ? 0x555555 : 0xD5D5D5;
        });
    }

    private static Color readableTextOn(Color fill) {
        return stickyTextIsDark(fill) ? STICKY_DARK_TEXT : STICKY_LIGHT_TEXT;
    }

    /**
     * The folded corner of a sticky note: its paper in a darker shade when its text is dark, a lighter one otherwise.
     */
    public Color stickyFold(StickyColor color) {
        Color paper = stickyPaper(color);
        return mixWith(paper, stickyTextIsDark(paper) ? Color.BLACK : Color.WHITE, STICKY_FOLD_SHARE);
    }

    /**
     * The text of a sticky note: near black or near white, whichever reads better on that paper (the paper's own
     * brightness decides, not the theme: a bright paper on a dark board takes dark text); at least 4.5:1 on it.
     */
    public Color stickyText(StickyColor color) {
        return stickyTextIsDark(stickyPaper(color)) ? STICKY_DARK_TEXT : STICKY_LIGHT_TEXT;
    }

    private static boolean stickyTextIsDark(Color paper) {
        return ReadableColors.contrast(STICKY_DARK_TEXT, paper) >= ReadableColors.contrast(STICKY_LIGHT_TEXT, paper);
    }

    /** The soft shadow under a sticky note: translucent black, stronger on a dark board. */
    public Color stickyShadow() {
        return new Color(0, 0, 0, isDark() ? STICKY_DARK_SHADOW_ALPHA : STICKY_LIGHT_SHADOW_ALPHA);
    }

    private static Color mixWith(Color color, Color towards, double share) {
        return new Color((int) Math.round(color.getRed() + (towards.getRed() - color.getRed()) * share),
                (int) Math.round(color.getGreen() + (towards.getGreen() - color.getGreen()) * share),
                (int) Math.round(color.getBlue() + (towards.getBlue() - color.getBlue()) * share));
    }

    /**
     * The colour of a wire tunnel: its entrada's palette entry ({@code 0} .. {@code Tunnels.COLOR_COUNT - 1}), or grey
     * for any other index ({@code Tunnels.NO_COLOR}: a salida without entrada). Like the frame tints, each colour has a
     * light and a dark variant ({@link #isDark}), both readable on {@link #tunnelSurface()}.
     */
    public Color tunnelColor(int index) {
        return new Color(TunnelPalette.rgb(index, isDark()));
    }

    /** The inside of a tunnel's tag: white on a light board, a dark grey on a dark one, whatever the scheme's fill. */
    public Color tunnelSurface() {
        return new Color(TunnelPalette.surface(isDark()));
    }

    /** The hole of a tunnel's tag, where its wire goes in. */
    public Color tunnelHole() {
        return new Color(TunnelPalette.hole(isDark()));
    }

    /** The thin light rim around a tunnel's hole. */
    public Color tunnelHoleRim() {
        return new Color(TunnelPalette.holeRim(isDark()));
    }

    /**
     * The fill of pin {@code pin}'s bits (from 0) in the «Grupos» window and the swatches of the Propiedades summary
     * of a bus splitter or joiner: soft hues, light on a light board and deep on a dark one, repeating after eight.
     */
    public Color bitGroupColor(int pin) {
        return new Color(BitGroupPalette.fill(pin, isDark()));
    }

    /** The fill of a bit in no pin («sin usar»). */
    public Color bitGroupUnused() {
        return new Color(BitGroupPalette.unused(isDark()));
    }

    /** The text written on a {@link #bitGroupColor group fill}. */
    public Color bitGroupText() {
        return new Color(BitGroupPalette.text(isDark()));
    }

    /** The text written on the {@link #bitGroupUnused unused fill}, quieter. */
    public Color bitGroupUnusedText() {
        return new Color(BitGroupPalette.unusedText(isDark()));
    }

    /**
     * The colour of the alignment guides (spec §6, derived, not a role): cyan as in Photoshop, slightly translucent so
     * it does not compete with the wires, a deep cyan on a light board and a light one on a dark board. Guides are
     * drawn dashed, so even next to a blue «Z» wire they read as an aid, not a wire.
     */
    public Color guide() {
        return isDark() ? new Color(0x4D, 0xD0, 0xE1, GUIDE_ALPHA) : new Color(0x00, 0x86, 0xA8, GUIDE_ALPHA);
    }

    /** The border of a frame. */
    public Color frameBorder() {
        return new Color((componentStroke.getRGB() & 0xFFFFFF) | (BORDER_ALPHA << 24), true);
    }

    /** The title of a frame; the scheme's text color, which reads on the board and on every tint. */
    public Color frameTitle() {
        return text;
    }

    /**
     * The dark translucent cover over what lies outside a frame while it is moved or resized: black at about 45 % on
     * a light board and 55 % on a dark one, so it darkens in every scheme.
     */
    public Color frameVeil() {
        return new Color(0, 0, 0, isDark() ? DARK_VEIL_ALPHA : LIGHT_VEIL_ALPHA);
    }

    /**
     * The print sheets drawn on the canvas (sheets spec §7, derived, not a role): a neutral grey as light as the
     * scheme's text, slightly translucent, so the dashed borders and the «Hoja n» labels read on light and dark boards
     * without looking like a wire, a frame or a warning. Pushed towards black or white when a scheme's text is too
     * close to its board, so it reaches 3:1 there too.
     */
    public Color sheet() {
        int grey = (int) Math.round(ReadableColors.perceivedBrightness(text) * 255);
        return standingOut(new Color(grey, grey, grey, SHEET_ALPHA));
    }

    /** The overlap band between neighbouring sheets: {@link #sheet()}'s grey, barely there. */
    public Color sheetBand() {
        return new Color((sheet().getRGB() & 0xFFFFFF) | (SHEET_BAND_ALPHA << 24), true);
    }

    /**
     * The outline of a part a sheet border cuts although it would fit one sheet: amber, the only coloured piece of the
     * sheets, because it is what the user has to act on; deep on a light board, light on a dark one, darker still on
     * a grey board so it reaches 3:1.
     */
    public Color sheetCut() {
        return standingOut(isDark() ? new Color(0xFF, 0xB7, 0x4D, SHEET_CUT_ALPHA)
                : new Color(0xB2, 0x6A, 0x00, SHEET_CUT_ALPHA));
    }

    /**
     * A machine's test mode (hito 4): the border around its diagram and the bar's accent, violet so it is none of the
     * active orange, the warning gold, the error red, the selection blue or a state's fill; deep on a light board,
     * light on a dark one. Chosen with the user from the swatch sheets (2026-11-18).
     */
    public Color testMode() {
        return new Color(isDark() ? DARK_TEST_MODE : LIGHT_TEST_MODE);
    }

    /** The test mode's bar: the board with a little of {@link #testMode()}'s violet, opaque. */
    public Color testModeBar() {
        Color accent = testMode();
        return new Color(blend(background.getRed(), accent.getRed()), blend(background.getGreen(), accent.getGreen()),
                blend(background.getBlue(), accent.getBlue()));
    }

    private static int blend(int base, int towards) {
        return (int) Math.round(base + (towards - base) * TEST_MODE_BAR_SHARE);
    }

    /** A test's column that did what was expected (✓): green, deep on a light board, light on a dark one. */
    public Color testPass() {
        return new Color(isDark() ? DARK_TEST_PASS : LIGHT_TEST_PASS);
    }

    /** A test's column that did not (✗): the scheme's error red, the conflict's. */
    public Color testFail() {
        return wireConflict;
    }

    /**
     * A state machine's active state and the arrow it takes next (derived, not a role): today the scheme's write
     * orange, so the diagrams look as they did, but named on its own so it can change without touching memories.
     */
    public Color machineActive() {
        return memoryWrite;
    }

    /**
     * A warning drawn on the board, such as an unreachable state's halo (derived, not a role): an opaque yellow-amber,
     * deep on a light board and light on a dark one, pushed towards black or white until it reaches 3:1 like
     * {@link #sheetCut()} (that keeps its hue); never the conflict red, which means an error, and far enough in hue
     * from {@link #machineActive()}'s orange that a warning state never reads as the active one (hand test of hito 2,
     * round 2). The gold («Dorado») was chosen with the user from the swatch sheets of hito 3 (2026-11-17).
     */
    public Color warning() {
        return standingOut(new Color(isDark() ? DARK_WARNING : LIGHT_WARNING));
    }

    /**
     * {@code color}, mixed step by step towards black on a light board (white on a dark one), until it reaches
     * {@link #STANDING_OUT_CONTRAST} as painted over the background, keeping its alpha.
     */
    private Color standingOut(Color color) {
        Color mixed = color;
        for (int step = 1; step <= STANDING_OUT_STEPS && !standsOut(mixed); step++) {
            mixed = towardsTheExtreme(color, step * 255 / STANDING_OUT_STEPS);
        }
        return mixed;
    }

    private boolean standsOut(Color color) {
        return ReadableColors.contrast(ReadableColors.over(color, background), background) >= STANDING_OUT_CONTRAST;
    }

    /** {@code color} with {@code share} (0–255) of black on a light board or white on a dark one, same alpha. */
    private Color towardsTheExtreme(Color color, int share) {
        int extreme = isDark() ? 255 : 0;
        Color opaque = ReadableColors.over(new Color(extreme, extreme, extreme, share),
                new Color(color.getRGB() & 0xFFFFFF));
        return new Color((opaque.getRGB() & 0xFFFFFF) | (color.getAlpha() << 24), true);
    }

    /**
     * The alignment lines drawn while a part is dragged (spec §3.3, §6): a magenta, like the smart guides of drawing
     * programs, apart from the blue selection and the wire colours; deep on a light board, light on a dark one, so it
     * reaches 3:1 against the background of every built-in scheme. Derived, not an editable role.
     */
    public Color alignmentGuide() {
        return new Color(isDark() ? DARK_ALIGNMENT_GUIDE : LIGHT_ALIGNMENT_GUIDE);
    }
}
