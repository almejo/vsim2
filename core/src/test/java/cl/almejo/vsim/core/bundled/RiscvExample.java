package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;

import java.util.Map;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUS_JOINER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUS_SPLITTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CLOCK;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.COMPARATOR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.COUNTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.DECODER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.MUX;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.PUSH_BUTTON;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.RAM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.REGISTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.RISCV_CORE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.ROM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.UART_16550;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

/**
 * «Un computador con RISC-V» (Archivo ▸ Ejemplos): a CPU RISC-V with 64 MB of RAM, a small ROM that starts it, a UART
 * 16550 as its console and a timer made of counters, every wire in sight. It greets with a program of our own, and
 * it is enough of a computer for Linux: its note says how to download it and load it in the same RAM.
 * VSim brings no Linux.
 *
 * <p>The address decides who answers: bit 31 the RAM (80000000), bits 28 and 24 the console (10000000) or the timer
 * (11000000), none of them the ROM (0). The timer has the registers of a CLINT that Linux uses: the time, its alarm
 * (32 bits of each) and the software interrupt.
 */
public final class RiscvExample {

    static final String RAM_NAME = "Memoria (64 MB)";
    static final String CONSOLE_NAME = "Consola";
    /** The clock of the example: 20 up, 20 down, enough for the longest way through the gates. */
    static final int HALF_PERIOD = 20;
    private static final int WORD_BITS = 32;

    private final CircuitBuilder builder = new CircuitBuilder("Un computador con RISC-V");
    private final Component cpu = place(RISCV_CORE, 40, 20, Map.of(), "CPU");
    private final Component ram = place(RAM, 160, 21, Map.of(MemoryTypes.WORDS, "16777216", WIDTH, WORD_BITS,
            MemoryTypes.BYTE_WRITES, MemoryTypes.BYTE_WRITES_YES, MemoryTypes.CONTENTS,
            RiscvExampleProgram.ram().encode()), RAM_NAME);
    private final Component rom = place(ROM, 220, 43, Map.of(MemoryTypes.WORDS, "512", WIDTH, WORD_BITS,
            MemoryTypes.CONTENTS, RiscvExampleProgram.rom().encode()), "Arranque");
    private final Component console = place(UART_16550, 180, 60, Map.of("register-stride", "4",
            "backspace-sends", "del", "arrows-as-sequences", true), CONSOLE_NAME);
    private final Component decoder = place(DECODER, 134, 74, Map.of("inputBits", 2), "Decodificador");
    private final Component answer = place(MUX, 320, 21, Map.of(WIDTH, WORD_BITS, "inputs", "4"), "Quién responde");
    private final Component time = place(COUNTER, 200, 134, Map.of(WIDTH, WORD_BITS), "Tiempo");
    private final Component alarm = place(REGISTER, 200, 152, Map.of(WIDTH, WORD_BITS), "Alarma");
    private final Component notice = place(REGISTER, 200, 166, Map.of(WIDTH, 1), "Aviso por programa");
    private final Component divider = place(COUNTER, 170, 134, Map.of(WIDTH, 4), "Divide por 16");

    private RiscvExample() {
    }

    static CircuitBuilder computer() {
        RiscvExample example = new RiscvExample();
        example.clockAndReset();
        example.memories();
        example.console();
        example.timerWrites();
        example.timer();
        example.explain();
        return example.builder;
    }

    private Component place(String typeId, int left, int top, Map<String, Object> parameters, String label) {
        return builder.placeByBox(typeId, left, top, Rotation.R0, parameters, label);
    }

    /** The bits {@code groups} of a bus, taken at the point ({@code x}, {@code y}) of it. */
    private Component take(int x, int y, int width, String groups) {
        return place(BUS_SPLITTER, x, y, Map.of(WIDTH, width, "groups", groups), "");
    }

    private Component not(int x, int y) {
        return place(BUFFER, x, y, Map.of(NEGATE, true), "");
    }

    /** A wire through the points given as x, y, x, y… */
    private void wire(int... coordinates) {
        GridPoint[] points = new GridPoint[coordinates.length / 2];
        for (int index = 0; index < points.length; index++) {
            points[index] = new GridPoint(coordinates[2 * index], coordinates[2 * index + 1]);
        }
        builder.route(points);
    }

    private void join(Component first, String firstPin, Component second, String secondPin) {
        builder.link(first, pin(first, firstPin), second, pin(second, secondPin));
    }

    private int pin(Component component, String name) {
        return builder.registry().typeOf(component).pinIndexOf(name).orElseThrow();
    }

    private void clockAndReset() {
        Component clock = place(CLOCK, 28, 22, Map.of("time-up", HALF_PERIOD, "time-down", HALF_PERIOD), "Reloj");
        wire(30, 24, 32, 24);
        wire(32, 24, 40, 24);
        wire(32, 24, 32, 120, 156, 120);
        wire(156, 120, 182, 120, 182, 112);
        wire(156, 120, 156, 44, 171, 44, 171, 33);
        wire(156, 120, 156, 143);
        wire(156, 143, 180, 143);
        wire(180, 143, 180, 141);
        wire(180, 143, 210, 143, 210, 141);
        wire(156, 143, 156, 159);
        wire(156, 159, 210, 159, 210, 157);
        wire(156, 159, 156, 173, 210, 173, 210, 170);
        for (Component clocked : new Component[]{cpu, ram, console, divider, time, alarm, notice}) {
            join(clock, "out", clocked, "CLK");
        }
        Component reset = place(PUSH_BUTTON, 22, 32, Map.of(), "Reset");
        wire(26, 33, 28, 33);
        wire(28, 33, 40, 33);
        wire(28, 33, 28, 122, 188, 122, 188, 112);
        join(reset, "out", cpu, "RST");
        join(reset, "out", console, "CLR");
    }

    /** The RAM and the ROM, and the two choices that end in the CPU's DI. */
    private void memories() {
        Component ramAddress = take(124, 24, WORD_BITS, "2-25|31");
        wire(116, 24, 120, 24);
        wire(120, 24, 124, 24);
        wire(128, 25, 160, 25);
        join(cpu, "A", ramAddress, "bus");
        join(ramAddress, "b2-25", ram, "A");
        wire(116, 35, 126, 35);
        wire(126, 35, 152, 35, 152, 27, 160, 27);
        join(cpu, "DO", ram, "D");
        wire(116, 56, 146, 56);
        wire(146, 56, 167, 56, 167, 33);
        join(cpu, "WR", ram, "WE");
        Component romAddress = take(120, 50, WORD_BITS, "2-10");
        wire(120, 24, 120, 50);
        wire(124, 51, 200, 51, 200, 47, 220, 47);
        join(cpu, "A", romAddress, "bus");
        join(romAddress, "b2-10", rom, "A");
        Component memory = place(MUX, 296, 20, Map.of(WIDTH, WORD_BITS), "RAM o ROM");
        wire(128, 27, 132, 27, 132, 40, 169, 40);
        wire(169, 40, 169, 33);
        wire(169, 40, 299, 40, 299, 28);
        join(ramAddress, "b31", ram, "CS");
        join(ramAddress, "b31", memory, "S");
        wire(178, 25, 296, 25);
        wire(238, 47, 286, 47, 286, 23, 296, 23);
        join(ram, "Q", memory, "D1");
        join(rom, "Q", memory, "D0");
        wire(302, 24, 318, 24);
        wire(318, 24, 320, 24);
        wire(318, 24, 318, 26, 320, 26);
        join(memory, "Y", answer, "D0");
        join(memory, "Y", answer, "D1");
        wire(326, 25, 330, 25, 330, 8, 34, 8, 34, 41, 40, 41);
        join(answer, "Y", cpu, "DI");
    }

    /** The UART, one register in each word, and the decoder that says when the address is its. */
    private void console() {
        Component register = take(120, 63, WORD_BITS, "2-4");
        wire(120, 50, 120, 63);
        wire(123, 64, 180, 64);
        join(cpu, "A", register, "bus");
        join(register, "b2-4", console, "A");
        Component letter = take(126, 65, WORD_BITS, "0-7");
        wire(126, 35, 126, 65);
        wire(129, 66, 180, 66);
        join(cpu, "DO", letter, "bus");
        join(letter, "b0-7", console, "D");
        Component device = take(120, 76, WORD_BITS, "24,28");
        wire(120, 63, 120, 76);
        wire(124, 77, 128, 77);
        wire(128, 77, 134, 77);
        wire(128, 77, 128, 118, 323, 118, 323, 33);
        join(cpu, "A", device, "bus");
        join(device, "b24,28", decoder, "A");
        join(device, "b24,28", answer, "S");
        wire(140, 80, 150, 80, 150, 68, 180, 68);
        join(decoder, "Y2", console, "CS");
        wire(116, 46, 118, 46, 118, 114, 184, 114, 184, 112);
        join(cpu, "RD", console, "RD");
        Component zeros = place(CONSTANT, 288, 65, Map.of(WIDTH, 24, "value", "0"), "");
        Component read = place(BUS_JOINER, 302, 63, Map.of(WIDTH, WORD_BITS, "groups", "0-7|8-31"), "");
        wire(281, 64, 302, 64);
        wire(298, 66, 302, 66);
        wire(306, 63, 310, 63, 310, 28, 320, 28);
        join(console, "Q", read, "b0-7");
        join(zeros, "out", read, "b8-31");
        join(read, "bus", answer, "D2");
    }

    /** Which register a write goes to: the console's, the alarm (bit 14 and not bit 2) or the notice (not bit 14). */
    private void timerWrites() {
        Component write = take(146, 84, 4, "0");
        wire(146, 56, 146, 84);
        wire(148, 85, 152, 85, 152, 116);
        wire(152, 116, 186, 116, 186, 112);
        join(cpu, "WR", write, "bus");
        join(write, "b0", console, "WR");
        Component toAlarm = place(AND, 144, 126, Map.of("inputs", 4), "");
        Component toNotice = place(AND, 144, 136, Map.of("inputs", 3), "");
        wire(152, 116, 138, 116, 138, 126);
        wire(138, 126, 144, 126);
        wire(138, 126, 138, 136, 144, 136);
        join(write, "b0", toAlarm, "in0");
        join(write, "b0", toNotice, "in0");
        wire(140, 82, 142, 82, 142, 127);
        wire(142, 127, 144, 127);
        wire(142, 127, 142, 138, 144, 138);
        join(decoder, "Y3", toAlarm, "in1");
        join(decoder, "Y3", toNotice, "in1");
        Component bit14 = take(120, 127, WORD_BITS, "14");
        Component notBit14 = not(130, 138);
        wire(120, 76, 120, 127);
        wire(122, 128, 136, 128);
        wire(136, 128, 144, 128);
        wire(136, 128, 136, 136, 128, 136, 128, 140, 130, 140);
        wire(134, 140, 144, 140);
        join(cpu, "A", bit14, "bus");
        join(bit14, "b14", toAlarm, "in2");
        join(bit14, "b14", notBit14, "in");
        join(notBit14, "out", toNotice, "in2");
        wire(148, 128, 152, 128, 152, 161, 206, 161, 206, 157);
        join(toAlarm, "out", alarm, "EN");
        wire(148, 138, 150, 138, 150, 175, 206, 175, 206, 170);
        join(toNotice, "out", notice, "EN");
        upperHalf(toAlarm);
    }

    /** Bit 2 of the address: the upper half of the time, which reads 0, and of the alarm, which is not kept. */
    private void upperHalf(Component toAlarm) {
        Component bit2 = take(120, 131, WORD_BITS, "2");
        Component notBit2 = not(128, 130);
        wire(120, 127, 120, 131);
        wire(122, 132, 124, 132);
        wire(124, 132, 128, 132);
        wire(132, 132, 134, 132, 134, 129, 144, 129);
        join(cpu, "A", bit2, "bus");
        join(bit2, "b2", notBit2, "in");
        join(notBit2, "out", toAlarm, "in3");
        Component half = place(MUX, 270, 133, Map.of(WIDTH, WORD_BITS), "Mitad que se lee");
        Component zero = place(CONSTANT, 256, 137, Map.of(WIDTH, WORD_BITS, "value", "0"), "");
        wire(124, 132, 124, 145, 273, 145, 273, 141);
        wire(268, 138, 270, 138);
        wire(276, 137, 314, 137, 314, 30, 320, 30);
        join(bit2, "b2", half, "S");
        join(time, "Q", half, "D0");
        join(zero, "out", half, "D1");
        join(half, "Y", answer, "D3");
    }

    private void timer() {
        wire(182, 139, 190, 139, 190, 144, 206, 144, 206, 141);
        join(divider, "C", time, "EN");
        wire(126, 65, 126, 154);
        wire(126, 154, 200, 154);
        join(cpu, "DO", alarm, "D");
        Component lowest = take(126, 167, WORD_BITS, "0");
        wire(126, 154, 126, 167);
        wire(128, 168, 200, 168);
        join(cpu, "DO", lowest, "bus");
        join(lowest, "b0", notice, "D");
        Component comparator = place(COMPARATOR, 236, 148, Map.of(WIDTH, WORD_BITS), "Comparador");
        wire(212, 136, 228, 136);
        wire(228, 136, 270, 136);
        wire(228, 136, 228, 150, 236, 150);
        wire(212, 154, 236, 154);
        join(time, "Q", comparator, "A");
        join(alarm, "Q", comparator, "B");
        Component reached = not(250, 148);
        wire(244, 150, 250, 150);
        wire(254, 150, 260, 150, 260, 178, 20, 178, 20, 58, 40, 58);
        join(comparator, "A<B", reached, "in");
        join(reached, "out", cpu, "TMR");
        wire(212, 168, 216, 168, 216, 182, 18, 182, 18, 67, 40, 67);
        join(notice, "Q", cpu, "SFT");
    }

    private void explain() {
        builder.text(40, -8, "Un computador con RISC-V");
        builder.text(40, -4, "Prueba: pon a correr la simulación, haz clic en la pantalla de la consola, escribe tu "
                + "nombre y Enter.");
        builder.text(40, 0, "También corre Linux: la nota de abajo a la izquierda dice cómo descargarlo y probarlo.");
        builder.text(8, 190, "Para correr Linux en este mismo computador (VSim no lo trae: se baja aparte):\n\n"
                + "1. Baja linux-6.1.14-rv32nommu-cnl-1.zip (1,5 MB) de\n"
                + "   https://github.com/cnlohr/mini-rv32ima-images (carpeta images)\n"
                + "   y descomprímelo: queda un archivo llamado Image.\n"
                + "2. Doble clic en «Memoria (64 MB)» ▸ «Importar…» ▸ elige Image ▸ «Aceptar».\n"
                + "   Reemplaza al programa que saluda.\n"
                + "3. Pon la velocidad en «Máxima» e inicia la simulación. Los primeros mensajes\n"
                + "   salen en segundos; llegar a «login:» toma varios minutos, con dos ratos\n"
                + "   largos sin mensajes. Deja esta pestaña a la vista mientras parte.\n"
                + "4. Haz clic en la pantalla de la consola, escribe root y Enter (no pide clave).\n"
                + "   Prueba: uname -a   ls /   cat /proc/cpuinfo   echo $((6*7))\n\n"
                + "Para volver al saludo, abre de nuevo el ejemplo.");
        builder.text(8, 218, "Quién responde (lo deciden los bits 31, 28 y 24 de la dirección):\n"
                + "00000000  ROM: parte lo que haya en la RAM y describe el computador a Linux\n"
                + "10000000  Consola: una UART 16550, un registro en cada palabra\n"
                + "11000000  Temporizador: aviso por programa; 11004000 alarma; 1100BFF8 tiempo\n"
                + "80000000  RAM\n\n"
                + "El tiempo sube uno cada 16 ciclos; cuando llega a la alarma, TMR interrumpe a la CPU.\n"
                + "Cuenta en 32 bits: a las 4,8 horas del reloj de Linux vuelve a 0 y hay que reiniciar.");
        builder.text(100, 190, "Programa (ensamblado a mano; está en la RAM):\n" + RiscvExampleProgram.SOURCE);
    }
}
