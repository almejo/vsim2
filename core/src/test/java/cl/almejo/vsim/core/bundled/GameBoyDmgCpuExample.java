package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.simulation.SimulationSpeeds;

import java.util.Map;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CLOCK;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.DMG_CPU;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_BOY_CARTRIDGE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_PAD;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.PIXEL_SCREEN;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.PUSH_BUTTON;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.RAM;

/**
 * The «Game Boy con DMG-CPU» example of Archivo ▸ Ejemplos: the console with its chip in one part, laid out as the
 * console is. At the right, from top to bottom, the cartridge (with a program of our own,
 * {@link GameBoyDmgCpuProgram}), the screen, and the gamepad with the «Reinicio» button beside it; the clock at the
 * left. Above the chip, the 8 KB work RAM, selected by the chip's CS, takes the low 13 bits of A through a bit
 * extender. Every signal is a wire in sight: there is no tunnel.
 *
 * <p>The bus leaves the top of the chip as five parallel wires, in the same order at both ends, so none crosses
 * another; the RAM's branches go up from it. The clock and the reset reach the cartridge between it and the RAM. Every
 * wire point is given from the chip's top left corner ({@link #at}).
 */
final class GameBoyDmgCpuExample {

    private static final int HALF_PERIOD = 5;
    private static final int CHIP_LEFT = 24;
    private static final int CHIP_TOP = 72;
    private static final int RAM_WORDS = 8192;
    private static final int ADDRESS_WIDTH = 16;
    private static final int RAM_ADDRESS_WIDTH = 13;
    private static final String SCREEN_PALETTE = "#000000,#FFFFFF,#E53935,#43A047,#1E88E5,#FDD835,#8E24AA,#00ACC1,"
            + "#FB8C00,#6D4C41,#9E9E9E,#616161,#F06292,#AED581,#4FC3F7,#FFF59D";

    private static final String TITLE = "Game Boy con DMG-CPU";
    private static final String ABOUT = """
            El chip DMG-CPU hace por dentro lo que hacen Núcleo, Video, Sistema y Sonido.
            Afuera quedan el cartucho, la RAM de trabajo, la pantalla y el control.
            La RAM responde en C000-DFFF (salida CS del chip) y usa los bits A0 a A12.
            El programa del cartucho es nuestro: guarda en C000 y C001 dónde está la cara.""";
    private static final String NOTE = "Prueba: pulsa ▶, haz clic en el «Control» y mueve la cara con las flechas; "
            + "con X (botón A) abre la boca y suena. «Reinicio» (mantenlo pulsado) la devuelve al centro.\n"
            + "Para jugar tu propia ROM (.gb): haz clic en el «Cartucho» y, en Propiedades, pulsa «Abrir archivo…».";

    /** The parts, so the wiring can name their pins. */
    private record Parts(Component clock, Component chip, Component cartridge, Component address, Component ram,
                         Component screen, Component pad, Component reset) {
    }

    /** A pin by the name its part gives it. */
    private record End(Component part, String pin) {
    }

    private GameBoyDmgCpuExample() {
    }

    static CircuitBuilder console() {
        CircuitBuilder builder = new CircuitBuilder(TITLE);
        builder.document().setSimulationSpeed(SimulationSpeeds.AVAILABLE.getLast());
        Parts parts = placeParts(builder);
        wireCartridgeAndRam(builder, parts);
        wireClockAndReset(builder, parts);
        wireScreenAndPad(builder, parts);
        builder.text(6, 2, TITLE);
        builder.text(6, CHIP_TOP - 50, ABOUT);
        builder.text(6, CHIP_TOP + 74, NOTE);
        return builder;
    }

    private static Parts placeParts(CircuitBuilder builder) {
        Component chip = builder.placeByBox(DMG_CPU, CHIP_LEFT, CHIP_TOP, Rotation.R0, Map.of(), "");
        Component cartridge = builder.placeByBox(GAME_BOY_CARTRIDGE, CHIP_LEFT + 75, CHIP_TOP - 61, Rotation.R0,
                Map.of(MemoryTypes.CONTENTS, GameBoyDmgCpuProgram.image().encode()), "Cartucho");
        Component address = builder.placeByBox(WiringTypes.BIT_EXTENDER, CHIP_LEFT + 38, CHIP_TOP - 33, Rotation.R0,
                Map.of(WiringTypes.INPUT_WIDTH, ADDRESS_WIDTH, WiringTypes.OUTPUT_WIDTH, RAM_ADDRESS_WIDTH),
                "A0-A12");
        Component ram = builder.placeByBox(RAM, CHIP_LEFT + 52, CHIP_TOP - 35, Rotation.R0,
                Map.of(MemoryTypes.WORDS, String.valueOf(RAM_WORDS), MemoryTypes.WIDTH, 8,
                        StandardParameters.EDGE.name(), StandardParameters.RISING), "RAM de trabajo");
        Component screen = builder.placeByBox(PIXEL_SCREEN, CHIP_LEFT + 68, CHIP_TOP + 2, Rotation.R0,
                screenParameters(), "Pantalla");
        Component pad = builder.placeByBox(GAME_PAD, CHIP_LEFT + 72, CHIP_TOP + 50, Rotation.R0,
                Map.of("output", "bus"), "Control");
        Component reset = builder.placeByBox(PUSH_BUTTON, CHIP_LEFT + 93, CHIP_TOP + 55, Rotation.R0, Map.of(),
                "Reinicio");
        Component clock = builder.placeByPin(CLOCK, at(-14, 4), 0, Rotation.R0,
                Map.of("time-up", HALF_PERIOD, "time-down", HALF_PERIOD), "Reloj");
        return new Parts(clock, chip, cartridge, address, ram, screen, pad, reset);
    }

    private static Map<String, Object> screenParameters() {
        return Map.of("width", 160, "height", 144, "bits", "2", "input", "sequence", "pixels-per-write", "8",
                "palette", "greens", "own-palette", SCREEN_PALETTE, "scale", "4", "show-cursor", false);
    }

    /** The point {@code x}, {@code y} from the chip's top left corner. */
    private static GridPoint at(int x, int y) {
        return new GridPoint(CHIP_LEFT + x, CHIP_TOP + y);
    }

    /** A wire through the points, x and y in turn, from the chip's top left corner. */
    private static void wire(CircuitBuilder builder, int... path) {
        GridPoint[] points = new GridPoint[path.length / 2];
        for (int index = 0; index < points.length; index++) {
            points[index] = at(path[2 * index], path[2 * index + 1]);
        }
        builder.route(points);
    }

    private static int pinIndex(CircuitBuilder builder, End end) {
        return builder.registry().typeOf(end.part()).specializedFor(end.part().parameters())
                .pinIndexOf(end.pin()).orElseThrow();
    }

    /** Joins every one of {@code others} to {@code first}: they are one net. */
    private static void connect(CircuitBuilder builder, End first, End... others) {
        for (End other : others) {
            builder.link(first.part(), pinIndex(builder, first), other.part(), pinIndex(builder, other));
        }
    }

    private static void wireCartridgeAndRam(CircuitBuilder builder, Parts parts) {
        // The bus: up from the chip, along, and up into the cartridge; the leftmost pin takes the highest level.
        wire(builder, 13, 0, 13, -17, 88, -17, 88, -25);
        wire(builder, 17, 0, 17, -14, 92, -14, 92, -25);
        wire(builder, 20, 0, 20, -11, 95, -11, 95, -25);
        wire(builder, 23, 0, 23, -8, 98, -8, 98, -25);
        wire(builder, 26, 0, 26, -5, 101, -5, 101, -25);
        // The RAM's branches, taken above the chip.
        wire(builder, 35, -17, 35, -31, 38, -31);
        wire(builder, 44, -31, 52, -31);
        wire(builder, 48, -14, 48, -29, 52, -29);
        wire(builder, 57, -8, 57, -23);
        wire(builder, 30, 0, 30, -2, 59, -2, 59, -23);
        // What the RAM answers joins the cartridge's answer on DI.
        wire(builder, 66, -31, 70, -31, 70, -5);
        connect(builder, new End(parts.chip(), "A"), new End(parts.cartridge(), "A"),
                new End(parts.address(), "in"));
        connect(builder, new End(parts.address(), "out"), new End(parts.ram(), "A"));
        connect(builder, new End(parts.chip(), "DO"), new End(parts.cartridge(), "DO"), new End(parts.ram(), "D"));
        connect(builder, new End(parts.chip(), "RD"), new End(parts.cartridge(), "RD"));
        connect(builder, new End(parts.chip(), "WR"), new End(parts.cartridge(), "WR"), new End(parts.ram(), "WE"));
        connect(builder, new End(parts.chip(), "DI"), new End(parts.cartridge(), "DI"), new End(parts.ram(), "Q"));
        connect(builder, new End(parts.chip(), "CS"), new End(parts.ram(), "CS"));
    }

    private static void wireClockAndReset(CircuitBuilder builder, Parts parts) {
        // The clock: to the chip; up and along to the RAM and the cartridge; under the chip to the screen.
        wire(builder, -14, 4, 0, 4);
        wire(builder, -9, 4, -9, -21, 78, -21, 78, -25);
        wire(builder, 61, -21, 61, -23);
        wire(builder, -9, 4, -9, 69, 59, 69, 59, 43, 70, 43, 70, 41);
        connect(builder, new End(parts.clock(), "out"), new End(parts.chip(), "CLK"),
                new End(parts.cartridge(), "CLK"), new End(parts.screen(), "CLK"), new End(parts.ram(), "CLK"));
        // The reset button, under the pad, to the chip and up to the cartridge.
        wire(builder, 97, 56, 99, 56, 99, 67, -6, 67, -6, 8, 0, 8);
        wire(builder, -6, 8, -6, -19, 84, -19, 84, -25);
        connect(builder, new End(parts.reset(), "out"), new End(parts.chip(), "RST"),
                new End(parts.cartridge(), "RST"));
    }

    private static void wireScreenAndPad(CircuitBuilder builder, Parts parts) {
        wire(builder, 58, 5, 68, 5);
        wire(builder, 58, 8, 65, 8, 65, 44, 72, 44, 72, 41);
        wire(builder, 58, 11, 63, 11, 63, 46, 76, 46, 76, 41);
        wire(builder, 87, 56, 89, 56, 89, 65, -3, 65, -3, 17, 0, 17);
        connect(builder, new End(parts.chip(), "D"), new End(parts.screen(), "D"));
        connect(builder, new End(parts.chip(), "WE"), new End(parts.screen(), "WE"));
        connect(builder, new End(parts.chip(), "INI"), new End(parts.screen(), "INI"));
        connect(builder, new End(parts.pad(), "buttons"), new End(parts.chip(), "BOT"));
    }
}
