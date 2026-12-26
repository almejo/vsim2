package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.memory.MemoryContents;

import java.nio.charset.StandardCharsets;

/**
 * What the memories of {@link RiscvExample} hold. The RAM has a program of our own that asks for a name and greets; the
 * ROM, the four instructions that start whatever is in the RAM as a boot loader starts Linux (a0 = the processor's
 * number, a1 = where the device tree is), and that tree.
 */
final class RiscvExampleProgram {

    private static final int BYTES_PER_WORD = 4;
    private static final int HEXADECIMAL = 16;
    /** Where the RAM begins. */
    private static final int RAM_ADDRESS = 0x80000000;
    private static final int GREETING_ADDRESS = 0x100;
    private static final int QUESTION_ADDRESS = 0x120;
    private static final int HELLO_ADDRESS = 0x138;
    private static final int END_ADDRESS = 0x144;
    private static final int ERASE_ADDRESS = 0x148;
    private static final int TREE_ADDRESS = 0x100;

    /** li a0,0; li a1,0x100; lui t0,0x80000; jr t0. */
    private static final int[] BOOT = {0x00000513, 0x10000593, 0x800002B7, 0x00028067};

    /** The program as the example's note shows it, assembled by hand: its first two columns are what the RAM holds. */
    static final String SOURCE = String.join("\n",
            "80000000  10000437         lui s0,0x10000        ; la consola",
            "80000004  800005B7         lui a1,0x80000        ; el saludo",
            "80000008  10058593         addi a1,a1,256",
            "8000000C  094000EF         jal ra,0x800000a0",
            "80000010  800005B7  ask:   lui a1,0x80000        ; la pregunta",
            "80000014  12058593         addi a1,a1,288",
            "80000018  088000EF         jal ra,0x800000a0",
            "8000001C  800014B7         lui s1,0x80001        ; aquí va el nombre",
            "80000020  01442283  read:  lw t0,20(s0)          ; ¿llegó una letra?",
            "80000024  0012F293         andi t0,t0,1",
            "80000028  FE028CE3         beq t0,zero,0x80000020",
            "8000002C  00042503         lw a0,0(s0)           ; sí: léela",
            "80000030  07F00313         addi t1,zero,127      ; ¿es Retroceso?",
            "80000034  02651863         bne a0,t1,0x80000064",
            "80000038  800013B7         lui t2,0x80001",
            "8000003C  FE7482E3         beq s1,t2,0x80000020  ; no hay qué borrar",
            "80000040  FFF48493  erase: addi s1,s1,-1         ; olvida el último byte",
            "80000044  0004C283         lbu t0,0(s1)          ; ¿era parte de una letra",
            "80000048  0C02F293         andi t0,t0,192        ; de varios bytes, como ñ?",
            "8000004C  08000313         addi t1,zero,128",
            "80000050  FE6288E3         beq t0,t1,0x80000040  ; sí: falta otro",
            "80000054  800005B7         lui a1,0x80000        ; borra la letra en la consola",
            "80000058  14858593         addi a1,a1,328",
            "8000005C  044000EF         jal ra,0x800000a0",
            "80000060  FC1FF06F         jal zero,0x80000020",
            "80000064  00A42023  keep:  sw a0,0(s0)           ; muéstrala",
            "80000068  00A48023         sb a0,0(s1)           ; y guárdala",
            "8000006C  00148493         addi s1,s1,1",
            "80000070  00A00313         addi t1,zero,10       ; ¿era Enter?",
            "80000074  FA6516E3         bne a0,t1,0x80000020",
            "80000078  FE048FA3         sb zero,-1(s1)        ; fin del nombre",
            "8000007C  800005B7         lui a1,0x80000        ; «¡Hola, »",
            "80000080  13858593         addi a1,a1,312",
            "80000084  01C000EF         jal ra,0x800000a0",
            "80000088  800015B7         lui a1,0x80001        ; el nombre",
            "8000008C  014000EF         jal ra,0x800000a0",
            "80000090  800005B7         lui a1,0x80000        ; «!»",
            "80000094  14458593         addi a1,a1,324",
            "80000098  008000EF         jal ra,0x800000a0",
            "8000009C  F75FF06F         jal zero,0x80000010   ; otra vez",
            "800000A0  0005C503  print: lbu a0,0(a1)          ; una letra del texto",
            "800000A4  00050E63         beq a0,zero,0x800000c0; un 0 lo termina",
            "800000A8  01442283  wait:  lw t0,20(s0)          ; ¿puede escribir?",
            "800000AC  0202F293         andi t0,t0,32",
            "800000B0  FE028CE3         beq t0,zero,0x800000a8",
            "800000B4  00A42023         sw a0,0(s0)           ; a la consola",
            "800000B8  00158593         addi a1,a1,1",
            "800000BC  FE5FF06F         jal zero,0x800000a0",
            "800000C0  00008067  done:  jalr zero,0(ra)       ; vuelve");

    private RiscvExampleProgram() {
    }

    static MemoryContents ram() {
        MemoryContents contents = MemoryContents.empty();
        for (String line : SOURCE.split("\n")) {
            String[] columns = line.split(" +");
            int address = Integer.parseUnsignedInt(columns[0], HEXADECIMAL) - RAM_ADDRESS;
            contents = contents.with(address / BYTES_PER_WORD, Long.parseLong(columns[1], HEXADECIMAL));
        }
        contents = text(contents, GREETING_ADDRESS, "Hola desde la CPU RISC-V\n");
        contents = text(contents, QUESTION_ADDRESS, "¿Cómo te llamas? ");
        contents = text(contents, HELLO_ADDRESS, "¡Hola, ");
        contents = text(contents, END_ADDRESS, "!\n");
        return text(contents, ERASE_ADDRESS, "\b \b");
    }

    static MemoryContents rom() {
        MemoryContents contents = MemoryContents.empty();
        for (int index = 0; index < BOOT.length; index++) {
            contents = contents.with(index, Integer.toUnsignedLong(BOOT[index]));
        }
        return bytes(contents, TREE_ADDRESS, LinuxDeviceTree.bytes());
    }

    /** {@code text} in UTF-8 and the 0 that ends it (an untouched byte is 0). */
    private static MemoryContents text(MemoryContents contents, int address, String text) {
        return bytes(contents, address, text.getBytes(StandardCharsets.UTF_8));
    }

    private static MemoryContents bytes(MemoryContents contents, int address, byte[] bytes) {
        MemoryContents result = contents;
        for (int index = 0; index < bytes.length; index++) {
            int word = (address + index) / BYTES_PER_WORD;
            long placed = (bytes[index] & 0xFFL) << (address + index) % BYTES_PER_WORD * Byte.SIZE;
            result = result.with(word, result.word(word) | placed);
        }
        return result;
    }
}
