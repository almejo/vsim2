package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RegistersSheet.NAMES;
import static cl.almejo.vsim.core.bundled.sm83.RegistersSheet.PAIRS;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.REGISTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TRIGGER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.SheetBody.Pin;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * «Register bank»: the eight registers by pairs, the high half at the left and the low one at the right. What they all
 * take runs down beside each column; F, which has no pair of its own to take, is under them.
 */
final class RegisterBankSheet {

    private static final List<String> HIGH_NAMES = List.of("B", "D", "H", "A");
    private static final List<String> LOW_NAMES = List.of("C", "E", "L");

    private static final int LEFT_BOX = 40;
    private static final int RIGHT_BOX = 92;
    private static final int FIRST_ROW = 34;
    private static final int ROW_PITCH = 33;
    private static final int LAST_ROW = 3;
    private static final int OUTPUTS = 122;
    /** Rows of the inputs that go to every register. */
    private static final int CLOCK_ROW = 0;
    private static final int CLEAR_ROW = 6;
    private static final int RESULT_ROW = 12;
    private static final int LOW_ROW = 18;
    private static final int HIGH_ROW = 24;
    /** Columns by which they run down, at the left of each column of registers. */
    private static final int LEFT_HIGH = 14;
    private static final int LEFT_RESULT = 18;
    private static final int LEFT_CLEAR = 22;
    private static final int LEFT_CLOCK = 26;
    private static final int LEFT_PAIR = 34;
    private static final int RIGHT_LOW = 66;
    private static final int RIGHT_RESULT = 70;
    private static final int RIGHT_CLEAR = 74;
    private static final int RIGHT_CLOCK = 78;
    /** The rows of a register's pins under its top. */
    private static final int FROM_PAIR_PIN = 3;
    private static final int RESULT_PIN = 6;
    private static final int IF_PAIR_PIN = 9;
    private static final int CLEAR_PIN = 15;
    private static final int CLOCK_PIN = 18;

    private final WiredDrawing drawing = new WiredDrawing("Register bank");
    private final List<Component> highs = new ArrayList<>();
    private final List<Component> lows = new ArrayList<>();
    private final Component flags;

    /** «Register bank» as a box. */
    static Part part() {
        List<Pin> inputs = new ArrayList<>(List.of(new Pin("RES", 8), new Pin("HIGH", 8), new Pin("LOW", 8),
                new Pin("Z", 8)));
        NAMES.forEach(name -> inputs.add(Pin.bit("RES_" + name)));
        PAIRS.forEach(pair -> inputs.add(Pin.bit("PAIR_" + pair)));
        inputs.addAll(List.of(Pin.of(Net.NEW_FLAGS), Pin.of(Net.CLEAR), Pin.of(Net.CLK)));
        List<Pin> outputs = new ArrayList<>();
        NAMES.forEach(name -> outputs.add(new Pin(name, 8)));
        outputs.add(Pin.of(Net.FLAGS));
        return RoutedDrawing.define("sm83-bank", "Register bank", inputs, outputs,
                body(RegisterCellSheet.part().bundle()));
    }

    private RegisterBankSheet(DefinitionBundle register) {
        for (int row = 0; row < HIGH_NAMES.size(); row++) {
            highs.add(drawing.box(register, LEFT_BOX, topOf(row), HIGH_NAMES.get(row)));
        }
        for (int row = 0; row < LOW_NAMES.size(); row++) {
            lows.add(drawing.box(register, RIGHT_BOX, topOf(row), LOW_NAMES.get(row)));
        }
        flags = drawing.place(REGISTER, RIGHT_BOX, topOf(LAST_ROW) + 24,
                Map.of(WIDTH, 4, TRIGGER, StandardParameters.RISING), "F");
    }

    /** The bank, made of eight of {@code register}, the register with two inputs. */
    static CircuitBuilder body(DefinitionBundle register) {
        RegisterBankSheet sheet = new RegisterBankSheet(register);
        sheet.draw();
        return sheet.drawing.finish();
    }

    private static int topOf(int row) {
        return FIRST_ROW + ROW_PITCH * row;
    }

    private void draw() {
        drawing.explain(0, -10,
                "Eight registers, by pairs: BC, DE, HL and AF. A pair is stored at once; a single register takes RES.",
                "F keeps the flags Z N H C; with POP AF it takes them from Z.");
        clocks();
        values();
        for (int row = 0; row < LOW_NAMES.size(); row++) {
            pairOfRegisters(row);
        }
        accumulatorAndFlags();
    }

    /** The clock and the clear, to the eight registers. */
    private void clocks() {
        End clock = drawing.input(Net.CLK, 0, CLOCK_ROW);
        End clear = drawing.input(Net.CLEAR, 0, CLEAR_ROW);
        int bottom = topOf(LAST_ROW);
        drawing.wire(clock, drawing.end(flags, "CLK"), RIGHT_CLOCK, bottom + 33);
        drawing.wire(clear, drawing.end(flags, "CLR"), RIGHT_CLEAR, bottom + 31);
        drawing.branch(LEFT_CLOCK, CLOCK_ROW, clock, drawing.end(highs.get(LAST_ROW), "CLK"));
        drawing.branch(LEFT_CLEAR, CLEAR_ROW, clear, drawing.end(highs.get(LAST_ROW), "CLR"));
        for (int row = 0; row < LAST_ROW; row++) {
            drawing.branch(LEFT_CLOCK, topOf(row) + CLOCK_PIN, clock, drawing.end(highs.get(row), "CLK"));
            drawing.branch(LEFT_CLEAR, topOf(row) + CLEAR_PIN, clear, drawing.end(highs.get(row), "CLR"));
            drawing.branch(RIGHT_CLOCK, topOf(row) + CLOCK_PIN, clock, drawing.end(lows.get(row), "CLK"));
            drawing.branch(RIGHT_CLEAR, topOf(row) + CLEAR_PIN, clear, drawing.end(lows.get(row), "CLR"));
        }
    }

    /** What the registers may store: the ALU's result, or the half of a pair. */
    private void values() {
        End result = drawing.input(Net.RESULT, 0, RESULT_ROW);
        End low = drawing.input("LOW", 8, 0, LOW_ROW);
        End high = drawing.input("HIGH", 8, 0, HIGH_ROW);
        int lastLow = LOW_NAMES.size() - 1;
        drawing.wire(result, drawing.end(lows.get(lastLow), "RES"), RIGHT_RESULT);
        drawing.wire(low, drawing.end(lows.get(lastLow), "FROM_PAIR"), RIGHT_LOW);
        drawing.wire(high, drawing.end(highs.get(LAST_ROW), "FROM_PAIR"), LEFT_HIGH);
        drawing.branch(LEFT_RESULT, RESULT_ROW, result, drawing.end(highs.get(LAST_ROW), "RES"));
        for (int row = 0; row < LAST_ROW; row++) {
            drawing.branch(LEFT_HIGH, topOf(row) + FROM_PAIR_PIN, high, drawing.end(highs.get(row), "FROM_PAIR"));
            drawing.branch(LEFT_RESULT, topOf(row) + RESULT_PIN, result, drawing.end(highs.get(row), "RES"));
        }
        for (int row = 0; row < lastLow; row++) {
            drawing.branch(RIGHT_LOW, topOf(row) + FROM_PAIR_PIN, low, drawing.end(lows.get(row), "FROM_PAIR"));
            drawing.branch(RIGHT_RESULT, topOf(row) + RESULT_PIN, result, drawing.end(lows.get(row), "RES"));
        }
    }

    /** When the two registers of a row store, and their outputs. */
    private void pairOfRegisters(int row) {
        int top = topOf(row);
        Component low = lows.get(row);
        End pair = whenHighStores(row);
        drawing.branch(LEFT_PAIR, top + IF_PAIR_PIN, pair, drawing.end(low, "IF_PAIR"), top + 25, 82);
        drawing.wire(drawing.input("RES_" + LOW_NAMES.get(row), 1, 0, top + 23), drawing.end(low, "IF_RES"), 86);
        drawing.wire(drawing.end(highs.get(row), "Q"), drawing.output(HIGH_NAMES.get(row), 8, OUTPUTS, top - 4), 62);
        drawing.wire(drawing.end(low, "Q"), drawing.output(LOW_NAMES.get(row), 8, OUTPUTS, top + 3));
    }

    /** When the register at the left stores; gives the line of its pair. */
    private End whenHighStores(int row) {
        End pair = drawing.input("PAIR_" + PAIRS.get(row), 1, 0, topOf(row) + IF_PAIR_PIN);
        drawing.wire(pair, drawing.end(highs.get(row), "IF_PAIR"));
        drawing.wire(drawing.input("RES_" + HIGH_NAMES.get(row), 1, 0, topOf(row) + 16),
                drawing.end(highs.get(row), "IF_RES"), 6);
        return pair;
    }

    private void accumulatorAndFlags() {
        int top = topOf(LAST_ROW);
        End pair = whenHighStores(LAST_ROW);
        drawing.wire(drawing.end(highs.get(LAST_ROW), "Q"), drawing.output("A", 8, OUTPUTS, top + 3));
        Component choose = drawing.mux(2, 4, 58, top + 22, "POP AF");
        Component highBits = drawing.splitter(8, "4-7", 38, top + 32);
        drawing.wire(drawing.input(Net.NEW_FLAGS, 0, top + 25), drawing.end(choose, "D0"));
        drawing.wire(drawing.input(Net.LATCH, 0, top + 32), drawing.end(highBits, "bus"));
        drawing.wire(WiredDrawing.group(highBits, 0), drawing.end(choose, "D1"), 50);
        drawing.branch(LEFT_PAIR, top + IF_PAIR_PIN, pair, drawing.end(choose, "S"), top + 37);
        drawing.wire(drawing.end(choose, "Y"), drawing.end(flags, "D"));
        drawing.wire(drawing.end(flags, "Q"), drawing.output("F", 4, OUTPUTS, top + 26));
    }
}
