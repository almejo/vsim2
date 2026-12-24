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
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CLOCK;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CPU_6502;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.DECODER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.PUSH_BUTTON;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.RAM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.ROM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.SWITCH;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TERMINAL;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

/**
 * «Un computador con 6502» (Archivo ▸ Ejemplos): a CPU 6502 with a ROM, a RAM and a Terminal on one address bus and one
 * data bus, every wire in sight, and a program of our own that writes «HOLA MUNDO» and then counts the times a button
 * is pressed. The button is on NMIB, which acts when it falls: one press counts once however long it lasts.
 *
 * <p>A15 and A14 choose who answers: 0000–3FFF the RAM (Y0), 4000–7FFF the Terminal, written only (Y1 and W), 8000–FFFF
 * the ROM (Y2 or Y3). The memories take the whole bus, so their chip selects do the decoding. The address bus runs over
 * the memories' left side, the data bus round the bottom to their right, and the control wires in lanes between them.
 */
public final class Cpu6502Example {

    /** The CPU's pins by their position in the part. */
    private static final int PHI2 = 0;
    private static final int RESET = 1;
    private static final int INTERRUPT = 2;
    private static final int NON_MASKABLE = 3;
    private static final int READY = 4;
    private static final int ADDRESS = 5;
    private static final int DATA = 6;
    private static final int READ_WRITE = 7;

    private static final int[] START = {
        0xA2, 0xFF,             // 8000         LDX #$FF
        0x9A,                   // 8002         TXS
        0x64, 0x10,             // 8003         STZ $10
        0xA2, 0x00,             // 8005         LDX #$00
        0xBD, 0x40, 0x80,       // 8007  loop:  LDA $8040,X
        0xF0, 0x06,             // 800A         BEQ wait
        0x20, 0x38, 0x80,       // 800C         JSR putc
        0xE8,                   // 800F         INX
        0x80, 0xF5,             // 8010         BRA loop
        0xCB,                   // 8012  wait:  WAI
        0x80, 0xFD};            // 8013         BRA wait
    private static final int[] PRESSED = {
        0x48,                   // 8020  press: PHA
        0xE6, 0x10,             // 8021         INC $10
        0xA5, 0x10,             // 8023         LDA $10
        0xC9, 0x0A,             // 8025         CMP #$0A
        0xD0, 0x04,             // 8027         BNE digit
        0x64, 0x10,             // 8029         STZ $10
        0xA9, 0x00,             // 802B         LDA #$00
        0x09, 0x30,             // 802D  digit: ORA #$30
        0x20, 0x38, 0x80,       // 802F         JSR putc
        0x68,                   // 8032         PLA
        0x40};                  // 8033         RTI
    private static final int[] PUTC = {0x8D, 0x00, 0x40, 0x60};
    private static final int[] MESSAGE = {'H', 'O', 'L', 'A', ' ', 'M', 'U', 'N', 'D', 'O', 0x0D, 0x0A, 0x00};
    /** Where NMIB, RESB and IRQB go: the button, the start and, as nobody uses it, the start again. */
    private static final int[] VECTORS = {0x20, 0x80, 0x00, 0x80, 0x00, 0x80};
    private static final int START_ADDRESS = 0x8000;
    private static final int PRESSED_ADDRESS = 0x8020;
    private static final int PUTC_ADDRESS = 0x8038;
    private static final int MESSAGE_ADDRESS = 0x8040;
    private static final int VECTORS_ADDRESS = 0xFFFA;
    private static final int HALF_PERIOD = 250;
    private static final String MEMORY_WORDS = "65536";

    /** The program as the example's note shows it: the source the bytes above were assembled from by hand. */
    static final String SOURCE = String.join("\n",
            "8000  A2 FF     LDX #$FF",
            "8002  9A        TXS          ; la pila parte en 01FF",
            "8003  64 10     STZ $10      ; la cuenta, en la RAM",
            "8005  A2 00     LDX #$00",
            "8007  BD 40 80  loop: LDA $8040,X  ; una letra",
            "800A  F0 06     BEQ wait     ; un 00 termina el texto",
            "800C  20 38 80  JSR putc     ; guarda 800E en la pila",
            "800F  E8        INX",
            "8010  80 F5     BRA loop",
            "8012  CB        wait: WAI    ; duerme hasta el botón",
            "8013  80 FD     BRA wait",
            "8020  48        press: PHA   ; aquí llega NMIB",
            "8021  E6 10     INC $10",
            "8023  A5 10     LDA $10",
            "8025  C9 0A     CMP #$0A     ; ¿llegó a 10?",
            "8027  D0 04     BNE digit",
            "8029  64 10     STZ $10      ; vuelve a 0",
            "802B  A9 00     LDA #$00",
            "802D  09 30     digit: ORA #$30  ; de número a letra",
            "802F  20 38 80  JSR putc",
            "8032  68        PLA",
            "8033  40        RTI          ; sigue donde estaba",
            "8038  8D 00 40  putc: STA $4000  ; a la Terminal",
            "803B  60        RTS",
            "8040  'HOLA MUNDO' 0D 0A 00",
            "FFFA  20 80  00 80  00 80   ; NMIB, RESB, IRQB");

    private Cpu6502Example() {
    }

    /** The ROM's contents: the program, the text and the three addresses the CPU looks for at the top. */
    static MemoryContents programContents() {
        MemoryContents contents = place(MemoryContents.empty(), START_ADDRESS, START);
        contents = place(contents, PRESSED_ADDRESS, PRESSED);
        contents = place(contents, PUTC_ADDRESS, PUTC);
        contents = place(contents, MESSAGE_ADDRESS, MESSAGE);
        return place(contents, VECTORS_ADDRESS, VECTORS);
    }

    private static MemoryContents place(MemoryContents contents, int address, int[] bytes) {
        MemoryContents result = contents;
        for (int index = 0; index < bytes.length; index++) {
            result = result.with(address + index, bytes[index]);
        }
        return result;
    }

    private static GridPoint at(int x, int y) {
        return new GridPoint(x, y);
    }

    private static Component not(CircuitBuilder builder, GridPoint input) {
        return builder.placeByPin(BUFFER, input, 0, Rotation.R0, Map.of(NEGATE, true), "");
    }

    static CircuitBuilder computer() {
        CircuitBuilder builder = new CircuitBuilder("Un computador con 6502");
        Component cpu = builder.placeByBox(CPU_6502, 40, 20, Rotation.R0, Map.of(), "CPU");
        Component rom = builder.placeByBox(ROM, 150, 20, Rotation.R0, Map.of(MemoryTypes.WORDS, MEMORY_WORDS,
                MemoryTypes.CONTENTS, programContents().encode()), "ROM");
        Component ram = builder.placeByBox(RAM, 150, 50, Rotation.R0, Map.of(MemoryTypes.WORDS, MEMORY_WORDS,
                MemoryTypes.DATA, MemoryTypes.DATA_SHARED), "RAM");
        Component terminal = builder.placeByPin(TERMINAL, at(190, 39), 0, Rotation.R0, Map.of(TerminalTypes.ROWS, 8,
                TerminalTypes.COLUMNS, 24, StandardParameters.EDGE.name(), StandardParameters.FALLING), "Terminal");
        inputs(builder, cpu);
        clock(builder, cpu, ram, terminal);
        addressAndData(builder, cpu, rom, ram, terminal);
        control(builder, cpu, rom, ram, terminal);
        explain(builder);
        return builder;
    }

    /** The reset's switch, the button through a NOT to NMIB, and a 1 for the two inputs nobody uses. */
    private static void inputs(CircuitBuilder builder, Component cpu) {
        Component reset = builder.placeByPin(SWITCH, at(30, 30), 0, Rotation.R0, Map.of("value", "1"), "Reinicio");
        builder.route(at(30, 30), at(40, 30));
        builder.link(reset, 0, cpu, RESET);
        Component button = builder.placeByPin(PUSH_BUTTON, at(16, 41), 0, Rotation.R0, Map.of(), "Botón");
        Component inverter = not(builder, at(22, 41));
        builder.route(at(16, 41), at(22, 41));
        builder.link(button, 0, inverter, 0);
        builder.route(at(26, 41), at(40, 41));
        builder.link(inverter, 1, cpu, NON_MASKABLE);
        Component one = builder.placeByPin(CONSTANT, at(30, 46), 0, Rotation.R0, Map.of(WIDTH, 1, "value", "1"), "");
        builder.route(at(30, 46), at(40, 46));
        builder.route(at(38, 46), at(38, 36), at(40, 36));
        builder.link(one, 0, cpu, READY);
        builder.link(one, 0, cpu, INTERRUPT);
    }

    private static void clock(CircuitBuilder builder, Component cpu, Component ram, Component terminal) {
        Component clock = builder.placeByPin(CLOCK, at(30, 24), 0, Rotation.R0,
                Map.of("time-up", HALF_PERIOD, "time-down", HALF_PERIOD), "Reloj");
        builder.route(at(30, 24), at(40, 24));
        builder.route(at(36, 24), at(36, 76), at(192, 76), at(192, 56));
        builder.route(at(159, 76), at(159, 62));
        builder.link(clock, 0, cpu, PHI2);
        builder.link(clock, 0, ram, 4);
        builder.link(clock, 0, terminal, 1);
    }

    private static void addressAndData(CircuitBuilder builder, Component cpu, Component rom, Component ram,
                                       Component terminal) {
        builder.route(at(98, 24), at(150, 24));
        builder.route(at(142, 24), at(142, 54), at(150, 54));
        builder.link(cpu, ADDRESS, rom, 0);
        builder.link(cpu, ADDRESS, ram, 0);
        builder.route(at(98, 30), at(102, 30), at(102, 80), at(174, 80), at(174, 24), at(164, 24));
        builder.route(at(149, 80), at(149, 56), at(150, 56));
        builder.route(at(174, 39), at(190, 39));
        builder.link(cpu, DATA, rom, 2);
        builder.link(cpu, DATA, ram, 1);
        builder.link(cpu, DATA, terminal, 0);
    }

    /** RWB turned into a write that is 1, and A15–A14 into who answers. */
    private static void control(CircuitBuilder builder, Component cpu, Component rom, Component ram,
                                Component terminal) {
        Component write = not(builder, at(112, 38));
        builder.route(at(98, 38), at(112, 38));
        builder.link(cpu, READ_WRITE, write, 0);
        builder.route(at(116, 38), at(144, 38), at(144, 66), at(155, 66), at(155, 62));
        builder.link(write, 1, ram, 2);
        Component selector = builder.placeByPin(WiringTypes.BIT_SELECTOR, at(108, 50), 0, Rotation.R0,
                Map.of(WiringTypes.INPUT_WIDTH, 16, WiringTypes.OUTPUT_WIDTH, 2), "");
        builder.route(at(106, 24), at(106, 50), at(108, 50));
        builder.link(cpu, ADDRESS, selector, 0);
        Component group = builder.placeByPin(CONSTANT, at(111, 60), 0, Rotation.R0, Map.of(WIDTH, 3, "value", "7"),
                "");
        builder.route(at(111, 60), at(111, 53));
        builder.link(group, 0, selector, 1);
        Component decoder = builder.placeByPin(DECODER, at(118, 50), 0, Rotation.R0, Map.of(), "Decodificador");
        builder.route(at(114, 50), at(118, 50));
        builder.link(selector, 2, decoder, 0);
        builder.route(at(124, 49), at(146, 49), at(146, 68), at(157, 68), at(157, 62));
        builder.link(decoder, 2, ram, 3);
        Component terminalWrite = builder.placeByPin(AND, at(130, 43), 0, Rotation.R0, Map.of(), "");
        builder.route(at(128, 38), at(128, 43), at(130, 43));
        builder.link(write, 1, terminalWrite, 0);
        builder.route(at(124, 51), at(126, 51), at(126, 47), at(130, 47));
        builder.link(decoder, 3, terminalWrite, 1);
        builder.route(at(134, 45), at(148, 45), at(148, 72), at(194, 72), at(194, 56));
        builder.link(terminalWrite, 2, terminal, 2);
        Component romSelect = builder.placeByPin(OR, at(130, 53), 0, Rotation.R0, Map.of(), "");
        builder.route(at(124, 53), at(130, 53));
        builder.link(decoder, 4, romSelect, 0);
        builder.route(at(124, 55), at(127, 55), at(127, 57), at(130, 57));
        builder.link(decoder, 5, romSelect, 1);
        builder.route(at(134, 55), at(138, 55), at(138, 36), at(157, 36), at(157, 32));
        builder.link(romSelect, 2, rom, 1);
    }

    private static void explain(CircuitBuilder builder) {
        builder.text(8, 4, "Un computador con 6502");
        builder.text(8, 88, "Prueba: pon a correr el reloj: la CPU lee su programa de la ROM y escribe «HOLA MUNDO» en "
                + "la Terminal; después, cada vez que aprietas «Botón» cuenta uno más.");
        builder.text(8, 93, "Quién responde (lo deciden A15 y A14 en el decodificador):\n"
                + "0000-3FFF  RAM (la cuenta en 0010, la pila bajo 01FF)\n"
                + "4000-7FFF  Terminal (solo para escribir)\n"
                + "8000-FFFF  ROM (el programa y, arriba, dónde partir)\n\n"
                + "Un solo bus de datos: la CPU lo maneja solo al escribir\n"
                + "y mientras el reloj está en 1; al leer responde una memoria.\n\n"
                + "«Reinicio» en 0 detiene la CPU; al volver a 1 parte en la\n"
                + "dirección que hay en FFFC. El botón entra por NMIB, que actúa\n"
                + "al bajar: por eso cada apretón cuenta una sola vez.");
        builder.text(90, 93, "Programa (ensamblado a mano; está en la ROM):\n" + SOURCE);
    }
}
