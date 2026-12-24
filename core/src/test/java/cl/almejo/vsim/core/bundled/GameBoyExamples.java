package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.component.standard.TerminalTypes;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.memory.MemoryContents;

import java.util.Map;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CLOCK;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.DECODER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_BOY_CORE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.RAM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.ROM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.SWITCH;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TERMINAL;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_ENTRANCE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_EXIT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

/**
 * The Game Boy example of Archivo ▸ Ejemplos: «Una CPU que saluda». A Núcleo Game Boy (SM83) with a ROM, a RAM and a
 * Terminal on its bus, one clock, and a program of our own that writes «HOLA» to the Terminal through a subroutine
 * (so a CALL's return address shows in the RAM's stack) and then counts from 0 to 9.
 *
 * <p>The address map is decoded from A15–A14 by a bit selector (group 7 of the 2-bit groups of A) and a 2-to-4
 * decoder: 0000–3FFF the ROM (Y0), 4000–7FFF nobody (Y1: a read there stops the core, as on a board without that
 * chip), 8000–BFFF the Terminal (Y2 and WR), C000–FFFF the RAM (Y3). The ROM and the RAM are 64 K words so their
 * address pins take the whole bus; their chip selects do the decoding. The select lines, A, DO, WR and CLK travel by
 * tunnels. Boxes: Núcleo 58 x 33 at (24,14); ROM, RAM 14 x 12 at (150,14) and (150,42); Terminal 8 rows x 24 columns,
 * 26 x 20, at (190,36).
 */
public final class GameBoyExamples {

    /** The program, hex bytes from 0000, 0030 and 0040: see {@link #SOURCE} for what they are. */
    /** The core's pins by their position in the part (CLK 0, RST 1, DI 2, IRQ 3, DMA 4, A 5, DO 6, RD 7, WR 8). */
    private static final int CORE_ADDRESS = 5;
    private static final int CORE_DATA_OUT = 6;
    private static final int CORE_WRITE = 8;

    private static final int[] MAIN_PROGRAM = {
        0x31, 0xFE, 0xFF,       // 0000  LD SP,FFFE
        0x21, 0x40, 0x00,       // 0003  LD HL,0040
        0x2A,                   // 0006  loop: LD A,(HL+)
        0xB7,                   // 0007  OR A
        0x28, 0x05,             // 0008  JR Z,count
        0xCD, 0x30, 0x00,       // 000A  CALL putc
        0x18, 0xF7,             // 000D  JR loop
        0x06, 0x30,             // 000F  count: LD B,'0'
        0x78,                   // 0011  next: LD A,B
        0xEA, 0x00, 0xC0,       // 0012  LD (C000),A
        0xCD, 0x30, 0x00,       // 0015  CALL putc
        0x04,                   // 0018  INC B
        0x78,                   // 0019  LD A,B
        0xFE, 0x3A,             // 001A  CP ':'
        0x20, 0xF3,             // 001C  JR NZ,next
        0x76,                   // 001E  HALT
        0x18, 0xFD};            // 001F  JR $-1 (back to the HALT)
    private static final int[] PUTC = {0xEA, 0x00, 0x80, 0xC9};
    private static final int[] MESSAGE = {'H', 'O', 'L', 'A', 0x0D, 0x0A, 0x00};
    private static final int PUTC_ADDRESS = 0x30;
    private static final int MESSAGE_ADDRESS = 0x40;
    private static final int HALF_PERIOD = 250;
    private static final int MEMORY_WORDS = 65_536;

    /** The program as the example's note shows it: the source the bytes above were assembled from by hand. */
    static final String SOURCE = String.join("\n",
            "0000  31 FE FF    LD SP,FFFE   ; the stack grows down from the top of the RAM",
            "0003  21 40 00    LD HL,0040   ; HL points at the text",
            "0006  2A          loop: LD A,(HL+)   ; next character",
            "0007  B7          OR A         ; the 00 that ends the text?",
            "0008  28 05      JR Z,count   ; yes: go count",
            "000A  CD 30 00    CALL putc    ; no: write it (pushes 000D on the stack)",
            "000D  18 F7      JR loop",
            "000F  06 30      count: LD B,'0'",
            "0011  78          next: LD A,B",
            "0012  EA 00 C0    LD (C000),A  ; the counter lives in the RAM too",
            "0015  CD 30 00    CALL putc    ; (pushes 0018)",
            "0018  04          INC B",
            "0019  78          LD A,B",
            "001A  FE 3A      CP ':'       ; after '9'",
            "001C  20 F3      JR NZ,next",
            "001E  76          HALT         ; done: HALT lights up",
            "001F  18 FD      JR $-1",
            "0030  EA 00 80    putc: LD (8000),A  ; any write to 8000 is a byte for the Terminal",
            "0033  C9          RET",
            "0040  'HOLA' 0D 0A 00");

    private GameBoyExamples() {
    }

    /** The ROM's contents: the program from 0000, {@code putc} at 0030 and the text at 0040. */
    static MemoryContents programContents() {
        MemoryContents contents = MemoryContents.empty();
        contents = place(contents, 0, MAIN_PROGRAM);
        contents = place(contents, PUTC_ADDRESS, PUTC);
        return place(contents, MESSAGE_ADDRESS, MESSAGE);
    }

    private static MemoryContents place(MemoryContents contents, int address, int[] bytes) {
        MemoryContents result = contents;
        for (int index = 0; index < bytes.length; index++) {
            result = result.with(address + index, bytes[index]);
        }
        return result;
    }

    private static Component entrance(CircuitBuilder builder, GridPoint pin, Rotation rotation, String name,
                                      int color) {
        return builder.placeByPin(TUNNEL_ENTRANCE, pin, 0, rotation, Map.of("name", name, "color", color), "");
    }

    private static Component exit(CircuitBuilder builder, GridPoint pin, Rotation rotation, String name) {
        return builder.placeByPin(TUNNEL_EXIT, pin, 0, rotation, Map.of("name", name), "");
    }

    static CircuitBuilder greetingCpu() {
        CircuitBuilder builder = new CircuitBuilder("Una CPU que saluda");
        Component clock = builder.placeByPin(CLOCK, new GridPoint(14, 18), 0, Rotation.R0,
                Map.of("time-up", HALF_PERIOD, "time-down", HALF_PERIOD), "Reloj");
        Component reset = builder.placeByPin(SWITCH, new GridPoint(20, 24), 0, Rotation.R0,
                Map.of("value", "0"), "Reinicio");
        Component core = builder.placeByBox(GAME_BOY_CORE, 24, 14, Rotation.R0, Map.of(), "Núcleo");
        Component rom = builder.placeByBox(ROM, 150, 14, Rotation.R0,
                Map.of(MemoryTypes.WORDS, String.valueOf(MEMORY_WORDS), MemoryTypes.WIDTH, 8,
                        MemoryTypes.CONTENTS, programContents().encode()),
                "ROM");
        Component ram = builder.placeByBox(RAM, 150, 42, Rotation.R0,
                Map.of(MemoryTypes.WORDS, String.valueOf(MEMORY_WORDS), MemoryTypes.WIDTH, 8,
                        StandardParameters.EDGE.name(), StandardParameters.RISING),
                "RAM");
        Component terminal = builder.placeByPin(TERMINAL, new GridPoint(190, 39), 0, Rotation.R0,
                Map.of(TerminalTypes.ROWS, 8, TerminalTypes.COLUMNS, 24), "Terminal");
        Component selector = builder.placeByPin(
                WiringTypes.BIT_SELECTOR, new GridPoint(96, 31), 0,
                Rotation.R0, Map.of(WiringTypes.INPUT_WIDTH, 16,
                        WiringTypes.OUTPUT_WIDTH, 2), "");
        Component group = builder.placeByPin(CONSTANT, new GridPoint(99, 40), 0, Rotation.R0,
                Map.of(WIDTH, 3, "value", "7"), "");
        Component decoder = builder.placeByPin(DECODER, new GridPoint(106, 31), 0, Rotation.R0, Map.of(),
                "Decodificador");
        Component write = builder.placeByPin(AND, new GridPoint(126, 34), 0, Rotation.R0, Map.of(), "");

        // The clock to the core, and its tunnel «CLK» up from the middle of that wire.
        builder.route(new GridPoint(14, 18), new GridPoint(24, 18));
        builder.link(clock, 0, core, 0);
        Component clockEntrance = entrance(builder, new GridPoint(19, 12), Rotation.R270, "CLK", 0);
        builder.route(new GridPoint(19, 18), new GridPoint(19, 12));
        builder.link(clock, 0, clockEntrance, 0);
        builder.route(new GridPoint(20, 24), new GridPoint(24, 24));
        builder.link(reset, 0, core, 1);

        // A to the ROM, with a branch to the selector and a tunnel «A» for the RAM.
        builder.route(new GridPoint(82, 18), new GridPoint(150, 18));
        builder.link(core, CORE_ADDRESS, rom, 0);
        builder.route(new GridPoint(94, 18), new GridPoint(94, 31), new GridPoint(96, 31));
        builder.link(core, CORE_ADDRESS, selector, 0);
        Component addressEntrance = entrance(builder, new GridPoint(128, 21), Rotation.R90, "A", 1);
        builder.route(new GridPoint(128, 18), new GridPoint(128, 21));
        builder.link(core, CORE_ADDRESS, addressEntrance, 0);
        Component addressExit = exit(builder, new GridPoint(146, 46), Rotation.R0, "A");
        builder.route(new GridPoint(146, 46), new GridPoint(150, 46));
        builder.link(addressEntrance, 0, addressExit, 0);
        builder.link(addressExit, 0, ram, 0);

        // DO and WR leave through tunnels too.
        Component dataEntrance = entrance(builder, new GridPoint(84, 24), Rotation.R0, "DO", 2);
        builder.route(new GridPoint(82, 24), new GridPoint(84, 24));
        builder.link(core, CORE_DATA_OUT, dataEntrance, 0);
        Component ramData = exit(builder, new GridPoint(146, 48), Rotation.R0, "DO");
        builder.route(new GridPoint(146, 48), new GridPoint(150, 48));
        builder.link(dataEntrance, 0, ramData, 0);
        builder.link(ramData, 0, ram, 1);
        Component terminalData = exit(builder, new GridPoint(186, 39), Rotation.R0, "DO");
        builder.route(new GridPoint(186, 39), new GridPoint(190, 39));
        builder.link(dataEntrance, 0, terminalData, 0);
        builder.link(terminalData, 0, terminal, 0);
        Component writeEntrance = entrance(builder, new GridPoint(84, 34), Rotation.R0, "WR", 3);
        builder.route(new GridPoint(82, 34), new GridPoint(84, 34));
        builder.link(core, CORE_WRITE, writeEntrance, 0);
        Component ramWrite = exit(builder, new GridPoint(155, 58), Rotation.R270, "WR");
        builder.route(new GridPoint(155, 54), new GridPoint(155, 58));
        builder.link(writeEntrance, 0, ramWrite, 0);
        builder.link(ramWrite, 0, ram, 2);
        Component gateWrite = exit(builder, new GridPoint(124, 38), Rotation.R0, "WR");
        builder.route(new GridPoint(124, 38), new GridPoint(126, 38));
        builder.link(writeEntrance, 0, gateWrite, 0);
        builder.link(gateWrite, 0, write, 1);

        // A15-A14 (group 7 of A) to the decoder.
        builder.route(new GridPoint(99, 40), new GridPoint(99, 34));
        builder.link(group, 0, selector, 1);
        builder.route(new GridPoint(102, 31), new GridPoint(106, 31));
        builder.link(selector, 2, decoder, 0);

        // Y0 selects the ROM, Y3 the RAM and Y2 with WR the Terminal.
        Component romEntrance = entrance(builder, new GridPoint(114, 30), Rotation.R0, "ROM", 4);
        builder.route(new GridPoint(112, 30), new GridPoint(114, 30));
        builder.link(decoder, 2, romEntrance, 0);
        Component romExit = exit(builder, new GridPoint(157, 30), Rotation.R270, "ROM");
        builder.route(new GridPoint(157, 26), new GridPoint(157, 30));
        builder.link(romEntrance, 0, romExit, 0);
        builder.link(romExit, 0, rom, 1);
        Component ramEntrance = entrance(builder, new GridPoint(114, 36), Rotation.R0, "RAM", 5);
        builder.route(new GridPoint(112, 36), new GridPoint(114, 36));
        builder.link(decoder, 5, ramEntrance, 0);
        Component ramExit = exit(builder, new GridPoint(157, 58), Rotation.R270, "RAM");
        builder.route(new GridPoint(157, 54), new GridPoint(157, 58));
        builder.link(ramEntrance, 0, ramExit, 0);
        builder.link(ramExit, 0, ram, 3);
        builder.route(new GridPoint(112, 34), new GridPoint(126, 34));
        builder.link(decoder, 4, write, 0);
        Component terminalEntrance = entrance(builder, new GridPoint(132, 36), Rotation.R0, "TERM", 6);
        builder.route(new GridPoint(130, 36), new GridPoint(132, 36));
        builder.link(write, 2, terminalEntrance, 0);
        Component terminalExit = exit(builder, new GridPoint(194, 60), Rotation.R270, "TERM");
        builder.route(new GridPoint(194, 56), new GridPoint(194, 60));
        builder.link(terminalEntrance, 0, terminalExit, 0);
        builder.link(terminalExit, 0, terminal, 2);

        // The clock reaches the RAM and the Terminal by its tunnel.
        Component ramClock = exit(builder, new GridPoint(159, 58), Rotation.R270, "CLK");
        builder.route(new GridPoint(159, 54), new GridPoint(159, 58));
        builder.link(clockEntrance, 0, ramClock, 0);
        builder.link(ramClock, 0, ram, 4);
        Component terminalClock = exit(builder, new GridPoint(192, 60), Rotation.R270, "CLK");
        builder.route(new GridPoint(192, 56), new GridPoint(192, 60));
        builder.link(clockEntrance, 0, terminalClock, 0);
        builder.link(terminalClock, 0, terminal, 1);

        // What the ROM and the RAM answer goes back to the core's DI, round the bottom.
        builder.route(new GridPoint(164, 18), new GridPoint(168, 18));
        builder.route(new GridPoint(164, 46), new GridPoint(168, 46));
        builder.route(new GridPoint(168, 18), new GridPoint(168, 88), new GridPoint(10, 88), new GridPoint(10, 32),
                new GridPoint(24, 32));
        builder.link(rom, 2, core, 2);
        builder.link(ram, 5, core, 2);

        builder.text(2, 0, "Una CPU que saluda");
        builder.text(2, 91,
                "Prueba: pon a correr el reloj: el núcleo lee su programa de la ROM, escribe «HOLA» en la Terminal "
                + "y cuenta de 0 a 9; al terminar se detiene (HALT).");
        builder.text(2, 94, "Mapa de direcciones (lo decide el decodificador con A15 y A14):\n"
                + "0000-3FFF  ROM (el programa)\n"
                + "4000-7FFF  nadie responde: leer ahí detiene el núcleo\n"
                + "8000-BFFF  Terminal (escribir un byte ahí lo muestra)\n"
                + "C000-FFFF  RAM (el contador en C000, la pila abajo de FFFF)\n\n"
                + "«Reinicio» en 1 devuelve el núcleo al inicio (el PC en 0000).\n"
                + "Mira en la RAM, con el mapa de memoria, cómo cada CALL deja\n"
                + "su dirección de retorno en la pila (FFFD y FFFC).");
        builder.text(80, 94, "Programa (ensamblado a mano; está en la ROM):\n" + SOURCE);
        return builder;
    }
}
