package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.ArrayList;
import java.util.List;

/**
 * The pins of the «CPU 6502 (W65C02S)», with the names of the chip's datasheet, and where they are. The ones of «Todos
 * los pines» come last and have rows of their own under the rest, so showing them moves no other pin and no wire. The
 * index of each pin is the constant here; the four last ones only exist when they are shown.
 */
final class Cpu6502Pinout {

    static final int CLOCK = 0;
    static final int RESET = 1;
    static final int INTERRUPT = 2;
    static final int NON_MASKABLE_INTERRUPT = 3;
    static final int READY = 4;
    static final int ADDRESS = 5;
    static final int DATA = 6;
    static final int READ_WRITE = 7;
    static final int SYNC = 8;
    static final int SET_OVERFLOW = 9;
    static final int BUS_ENABLE = 10;
    static final int VECTOR_PULL = 11;
    static final int MEMORY_LOCK = 12;

    static final int ADDRESS_WIDTH = 16;
    static final int DATA_WIDTH = 8;

    /** The width of the part, in grid units, in both forms. */
    static final int WIDTH = 58;
    static final int FULL_HEIGHT = 39;
    static final int COMPACT_HEIGHT = 20;

    /** The rows of the pins, in the order of their indices, with the registers shown and without them. */
    private static final List<Integer> FULL_ROWS = List.of(4, 10, 16, 21, 26, 4, 10, 18, 26, 31, 35, 31, 35);
    private static final List<Integer> COMPACT_ROWS = List.of(3, 6, 9, 11, 13, 3, 6, 9, 12, 15, 17, 15, 17);

    /** How many pins the part has with all of them shown, and without the last four. */
    static final int ALL_PIN_COUNT = shape(true, true).pins().size();
    static final int BASIC_PIN_COUNT = shape(true, false).pins().size();

    private Cpu6502Pinout() {
    }

    /** The body and the pins, tall ({@code full}) or compact, with the four extra pins or without. */
    static ComponentShape shape(boolean full, boolean allPins) {
        List<Integer> rows = full ? FULL_ROWS : COMPACT_ROWS;
        List<PinSpec> pins = new ArrayList<>(List.of(
                PinSpec.input("PHI2", 0, rows.get(CLOCK)),
                PinSpec.input("RESB", 0, rows.get(RESET)),
                PinSpec.input("IRQB", 0, rows.get(INTERRUPT)),
                PinSpec.input("NMIB", 0, rows.get(NON_MASKABLE_INTERRUPT)),
                PinSpec.input("RDY", 0, rows.get(READY)),
                PinSpec.output("A", WIDTH, rows.get(ADDRESS), ADDRESS_WIDTH),
                new PinSpec("D", new GridPoint(WIDTH, rows.get(DATA)), PinDirection.BIDIRECTIONAL, DATA_WIDTH),
                PinSpec.output("RWB", WIDTH, rows.get(READ_WRITE)),
                PinSpec.output("SYNC", WIDTH, rows.get(SYNC))));
        if (allPins) {
            pins.add(PinSpec.input("SOB", 0, rows.get(SET_OVERFLOW)));
            pins.add(PinSpec.input("BE", 0, rows.get(BUS_ENABLE)));
            pins.add(PinSpec.output("VPB", WIDTH, rows.get(VECTOR_PULL)));
            pins.add(PinSpec.output("MLB", WIDTH, rows.get(MEMORY_LOCK)));
        }
        return new ComponentShape(new GridSize(WIDTH, full ? FULL_HEIGHT : COMPACT_HEIGHT), pins);
    }
}
