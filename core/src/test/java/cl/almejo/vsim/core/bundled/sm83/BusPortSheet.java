package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.WiredDrawing.End;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.Map;

/**
 * The bus port: puts the cycle's access on the pins, or serves it inside, and gives back what was read. During a
 * fetch the decoder of the access gives another line, so whatever the microcode's ROMs pass by meanwhile never reaches
 * the write strobe.
 */
final class BusPortSheet {

    private static final int OUTPUTS = 124;
    private static final int PIN_GATES = 104;
    /** The column that takes «the bus is ours» to every pin's gate. */
    private static final int OURS_COLUMN = 100;
    private static final long NOBODY = 0xFF;

    private final WiredDrawing drawing = new WiredDrawing(Sheet.BUS_PORT.title());
    private final Component inside = drawing.box(InsideMemorySheet.bundle(), 44, 44);
    private final End insideAnswer = drawing.end(inside, InsideMemorySheet.INSIDE);

    private BusPortSheet() {
    }

    static CircuitBuilder body() {
        BusPortSheet sheet = new BusPortSheet();
        sheet.draw();
        return sheet.drawing.builder();
    }

    static DefinitionBundle bundle() {
        return Sheet.BUS_PORT.define(body());
    }

    private void draw() {
        drawing.explain(0, -4,
                "While " + Net.DMA.text() + " is 1 the bus belongs to the video: the CPU lets its pins go (Z), and only"
                        + " its high RAM still answers.",
                "A bit that nobody drives reads 1: a Z entering an AND with FF does not count.");
        drawing.inputByTunnel(Net.CLK, 0, 104);
        drawing.inputByTunnel(Net.CLEAR, 0, 110);
        drawing.attachTunnel(drawing.end(inside, Net.CLK.text()), Net.CLK);
        drawing.attachTunnel(drawing.end(inside, Net.CLEAR.text()), Net.CLEAR);
        End ours = busIsOurs();
        Component readPin = pinGate(Net.READ, 14, 16);
        drawing.wire(ours, drawing.end(readPin, "enable"), OURS_COLUMN, 20);
        Component writePin = pinGate(Net.WRITE, 26, 28);
        drawing.branch(OURS_COLUMN, 32, ours, drawing.end(writePin, "enable"));
        Component dataPin = pinGate(Net.DATA_OUT, 42, 44);
        drawing.branch(OURS_COLUMN, 48, ours, drawing.end(dataPin, "enable"));
        Component addressPin = pinGate(Net.ADDRESS_PINS, 54, 56);
        drawing.branch(OURS_COLUMN, 60, ours, drawing.end(addressPin, "enable"));
        dataOut(strobes(readPin, writePin), dataPin);
        address(addressPin);
        dataIn(ours);
        drawing.wire(drawing.end(inside, Net.INTERRUPT_ENABLE.text()),
                drawing.output(Net.INTERRUPT_ENABLE, OUTPUTS, 65), 68);
    }

    /** The bus is not the copy's. */
    private End busIsOurs() {
        End released = drawing.input(Net.DMA, 0, 60);
        drawing.wire(released, drawing.end(inside, Net.DMA.text()), 34);
        Component ours = drawing.not(1, 28, 94, "The bus is ours");
        drawing.branch(18, 60, released, drawing.end(ours, "in"));
        return drawing.end(ours, "out");
    }

    /** What lets a pin go to Z, with its output pin. */
    private Component pinGate(Net pin, int top, int row) {
        Component gate = drawing.triState(pin.width(), PIN_GATES, top, "");
        drawing.wire(drawing.end(gate, "out"), drawing.output(pin, OUTPUTS, row));
        return gate;
    }

    /** The two strobes; gives whether the cycle writes, wherever it is. */
    private End strobes(Component readPin, Component writePin) {
        End word = drawing.input(Net.COMPUTE, 0, 11);
        Component field = drawing.splitter(MicroField.HALF_WIDTH, WiredDrawing.groupOf(MicroField.BUS), 6, 11);
        drawing.wire(word, drawing.end(field, "bus"));
        End fetching = drawing.input(Net.FETCHING, 0, 24);
        int fetchBit = MicroField.BUS.width();
        Component code = drawing.joiner(fetchBit + 1, "0-" + (fetchBit - 1) + "|" + fetchBit, 14, 11);
        drawing.wire(WiredDrawing.group(field, 0), WiredDrawing.group(code, 0));
        drawing.wire(fetching, WiredDrawing.group(code, 1), 12);
        Component access = drawing.decoder(fetchBit + 1, 20, 8, "Access");
        drawing.wire(drawing.end(code, "bus"), drawing.end(access, "A"));
        Component reads = drawing.gate(OR, 2, false, 36, 12, "Reads");
        drawing.wire(drawing.end(access, "Y" + MicroSignals.Bus.READ.ordinal()), drawing.end(reads, "in0"));
        drawing.branch(4, 24, fetching, drawing.end(reads, "in1"), 28, 32);

        End writes = drawing.end(access, "Y" + MicroSignals.Bus.WRITE.ordinal());
        drawing.wire(writes, drawing.end(inside, InsideMemorySheet.WRITES), 28);
        End goesOut = goesOut();
        Component readStrobe = drawing.gate(AND, 2, false, 84, 14, "Read");
        drawing.wire(drawing.end(reads, "out"), drawing.end(readStrobe, "in0"));
        drawing.wire(goesOut, drawing.end(readStrobe, "in1"), 78);
        drawing.wire(drawing.end(readStrobe, "out"), drawing.end(readPin, "in"));
        Component writeStrobe = drawing.gate(AND, 2, false, 84, 26, "Write");
        drawing.branch(28, 26, writes, drawing.end(writeStrobe, "in0"));
        drawing.branch(78, 30, goesOut, drawing.end(writeStrobe, "in1"));
        drawing.wire(drawing.end(writeStrobe, "out"), drawing.end(writePin, "in"));
        return writes;
    }

    /** The access is for the bus: not inside, and not while starting over. */
    private End goesOut() {
        End reset = drawing.input(Net.RST, 0, 68);
        drawing.wire(reset, drawing.end(inside, Net.RST.text()), 33);
        Component goesOut = drawing.gate(OR, 2, true, 70, 36, "Goes out");
        drawing.branch(12, 68, reset, drawing.end(goesOut, "in0"));
        drawing.wire(insideAnswer, drawing.end(goesOut, "in1"), 66);
        return drawing.end(goesOut, "out");
    }

    private void address(Component addressPin) {
        End address = drawing.input(Net.ADDRESS, 0, 46);
        drawing.wire(address, drawing.end(inside, Net.ADDRESS.text()), 36);
        drawing.branch(20, 46, address, drawing.end(addressPin, "in"), 72, 80);
    }

    /** The ALU's result in a write, and 0 the rest of the time. */
    private void dataOut(End writes, Component dataPin) {
        End result = drawing.input(Net.RESULT, 0, 53);
        drawing.wire(result, drawing.end(inside, Net.RESULT.text()));
        Component sent = drawing.mux(2, Net.DATA_OUT.width(), 88, 40, "Only if it writes");
        drawing.wire(drawing.constant(Net.DATA_OUT.width(), 0, 82, 43, ""), drawing.end(sent, "D0"));
        drawing.branch(16, 53, result, drawing.end(sent, "D1"), 41, 75);
        drawing.branch(83, 26, writes, drawing.end(sent, "S"), 50);
        drawing.wire(drawing.end(sent, "Y"), drawing.end(dataPin, "in"));
    }

    private void dataIn(End ours) {
        Component listens = drawing.triState(Net.DATA_IN.width(), 10, 78, "Listens");
        drawing.wire(drawing.input(Net.DATA_IN, 0, 80), drawing.end(listens, "in"));
        drawing.branch(36, 96, ours, drawing.end(listens, "enable"), 100);
        Component filled = drawing.place(AND, 30, 80, Map.of(WIDTH, Net.DATA.width()), "Z reads as 1");
        drawing.wire(drawing.end(listens, "out"), drawing.end(filled, "in0"));
        drawing.wire(drawing.constant(Net.DATA.width(), NOBODY, 26, 84, ""), drawing.end(filled, "in1"));
        Component data = drawing.mux(2, Net.DATA.width(), 88, 79, "Bus or inside");
        drawing.wire(drawing.end(filled, "out"), drawing.end(data, "D0"));
        drawing.wire(drawing.end(inside, InsideMemorySheet.KEPT), drawing.end(data, "D1"), 70);
        drawing.branch(64, 47, insideAnswer, drawing.end(data, "S"), 91);
        drawing.wire(drawing.end(data, "Y"), drawing.output(Net.DATA, OUTPUTS, 83));
    }
}
