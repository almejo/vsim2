package cl.almejo.vsim.core.bundled;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The device tree of {@link RiscvExample}, in the binary form Linux reads («flattened device tree», version 17): which
 * processor, memory, console and timer the computer has and at which addresses. Written here from its specification.
 */
final class LinuxDeviceTree {

    private static final int MAGIC = 0xD00DFEED;
    private static final int VERSION = 17;
    private static final int COMPATIBLE_VERSION = 16;
    private static final int HEADER_BYTES = 40;
    private static final int RESERVED_BYTES = 16;
    private static final int BEGIN_NODE = 1;
    private static final int END_NODE = 2;
    private static final int PROPERTY = 3;
    private static final int END = 9;
    private static final int WORD = 4;

    /** The timer of the example counts one every 16 clocks; Linux is told it counts this many in a second. */
    private static final int TIMER_FREQUENCY = 250_000;
    private static final int INTERRUPTS = 2;
    private static final int SOFTWARE_INTERRUPT = 3;
    private static final int TIMER_INTERRUPT = 7;

    private final ByteArrayOutputStream structure = new ByteArrayOutputStream();
    private final ByteArrayOutputStream strings = new ByteArrayOutputStream();
    private final Map<String, Integer> names = new LinkedHashMap<>();

    private LinuxDeviceTree() {
    }

    static byte[] bytes() {
        LinuxDeviceTree tree = new LinuxDeviceTree();
        tree.describe();
        int structureStart = HEADER_BYTES + RESERVED_BYTES;
        int stringsStart = structureStart + tree.structure.size();
        int total = stringsStart + tree.strings.size();
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.writeBytes(cells(MAGIC, total, structureStart, stringsStart, HEADER_BYTES, VERSION, COMPATIBLE_VERSION,
                0, tree.strings.size(), tree.structure.size()));
        result.writeBytes(new byte[RESERVED_BYTES]);
        result.writeBytes(tree.structure.toByteArray());
        result.writeBytes(tree.strings.toByteArray());
        return result.toByteArray();
    }

    private void describe() {
        begin("");
        property("#address-cells", cells(2));
        property("#size-cells", cells(2));
        property("compatible", text("vsim,riscv"));
        property("model", text("VSim RISC-V"));
        begin("chosen");
        property("bootargs", text("earlycon=uart8250,mmio32,0x10000000,1000000 console=ttyS0"));
        end();
        begin("memory@80000000");
        property("device_type", text("memory"));
        property("reg", cells(0, 0x80000000, 0, 0x04000000));
        end();
        processor();
        begin("soc");
        property("#address-cells", cells(2));
        property("#size-cells", cells(2));
        property("compatible", text("simple-bus"));
        property("ranges", new byte[0]);
        begin("uart@10000000");
        property("clock-frequency", cells(0x1000000));
        property("reg", cells(0, 0x10000000, 0, 0x100));
        property("reg-shift", cells(2));
        property("reg-io-width", cells(WORD));
        property("compatible", text("ns16550a"));
        end();
        begin("clint@11000000");
        property("interrupts-extended", cells(INTERRUPTS, SOFTWARE_INTERRUPT, INTERRUPTS, TIMER_INTERRUPT));
        property("reg", cells(0, 0x11000000, 0, 0x10000));
        property("compatible", text("sifive,clint0", "riscv,clint0"));
        end();
        end();
        end();
        structure.writeBytes(cells(END));
    }

    private void processor() {
        begin("cpus");
        property("#address-cells", cells(1));
        property("#size-cells", cells(0));
        property("timebase-frequency", cells(TIMER_FREQUENCY));
        begin("cpu@0");
        property("device_type", text("cpu"));
        property("reg", cells(0));
        property("status", text("okay"));
        property("compatible", text("riscv"));
        property("riscv,isa", text("rv32ima"));
        property("mmu-type", text("riscv,none"));
        begin("interrupt-controller");
        property("#interrupt-cells", cells(1));
        property("interrupt-controller", new byte[0]);
        property("compatible", text("riscv,cpu-intc"));
        property("phandle", cells(INTERRUPTS));
        end();
        end();
        end();
    }

    private void begin(String name) {
        structure.writeBytes(cells(BEGIN_NODE));
        padded(text(name));
    }

    private void end() {
        structure.writeBytes(cells(END_NODE));
    }

    private void property(String name, byte[] value) {
        int offset = names.computeIfAbsent(name, added -> {
            int start = strings.size();
            strings.writeBytes(text(added));
            return start;
        });
        structure.writeBytes(cells(PROPERTY, value.length, offset));
        padded(value);
    }

    private void padded(byte[] value) {
        structure.writeBytes(value);
        structure.writeBytes(new byte[Math.floorMod(-value.length, WORD)]);
    }

    private static byte[] cells(int... values) {
        ByteBuffer buffer = ByteBuffer.allocate(values.length * WORD);
        for (int value : values) {
            buffer.putInt(value);
        }
        return buffer.array();
    }

    private static byte[] text(String... values) {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        for (String value : values) {
            result.writeBytes(value.getBytes(StandardCharsets.UTF_8));
            result.write(0);
        }
        return result.toByteArray();
    }
}
