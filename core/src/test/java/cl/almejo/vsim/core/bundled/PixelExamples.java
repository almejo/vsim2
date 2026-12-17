package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.memory.MemoryContents;

import java.util.Map;

import static cl.almejo.vsim.core.component.standard.ConstantValue.DECIMAL;
import static cl.almejo.vsim.core.component.standard.ConstantValue.FORMAT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.ADDER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CLOCK;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.COUNTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_PAD;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.PIXEL_SCREEN;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.REGISTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.ROM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

/**
 * The two pixel screen examples of Archivo ▸ Ejemplos.
 *
 * <p>«Dibujo en la pantalla»: a 32 x 32 black and white screen that takes 8 pixels in each write. The ROM holds the
 * picture row by row, four bytes (of 8 pixels, leftmost in the top bit) to a row, so a row is four words of the table
 * and 1024 pixels are 128 words. A 7-bit counter walks the 128 addresses and the screen writes each byte on the rising
 * edge; the counter changes on the falling one. After word 127 the counter goes back to 0 just as the screen's cursor
 * goes back to the top left corner, so the next pass draws the same picture over itself.
 *
 * <p>«Mueve el punto»: a screen written by coordinates. The control's four arrows (one pin each) feed, for each axis,
 * an adder and a 5-bit register: the register holds the coordinate and, on every falling edge, loads the coordinate
 * plus a step. The step is +1 (the «positive» arrow into Cin), -1 (the «negative» arrow made five bits of ones by a bit
 * extender that repeats its sign bit) or 0. On every rising edge the screen writes a 1 at (X, Y), so the point draws
 * a trail; Start is the screen's CLR. The registers are 5 bits, so past 31 they go to 0 (and from 0 to 31): the point
 * comes out on the other side. The clock reaches the three clock pins through a tunnel because each register's loop
 * would otherwise enclose its clock pin.
 */
public final class PixelExamples {

    /** The drawing, one text row per pixel row: «#» is a lit pixel. */
    static final String[] PICTURE = {
        "..............####..............",
        "..........############..........",
        "........################........",
        ".......####..........####.......",
        ".....####..............####.....",
        "....####................####....",
        "....##....................##....",
        "...###....................###...",
        "..###......................###..",
        "..##......###......###......##..",
        ".###......###......###......###.",
        ".##.......###......###.......##.",
        ".##.......###......###.......##.",
        ".##.......###......###.......##.",
        "###..........................###",
        "###..........................###",
        "###..........................###",
        "###..........................###",
        ".##..........................##.",
        ".##..........................##.",
        ".##..........................##.",
        ".###....##............##....###.",
        "..##.....###........###.....##..",
        "..###.....############.....###..",
        "...###......########......###...",
        "....##....................##....",
        "....####................####....",
        ".....####..............####.....",
        ".......####..........####.......",
        "........################........",
        "..........############..........",
        "..............####.............."};

    private static final int SIDE = 32;
    private static final int PIXELS_PER_WRITE = 8;
    private static final int WORDS = SIDE * SIDE / PIXELS_PER_WRITE;
    private static final int COUNTER_BITS = 7;
    private static final int DRAWING_HALF_PERIOD = 20;
    private static final int POINT_HALF_PERIOD = 30;
    private static final int COORDINATE_BITS = 5;
    private static final String CLOCK_NAME = "CLK";
    private static final Rotation ENTRANCE_ROTATION = Rotation.R90;
    private static final Rotation EXIT_ROTATION = Rotation.R270;

    private PixelExamples() {
    }

    /** The ROM's contents: «@0» and 128 bytes, the picture's rows left to right, four bytes to a row. */
    static MemoryContents pictureContents() {
        StringBuilder text = new StringBuilder("@0");
        for (String row : PICTURE) {
            for (int byteIndex = 0; byteIndex < SIDE / PIXELS_PER_WRITE; byteIndex++) {
                int value = 0;
                for (int bit = 0; bit < PIXELS_PER_WRITE; bit++) {
                    value = value << 1 | (row.charAt(byteIndex * PIXELS_PER_WRITE + bit) == '#' ? 1 : 0);
                }
                text.append(String.format(" %02X", value));
            }
        }
        return MemoryContents.decode(text.toString());
    }

    /** Dibujo en la pantalla: see the class comment. Counter 12 x 7 at (14,10), ROM at (36,8), screen at (58,9). */
    static CircuitBuilder drawing() {
        CircuitBuilder builder = new CircuitBuilder("Dibujo en la pantalla");
        Component clock = builder.placeByPin(CLOCK, new GridPoint(6, 22), 0, Rotation.R0,
                Map.of("time-up", DRAWING_HALF_PERIOD, "time-down", DRAWING_HALF_PERIOD), "Reloj");
        Component counter = builder.placeByBox(COUNTER, 14, 10, Rotation.R0, Map.of(WIDTH, COUNTER_BITS), "Contador");
        Component rom = builder.placeByBox(ROM, 36, 8, Rotation.R0,
                Map.of(MemoryTypes.WORDS, String.valueOf(WORDS), MemoryTypes.WIDTH, PIXELS_PER_WRITE,
                        MemoryTypes.CONTENTS, pictureContents().encode()),
                "Dibujo");
        Component screen = builder.placeByBox(PIXEL_SCREEN, 58, 9, Rotation.R0,
                Map.of(PixelScreenTypes.PIXELS_PER_WRITE, String.valueOf(PIXELS_PER_WRITE),
                        PixelScreenTypes.SHOW_CURSOR, true),
                "Pantalla");
        // The clock to the counter along y = 22, and under the ROM to the screen.
        builder.route(new GridPoint(6, 22), new GridPoint(24, 22), new GridPoint(24, 17));
        builder.link(clock, 0, counter, 4);
        builder.route(new GridPoint(6, 22), new GridPoint(6, 32), new GridPoint(60, 32), new GridPoint(60, 28));
        builder.link(clock, 0, screen, 1);
        // The counter's Q is the ROM's address; the ROM's word is the screen's D.
        builder.route(new GridPoint(26, 12), new GridPoint(36, 12));
        builder.link(counter, 5, rom, 0);
        builder.route(new GridPoint(50, 12), new GridPoint(58, 12));
        builder.link(rom, 2, screen, 0);
        builder.text(2, 0, "Dibujo en la pantalla");
        builder.text(2, 36,
                "Prueba: pon a correr la simulación. El contador cuenta con el reloj y la ROM «Dibujo» entrega, en "
                + "cada cuenta, 8 puntos de la");
        builder.text(2, 38,
                "imagen (un byte; 1 es un punto blanco, el bit de la izquierda es el punto de la izquierda): la "
                + "pantalla los pone en orden, fila por");
        builder.text(2, 40,
                "fila, siguiendo la línea del cursor. Una fila son 4 palabras y la imagen entera 128; al llegar a "
                + "la última, el contador vuelve a 0 igual que");
        builder.text(2, 42,
                "el cursor vuelve a la esquina, y se dibuja otra vez lo mismo. Cambia los bytes de la ROM y cambia "
                + "el dibujo.");
        return builder;
    }

    /** Mueve el punto: see the class comment. */
    static CircuitBuilder movingPoint() {
        CircuitBuilder builder = new CircuitBuilder("Mueve el punto");
        Component pad = builder.placeByBox(GAME_PAD, 2, 6, Rotation.R0, Map.of(GamePadTypes.OUTPUT, GamePadTypes.PINS),
                "Control");
        Component screen = builder.placeByBox(PIXEL_SCREEN, 66, 8, Rotation.R0,
                Map.of(PixelScreenTypes.INPUT, PixelScreenTypes.COORDINATES), "Pantalla");
        Component clock = builder.placeByPin(CLOCK, new GridPoint(66, 38), 0, Rotation.R0,
                Map.of("time-up", POINT_HALF_PERIOD, "time-down", POINT_HALF_PERIOD), "Reloj");
        Component ink = builder.placeByPin(CONSTANT, new GridPoint(60, 7), 0, Rotation.R0,
                Map.of(WIDTH, 1, "value", "1"), "Tinta");
        Component entrance = builder.placeByPin(StandardComponentTypes.TUNNEL_ENTRANCE, new GridPoint(68, 42), 0,
                ENTRANCE_ROTATION, Map.of("name", CLOCK_NAME, "color", 0), "");
        builder.route(new GridPoint(68, 27), new GridPoint(68, 38), new GridPoint(66, 38));
        builder.link(clock, 0, screen, 1);
        builder.route(new GridPoint(68, 38), new GridPoint(68, 42));
        builder.link(clock, 0, entrance, 0);
        builder.route(new GridPoint(60, 7), new GridPoint(64, 7), new GridPoint(64, 11), new GridPoint(66, 11));
        builder.link(ink, 0, screen, 0);

        builder.text(33, 17, "Suma X");
        builder.text(33, 39, "Suma Y");
        Component[] horizontal = axis(builder, 0, "X", screen, 4, new GridPoint(60, 11), new GridPoint(60, 13),
                new GridPoint(66, 13));
        Component[] vertical = axis(builder, 22, "Y", screen, 5, new GridPoint(64, 33), new GridPoint(64, 15),
                new GridPoint(66, 15));
        builder.link(entrance, 0, horizontal[3], 0);
        builder.link(entrance, 0, vertical[3], 0);
        // Right and left (pad pins 0 and 1): +1 into Cin, -1 into the extender.
        builder.route(new GridPoint(17, 9), new GridPoint(19, 9), new GridPoint(19, 5), new GridPoint(36, 5),
                new GridPoint(36, 7));
        builder.link(pad, 0, horizontal[1], 2);
        builder.route(new GridPoint(17, 10), new GridPoint(22, 10));
        builder.link(pad, 1, horizontal[0], 0);
        // Up and down (pins 2 and 3): the up wire goes down to the extender, the down one to Cin; they cross once.
        builder.route(new GridPoint(17, 11), new GridPoint(20, 11), new GridPoint(20, 32), new GridPoint(22, 32));
        builder.link(pad, 2, vertical[0], 0);
        builder.route(new GridPoint(17, 12), new GridPoint(19, 12), new GridPoint(19, 27), new GridPoint(36, 27),
                new GridPoint(36, 29));
        builder.link(pad, 3, vertical[1], 2);
        // Start (pin 7) is the screen's CLR, round the bottom.
        builder.route(new GridPoint(17, 16), new GridPoint(18, 16), new GridPoint(18, 53), new GridPoint(72, 53),
                new GridPoint(72, 27));
        builder.link(pad, 7, screen, 3);

        builder.text(2, 0, "Mueve el punto");
        builder.text(2, 56,
                "Prueba: con la simulación corriendo, haz clic en el Control y mantén una flecha (o usa las flechas "
                + "del teclado): el punto avanza un");
        builder.text(2, 58,
                "cuadrito por cada pulso del reloj y deja su huella. Parte en la esquina de arriba a la izquierda. "
                + "Cada eje tiene un registro y un");
        builder.text(2, 60,
                "sumador: la flecha positiva entra por Cin (+1) y la negativa pone el sumando en 11111 (que es -1). "
                + "Los registros son de 5 bits:");
        builder.text(2, 62,
                "pasado el borde el punto sale por el lado contrario. Start borra todo (el punto se vuelve a "
                + "dibujar enseguida).");
        return builder;
    }

    /**
     * One axis, {@code shift} units below the first: the extender (-1), the adder, the register, its loop under them,
     * the tunnel exit under its clock pin and the register's Q to the screen's pin {@code screenPin} through
     * {@code toScreen}. Returns the extender, the adder, the register and the tunnel exit, for the other wires.
     */
    private static Component[] axis(CircuitBuilder builder, int shift, String name, Component screen, int screenPin,
                                    GridPoint... toScreen) {
        Component extender = builder.placeByBox(WiringTypes.BIT_EXTENDER, 22, 8 + shift, Rotation.R0,
                Map.of(WiringTypes.INPUT_WIDTH, 1, WiringTypes.OUTPUT_WIDTH, COORDINATE_BITS,
                        WiringTypes.FILL, WiringTypes.FILL_SIGN),
                "");
        Component adder = builder.placeByBox(ADDER, 34, 7 + shift, Rotation.R0, Map.of(WIDTH, COORDINATE_BITS), "");
        Component register = builder.placeByBox(REGISTER, 44, 9 + shift, Rotation.R0,
                Map.of(WIDTH, COORDINATE_BITS, FORMAT, DECIMAL), name);
        Component exit = builder.placeByPin(StandardComponentTypes.TUNNEL_EXIT, new GridPoint(54, 15 + shift), 0,
                EXIT_ROTATION, Map.of("name", CLOCK_NAME), "");
        builder.route(new GridPoint(28, 10 + shift), new GridPoint(34, 10 + shift));
        builder.link(extender, 1, adder, 0);
        builder.route(new GridPoint(38, 11 + shift), new GridPoint(44, 11 + shift));
        builder.link(adder, 3, register, 0);
        builder.route(new GridPoint(56, 11 + shift), new GridPoint(58, 11 + shift));
        builder.route(new GridPoint(58, 11 + shift), new GridPoint(58, 26 + shift), new GridPoint(31, 26 + shift),
                new GridPoint(31, 12 + shift), new GridPoint(34, 12 + shift));
        builder.link(register, 4, adder, 1);
        builder.route(new GridPoint(58, 11 + shift), toScreen[0]);
        builder.route(toScreen);
        builder.link(register, 4, screen, screenPin);
        builder.route(new GridPoint(54, 13 + shift), new GridPoint(54, 15 + shift));
        builder.link(register, 3, exit, 0);
        return new Component[]{extender, adder, register, exit};
    }
}
