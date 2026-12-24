package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.GameBoySystemTypes;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.memory.MemoryContents;
import java.util.Map;

/**
 * The ROM the CPU made of parts starts with, and its place in the example's circuit. A Game Boy turns on with PC at
 * 0000, where its BIOS answers instead of the cartridge until it writes FF50; this one has a program of our own that
 * only leaves the registers as the BIOS does. Whoever has a BIOS loads it into this same ROM.
 */
final class StartRom {

    static final String LABEL = "Start ROM";
    static final int SIZE = 0x100;
    private static final int PROGRAM_END = 0xFE;

    private static final int[] PROGRAM = {
        0x31, 0x13, 0x00, // 0000 LD SP,0013   the two bytes after the jump
        0xF1,             // 0003 POP AF       AF = 01B0
        0x01, 0x13, 0x00, // 0004 LD BC,0013
        0x11, 0xD8, 0x00, // 0007 LD DE,00D8
        0x21, 0x4D, 0x01, // 000A LD HL,014D
        0x31, 0xFE, 0xFF, // 000D LD SP,FFFE
        0xC3, 0xFE, 0x00, // 0010 JP 00FE
        0xB0, 0x01,       // 0013 what POP takes: F, then A
    };
    /** 00FE LDH (50),A: this ROM stops answering, and what comes next is 0100, the cartridge's first instruction. */
    private static final int[] LEAVE = {0xE0, 0x50};

    /** The lane of RD to the cartridge in the circuit, which goes through a gate now. */
    private static final GridPoint READ_FROM = new GridPoint(90, 182);
    private static final GridPoint READ_TO = new GridPoint(187, 182);
    /** The ends of the lanes of A and DI, and the corner BIOS turns at to come down. */
    private static final GridPoint ADDRESS_FROM = new GridPoint(84, 176);
    private static final GridPoint DATA_TO = new GridPoint(193, 188);
    private static final int BIOS_COLUMN = 160;
    private static final GridPoint NOTE = new GridPoint(100, 229);
    private static final String NOTE_TEXT = """
            At 0000–00FF the Start ROM answers, not the cartridge, while BIOS is 1. Its program leaves the registers as
            the real start does and writes FF50: BIOS falls to 0 and the cartridge takes over at 0100.
            Do you have a BIOS of your own? Load its file into this ROM: nothing else changes.""";

    private final CircuitDocument document;
    private final ComponentTypeRegistry registry;

    private StartRom(CircuitDocument document, ComponentTypeRegistry registry) {
        this.document = document;
        this.registry = registry;
    }

    /** Its {@link #SIZE} bytes. */
    static int[] bytes() {
        int[] bytes = new int[SIZE];
        System.arraycopy(PROGRAM, 0, bytes, 0, PROGRAM.length);
        System.arraycopy(LEAVE, 0, bytes, PROGRAM_END, LEAVE.length);
        return bytes;
    }

    /** As a memory keeps its contents. */
    static String contents() {
        int[] bytes = bytes();
        MemoryContents contents = MemoryContents.empty();
        for (int address = 0; address < bytes.length; address++) {
            contents = contents.with(address, bytes[address]);
        }
        return contents.encode();
    }

    /** Puts it under the lanes of the example's circuit, which has to be as it was when this was drawn. */
    static void addTo(CircuitDocument document, ComponentTypeRegistry registry) {
        new StartRom(document, registry).draw();
    }

    private void draw() {
        Wire lane = document.wires().stream()
                .filter(wire -> wire.start().equals(READ_FROM) && wire.end().equals(READ_TO)).findFirst()
                .orElseThrow(() -> new IllegalStateException("RD does not go to the cartridge where it did"));
        document.remove(lane.id());

        place(StandardComponentTypes.BUS_SPLITTER, 100, 214, "",
                Map.of(StandardComponentTypes.WIDTH, 16, StandardComponentTypes.GROUPS, "0-7|8-15"));
        place(StandardComponentTypes.CONSTANT, 104, 220, "", Map.of(StandardComponentTypes.WIDTH, 8, "value", "0"));
        place(StandardComponentTypes.COMPARATOR, 112, 215, "0000–00FF?", Map.of(StandardComponentTypes.WIDTH, 8));
        place(StandardComponentTypes.AND, 130, 215, "the start's", Map.of("inputs", 3));
        place(StandardComponentTypes.BUFFER, 142, 200, "", Map.of("negate", true));
        place(StandardComponentTypes.AND, 150, 198, "the cartridge's", Map.of("inputs", 2));
        place(StandardComponentTypes.ROM, 154, 207, LABEL, Map.of(MemoryTypes.WORDS, String.valueOf(SIZE),
                MemoryTypes.WIDTH, 8, MemoryTypes.CONTENTS, contents()));

        joinAddress();
        joinSelection();
        wire(READ_FROM, at(90, 198), at(124, 198));
        wire(at(124, 198), at(150, 198));
        wire(at(124, 198), at(124, 217), at(130, 217));
        wire(at(154, 200), at(187, 200), READ_TO);
        wire(at(168, 211), at(193, 211), DATA_TO);
        document.add(new TextLabel(document.newLabelId(), NOTE, NOTE_TEXT));
    }

    private void joinAddress() {
        wire(ADDRESS_FROM, at(84, 214), at(100, 214));
        wire(at(104, 215), at(106, 215), at(106, 211), at(154, 211));
        wire(at(104, 217), at(112, 217));
        wire(at(110, 221), at(112, 221));
        wire(at(120, 219), at(130, 219));
    }

    /** BIOS comes from the System; the AND's answer opens the ROM and closes the cartridge. */
    private void joinSelection() {
        Component system = document.components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.GAME_BOY_SYSTEM)).findFirst()
                .orElseThrow(() -> new IllegalStateException("The circuit has no Game Boy System"));
        GridPoint pin = registry.require(system.typeId()).specializedFor(system.parameters()).pins().stream()
                .filter(spec -> spec.name().equals(GameBoySystemTypes.PIN_BIOS)).findFirst().orElseThrow().position();
        GridPoint bios = at(system.position().x() + pin.x(), system.position().y() + pin.y());
        wire(bios, at(BIOS_COLUMN, bios.y()), at(BIOS_COLUMN, 194), at(126, 194), at(126, 215), at(130, 215));
        wire(at(134, 217), at(138, 217));
        wire(at(138, 217), at(138, 202), at(142, 202));
        wire(at(146, 202), at(150, 202));
        wire(at(138, 217), at(138, 223), at(161, 223), at(161, 219));
    }

    private void place(String typeId, int left, int top, String label, Map<String, Object> parameters) {
        document.add(registry.require(typeId).newComponent(document.newComponentId(), at(left, top), Rotation.R0,
                parameters, label));
    }

    private void wire(GridPoint... points) {
        for (int index = 1; index < points.length; index++) {
            document.add(new Wire(document.newWireId(), points[index - 1], points[index]));
        }
    }

    private static GridPoint at(int x, int y) {
        return new GridPoint(x, y);
    }
}
