package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.CircuitEdit.at;

import cl.almejo.vsim.core.bundled.sm83.CircuitEdit.Pin;
import cl.almejo.vsim.core.component.standard.GameBoyCartridgeTypes;
import cl.almejo.vsim.core.component.standard.GameBoySystemTypes;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.TextLabel;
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

    private final CircuitEdit edit;
    private final ConsoleTexts texts;

    private StartRom(CircuitEdit edit, ConsoleTexts texts) {
        this.edit = edit;
        this.texts = texts;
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

    /**
     * Puts it under the lanes of the example's circuit, which has to be as it was when this was drawn: a circuit where
     * its wires do not reach the CPU {@code processor}, the System and the cartridge is refused.
     */
    static void addTo(CircuitEdit edit, ConsoleTexts texts, Component processor) {
        new StartRom(edit, texts).draw(processor);
    }

    private void draw(Component processor) {
        edit.removeWire(READ_FROM, READ_TO, "The lane of RD to the cartridge");
        Component address = place(StandardComponentTypes.BUS_SPLITTER, 100, 214, "",
                Map.of(StandardComponentTypes.WIDTH, 16, StandardComponentTypes.GROUPS, "0-7|8-15"));
        Component zero = place(StandardComponentTypes.CONSTANT, 104, 220, "",
                Map.of(StandardComponentTypes.WIDTH, 8, StandardComponentTypes.VALUE, "0"));
        Component inFirstPage = place(StandardComponentTypes.COMPARATOR, 112, 215, "0000–00FF?",
                Map.of(StandardComponentTypes.WIDTH, 8));
        Component starts = place(StandardComponentTypes.AND, 130, 215, texts.startSelected(),
                Map.of(StandardComponentTypes.GATE_INPUTS, 3));
        Component negation = place(StandardComponentTypes.BUFFER, 142, 200, "",
                Map.of(StandardComponentTypes.NEGATE, true));
        Component goesOn = place(StandardComponentTypes.AND, 150, 198, texts.cartridgeSelected(),
                Map.of(StandardComponentTypes.GATE_INPUTS, 2));
        Component memory = place(StandardComponentTypes.ROM, 154, 207, texts.startRom(),
                Map.of(MemoryTypes.WORDS, String.valueOf(SIZE), MemoryTypes.WIDTH, 8,
                        MemoryTypes.CONTENTS, contents()));

        joinAddress();
        joinSelection();
        edit.wire(READ_FROM, at(90, 198), at(124, 198));
        edit.wire(at(124, 198), at(150, 198));
        edit.wire(at(124, 198), at(124, 217), at(130, 217));
        edit.wire(at(154, 200), at(187, 200), READ_TO);
        edit.wire(at(168, 211), at(193, 211), DATA_TO);
        edit.document().add(new TextLabel(edit.document().newLabelId(), NOTE, texts.startNote()));

        edit.requireJoined(new Pin(address, "bus"), new Pin(processor, Net.ADDRESS_PINS.text()));
        edit.requireJoined(new Pin(address, "b0-7"), new Pin(memory, "A"));
        edit.requireJoined(new Pin(address, "b8-15"), new Pin(inFirstPage, "A"));
        edit.requireJoined(new Pin(zero, "out"), new Pin(inFirstPage, "B"));
        edit.requireJoined(new Pin(starts, "in0"), new Pin(edit.only(StandardComponentTypes.GAME_BOY_SYSTEM),
                GameBoySystemTypes.PIN_BIOS));
        edit.requireJoined(new Pin(starts, "in1"), new Pin(processor, Net.READ.text()));
        edit.requireJoined(new Pin(starts, "in2"), new Pin(inFirstPage, "A=B"));
        edit.requireJoined(new Pin(starts, "out"), new Pin(memory, "CS"));
        edit.requireJoined(new Pin(starts, "out"), new Pin(negation, "in"));
        edit.requireJoined(new Pin(goesOn, "in0"), new Pin(processor, Net.READ.text()));
        edit.requireJoined(new Pin(goesOn, "in1"), new Pin(negation, "out"));
        edit.requireJoined(new Pin(memory, "Q"), new Pin(processor, Net.DATA_IN.text()));
        edit.requireJoined(new Pin(goesOn, "out"), new Pin(edit.only(StandardComponentTypes.GAME_BOY_CARTRIDGE),
                GameBoyCartridgeTypes.PIN_RD));
    }

    private void joinAddress() {
        edit.wire(ADDRESS_FROM, at(84, 214), at(100, 214));
        edit.wire(at(104, 215), at(106, 215), at(106, 211), at(154, 211));
        edit.wire(at(104, 217), at(112, 217));
        edit.wire(at(110, 221), at(112, 221));
        edit.wire(at(120, 219), at(130, 219));
    }

    /** BIOS comes from the System; the AND's answer opens the ROM and closes the cartridge. */
    private void joinSelection() {
        Component system = edit.only(StandardComponentTypes.GAME_BOY_SYSTEM);
        GridPoint pin = edit.registry().require(system.typeId()).specializedFor(system.parameters()).pins().stream()
                .filter(spec -> spec.name().equals(GameBoySystemTypes.PIN_BIOS)).findFirst().orElseThrow().position();
        GridPoint bios = at(system.position().x() + pin.x(), system.position().y() + pin.y());
        edit.wire(bios, at(BIOS_COLUMN, bios.y()), at(BIOS_COLUMN, 194), at(126, 194), at(126, 215), at(130, 215));
        edit.wire(at(134, 217), at(138, 217));
        edit.wire(at(138, 217), at(138, 202), at(142, 202));
        edit.wire(at(146, 202), at(150, 202));
        edit.wire(at(138, 217), at(138, 223), at(161, 223), at(161, 219));
    }

    private Component place(String typeId, int left, int top, String label, Map<String, Object> parameters) {
        return edit.place(typeId, at(left, top), Rotation.R0, label, parameters);
    }
}
