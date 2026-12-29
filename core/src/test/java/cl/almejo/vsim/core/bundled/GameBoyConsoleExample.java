package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.simulation.SimulationSpeeds;

import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CLOCK;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_BOY_CARTRIDGE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_BOY_CORE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_BOY_SOUND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_BOY_SYSTEM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_BOY_VIDEO;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_PAD;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.PIXEL_SCREEN;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.PUSH_BUTTON;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.RAM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_ENTRANCE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_EXIT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

/**
 * The «Game Boy» example of Archivo ▸ Ejemplos: the whole console as parts, with a cartridge that carries no game (the
 * student loads a ROM of their own). The Núcleo, Video, Sistema, Sonido and Cartucho share the bus (A, DO, DI, RD,
 * WR); the clock and the «Reinicio» button reach every chip by the tunnels «CLK» and «RST»; the Video draws on a
 * Pantalla de píxeles of 160 × 144 and the Control feeds the Sistema.
 *
 * <p>The work RAM is a 64 K one that only answers C000–DFFF: A15 AND A14 AND NOT A13, taken from A by three bit
 * selectors, is its CS. The layout is that of the circuit the user wired and tried, kept as tables of wire points.
 */
public final class GameBoyConsoleExample {

    private static final int HALF_PERIOD = 5;
    private static final int RAM_WORDS = 65_536;
    private static final int SCREEN_WIDTH = 160;
    private static final int SCREEN_HEIGHT = 144;
    private static final String SCREEN_PALETTE = "#000000,#FFFFFF,#E53935,#43A047,#1E88E5,#FDD835,#8E24AA,#00ACC1,"
            + "#FB8C00,#6D4C41,#9E9E9E,#616161,#F06292,#AED581,#4FC3F7,#FFF59D";

    /** Each row is one path of wires, x and y of its points in turn; the groups follow the signals. */
    private static final int[][] WIRES = {
        // Clock and reset from their source to the tunnels, and from the tunnel exits to the chips.
        {178, 70, 181, 70}, {180, 77, 183, 77}, {17, 34, 20, 34}, {17, 40, 20, 40}, {120, 52, 120, 55},
        {126, 52, 126, 55}, {118, 114, 118, 117}, {130, 114, 130, 117}, {162, 62, 162, 65}, {39, 112, 39, 115},
        {123, 163, 123, 166}, {135, 163, 135, 166}, {170, 142, 170, 145}, {176, 142, 176, 145},
        // A: from the core to the Video, Sistema, Sonido, Cartucho, RAM and the three bit selectors.
        {106, 25, 84, 25, 84, 86, 56, 86, 56, 123, 56, 127, 26, 127, 26, 104, 30, 104}, {78, 34, 84, 34},
        {84, 84, 106, 84}, {84, 86, 84, 135, 106, 135}, {180, 142, 180, 176, 84, 176, 84, 135},
        {56, 95, 60, 95}, {56, 109, 60, 109}, {56, 123, 60, 123},
        // DO: what the core writes.
        {106, 33, 87, 33, 87, 134, 28, 134, 28, 106, 30, 106}, {78, 40, 87, 40}, {87, 88, 106, 88},
        {87, 134, 87, 139, 106, 139}, {184, 142, 184, 179, 87, 179, 87, 139},
        // RD and WR.
        {106, 37, 90, 37, 90, 92, 106, 92}, {78, 46, 90, 46}, {90, 92, 90, 143, 106, 143},
        {187, 142, 187, 182, 90, 182, 90, 143},
        {106, 40, 93, 40, 93, 138, 35, 138, 35, 112}, {78, 50, 93, 50}, {93, 96, 106, 96},
        {93, 138, 93, 147, 106, 147}, {190, 142, 190, 185, 93, 185, 93, 147},
        // DI: what the core reads, from whoever answers.
        {106, 29, 96, 29, 96, 100, 106, 100}, {96, 70, 14, 70, 14, 48, 20, 48}, {96, 100, 96, 151, 106, 151},
        {48, 70, 48, 84, 48, 104, 44, 104}, {193, 142, 193, 188, 96, 188, 96, 151},
        // DMA, IRQ, IACK and BOOT between the core, the Video and the Sistema.
        {106, 46, 99, 46, 99, 68, 16, 68, 16, 60, 20, 60}, {142, 84, 150, 84, 150, 76, 18, 76, 18, 56, 20, 56},
        {78, 59, 82, 59, 82, 74, 148, 74, 148, 88, 142, 88}, {78, 61, 80, 61, 80, 72, 152, 72, 152, 108, 142, 108},
        // The Video's interrupt and its pixels to the screen, the Control and DIV.
        {142, 42, 146, 42, 146, 92, 142, 92}, {142, 26, 160, 26}, {142, 29, 154, 29, 154, 78, 164, 78, 164, 62},
        {142, 32, 156, 32, 156, 80, 168, 80, 168, 62}, {188, 92, 191, 92, 191, 102, 144, 102, 144, 96, 142, 96},
        {142, 100, 158, 100, 158, 170, 143, 170, 143, 163},
        // The chip select of the RAM: A15, A14 and the negation of A13.
        {63, 98, 63, 100}, {63, 112, 63, 114}, {63, 126, 63, 128}, {66, 95, 68, 95, 68, 104, 76, 104},
        {66, 109, 70, 109, 70, 106, 76, 106}, {66, 123, 70, 123}, {76, 108, 74, 108, 74, 123},
        {80, 106, 82, 106, 82, 142, 37, 142, 37, 112}};

    private static final String TITLE = "Game Boy";
    private static final String NOTE = "Prueba: haz clic en el «Cartucho», en Propiedades pulsa «Abrir archivo…», "
            + "elige tu propia ROM (.gb) y pulsa ▶. No viene ningún juego: el cartucho está vacío y, hasta que lo "
            + "cargues, Problemas lo avisa.\n"
            + "Para jugar, haz clic en el «Control»: las flechas, X (A), Z (B), Enter (Start) y Retroceso (Select).";

    /** The chips and the parts around them. */
    private record Parts(Component clock, Component reset, Component core, Component video, Component system,
                         Component sound, Component cartridge, Component ram, Component screen, Component pad) {
    }

    /** The gates and selectors that make the RAM's chip select. */
    private record Decoding(Component high, Component middle, Component low, Component negation, Component gate) {
    }

    /** A pin by the name its part gives it. */
    private record End(Component part, String pin) {
    }

    private GameBoyConsoleExample() {
    }

    static CircuitBuilder console() {
        CircuitBuilder builder = circuit(TITLE);
        builder.text(9, 194, NOTE);
        return builder;
    }

    /** The console with {@code title} as its name and over it, still without the note that explains it. */
    public static CircuitBuilder circuit(String title) {
        CircuitBuilder builder = new CircuitBuilder(title);
        builder.document().setSimulationSpeed(SimulationSpeeds.AVAILABLE.getLast());
        Parts parts = placeParts(builder);
        Decoding decoding = placeDecoding(builder);
        for (int[] path : WIRES) {
            route(builder, path);
        }
        linkBus(builder, parts, decoding);
        linkSignals(builder, parts);
        linkDecoding(builder, parts, decoding);
        clockAndReset(builder, parts);
        builder.text(9, 14, title);
        return builder;
    }

    private static Parts placeParts(CircuitBuilder builder) {
        Component clock = builder.placeByBox(CLOCK, 176, 68, Rotation.R0,
                Map.of("time-up", HALF_PERIOD, "time-down", HALF_PERIOD), "Reloj");
        Component reset = builder.placeByBox(PUSH_BUTTON, 176, 76, Rotation.R0, Map.of(), "Reinicio");
        Component core = builder.placeByBox(GAME_BOY_CORE, 20, 30, Rotation.R0, Map.of(
                GameBoyCoreTypes.BOOT, GameBoyCoreTypes.BOOT_AFTER_BIOS,
                GameBoyCoreTypes.INTERNAL_HIGH_RAM, GameBoyCoreTypes.YES,
                GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.READ_FF), "Núcleo");
        Component video = builder.placeByBox(GAME_BOY_VIDEO, 106, 20, Rotation.R0, Map.of(), "Video");
        Component system = builder.placeByBox(GAME_BOY_SYSTEM, 106, 80, Rotation.R0, Map.of(), "Sistema");
        Component sound = builder.placeByBox(GAME_BOY_SOUND, 106, 131, Rotation.R0, Map.of(), "Sonido");
        Component cartridge = builder.placeByBox(GAME_BOY_CARTRIDGE, 167, 106, Rotation.R0, Map.of(), "Cartucho");
        Component ram = builder.placeByBox(RAM, 30, 100, Rotation.R0,
                Map.of(MemoryTypes.WORDS, String.valueOf(RAM_WORDS), MemoryTypes.WIDTH, 8,
                        StandardParameters.EDGE.name(), StandardParameters.RISING), "RAM de trabajo");
        Component screen = builder.placeByBox(PIXEL_SCREEN, 160, 23, Rotation.R0, screenParameters(), "Pantalla");
        Component pad = builder.placeByBox(GAME_PAD, 173, 86, Rotation.R0, Map.of("output", "bus"), "Control");
        return new Parts(clock, reset, core, video, system, sound, cartridge, ram, screen, pad);
    }

    private static Map<String, Object> screenParameters() {
        return Map.of("width", SCREEN_WIDTH, "height", SCREEN_HEIGHT, "bits", "2", "input", "sequence",
                "pixels-per-write", "8", "palette", "greens", "own-palette", SCREEN_PALETTE, "scale", "4",
                "show-cursor", false);
    }

    private static Decoding placeDecoding(CircuitBuilder builder) {
        Component high = selector(builder, 92, "15");
        Component middle = selector(builder, 106, "14");
        Component low = selector(builder, 120, "13");
        Component gate = builder.placeByBox(AND, 76, 104, Rotation.R0, Map.of("inputs", 3), "");
        Component negation = builder.placeByBox(BUFFER, 70, 121, Rotation.R0, Map.of("negate", true), "");
        return new Decoding(high, middle, low, negation, gate);
    }

    /** A bit selector of one bit of A at (60, {@code top}), with the constant that says which below it. */
    private static Component selector(CircuitBuilder builder, int top, String bit) {
        Component selector = builder.placeByBox("bit-selector", 60, top, Rotation.R0,
                Map.of("inputWidth", 16, "outputWidth", 1), "");
        Component constant = builder.placeByBox(CONSTANT, 62, top + 8, Rotation.R270,
                Map.of(WIDTH, 4, "value", bit), "");
        connect(builder, new End(constant, "out"), new End(selector, "S"));
        return selector;
    }

    private static void route(CircuitBuilder builder, int[] path) {
        GridPoint[] points = new GridPoint[path.length / 2];
        for (int index = 0; index < points.length; index++) {
            points[index] = new GridPoint(path[2 * index], path[2 * index + 1]);
        }
        builder.route(points);
    }

    /** Joins every one of {@code others} to {@code first}: they are one net. */
    private static void connect(CircuitBuilder builder, End first, End... others) {
        for (End other : others) {
            builder.link(first.part(), pinIndex(builder, first), other.part(), pinIndex(builder, other));
        }
    }

    private static int pinIndex(CircuitBuilder builder, End end) {
        return builder.registry().typeOf(end.part()).specializedFor(end.part().parameters())
                .pinIndexOf(end.pin()).orElseThrow();
    }

    private static void linkBus(CircuitBuilder builder, Parts parts, Decoding decoding) {
        connect(builder, new End(parts.core(), "A"), new End(parts.video(), "A"), new End(parts.system(), "A"),
                new End(parts.sound(), "A"), new End(parts.cartridge(), "A"), new End(parts.ram(), "A"),
                new End(decoding.high(), "in"), new End(decoding.middle(), "in"), new End(decoding.low(), "in"));
        connect(builder, new End(parts.core(), "DO"), new End(parts.video(), "DO"), new End(parts.system(), "DO"),
                new End(parts.sound(), "DO"), new End(parts.cartridge(), "DO"), new End(parts.ram(), "D"));
        connect(builder, new End(parts.core(), "DI"), new End(parts.video(), "DI"), new End(parts.system(), "DI"),
                new End(parts.sound(), "DI"), new End(parts.cartridge(), "DI"), new End(parts.ram(), "Q"));
        connect(builder, new End(parts.core(), "RD"), new End(parts.video(), "RD"), new End(parts.system(), "RD"),
                new End(parts.sound(), "RD"), new End(parts.cartridge(), "RD"));
        connect(builder, new End(parts.core(), "WR"), new End(parts.video(), "WR"), new End(parts.system(), "WR"),
                new End(parts.sound(), "WR"), new End(parts.cartridge(), "WR"), new End(parts.ram(), "WE"));
    }

    private static void linkSignals(CircuitBuilder builder, Parts parts) {
        connect(builder, new End(parts.core(), "DMA"), new End(parts.video(), "DMA"));
        connect(builder, new End(parts.system(), "IRQ"), new End(parts.core(), "IRQ"));
        connect(builder, new End(parts.core(), "IACK"), new End(parts.system(), "IACK"));
        connect(builder, new End(parts.core(), "BOOT"), new End(parts.system(), "BOOT"));
        connect(builder, new End(parts.video(), "INT"), new End(parts.system(), "INT"));
        connect(builder, new End(parts.video(), "D"), new End(parts.screen(), "D"));
        connect(builder, new End(parts.video(), "WE"), new End(parts.screen(), "WE"));
        connect(builder, new End(parts.video(), "INI"), new End(parts.screen(), "INI"));
        connect(builder, new End(parts.pad(), "buttons"), new End(parts.system(), "BOT"));
        connect(builder, new End(parts.system(), "DIV"), new End(parts.sound(), "DIV"));
    }

    private static void linkDecoding(CircuitBuilder builder, Parts parts, Decoding decoding) {
        connect(builder, new End(decoding.high(), "out"), new End(decoding.gate(), "in0"));
        connect(builder, new End(decoding.middle(), "out"), new End(decoding.gate(), "in1"));
        connect(builder, new End(decoding.low(), "out"), new End(decoding.negation(), "in"));
        connect(builder, new End(decoding.negation(), "out"), new End(decoding.gate(), "in2"));
        connect(builder, new End(decoding.gate(), "out"), new End(parts.ram(), "CS"));
    }

    /** The tunnels «CLK» and «RST»: an entrance beside its source and an exit on the wire of every chip. */
    private static void clockAndReset(CircuitBuilder builder, Parts parts) {
        End clock = new End(parts.clock(), "out");
        End reset = new End(parts.reset(), "out");
        connect(builder, clock, new End(entrance(builder, 181, 70, "CLK", 0), "pin"));
        connect(builder, reset, new End(entrance(builder, 183, 77, "RST", 1), "pin"));
        for (Component chip : List.of(parts.core(), parts.video(), parts.system(), parts.sound(),
                parts.cartridge())) {
            connect(builder, clock, new End(chip, "CLK"));
            connect(builder, reset, new End(chip, "RST"));
        }
        connect(builder, clock, new End(parts.ram(), "CLK"), new End(parts.screen(), "CLK"));
        // Left of the core the exits lie flat; under the other parts they stand, their pin up.
        connectExit(builder, clock, "CLK", new GridPoint(17, 34), Rotation.R0);
        connectExit(builder, reset, "RST", new GridPoint(17, 40), Rotation.R0);
        for (int[] pin : new int[][] {{120, 55}, {118, 117}, {162, 65}, {39, 115}, {123, 166}, {170, 145}}) {
            connectExit(builder, clock, "CLK", new GridPoint(pin[0], pin[1]), Rotation.R270);
        }
        for (int[] pin : new int[][] {{126, 55}, {130, 117}, {135, 166}, {176, 145}}) {
            connectExit(builder, reset, "RST", new GridPoint(pin[0], pin[1]), Rotation.R270);
        }
    }

    private static Component entrance(CircuitBuilder builder, int x, int y, String name, int color) {
        return builder.placeByPin(TUNNEL_ENTRANCE, new GridPoint(x, y), 0, Rotation.R0,
                Map.of("name", name, "color", color), "");
    }

    private static void connectExit(CircuitBuilder builder, End source, String name, GridPoint pin,
                                    Rotation rotation) {
        Component exit = builder.placeByPin(TUNNEL_EXIT, pin, 0, rotation, Map.of("name", name), "");
        connect(builder, source, new End(exit, "pin"));
    }
}
