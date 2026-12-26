package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * «CPU made of parts»: the SM83 made of VSim's own parts, a component that takes the place of the «Núcleo Game Boy
 * (SM83)» on the same wires.
 *
 * <p>Its sheet has three boxes above and three below. Each signal has one vertical track in every gap between columns
 * where it has a pin, and one horizontal lane if it goes to more than one gap; the lanes run above, between and below
 * the boxes. The orders of the tracks and the lanes were searched for few crossings.
 */
final class PartsCpu {

    /** The signals made on the CPU's own sheet. */
    static final List<Net> OWN_SIGNALS = List.of(Net.CLEAR, Net.BOOT);

    /** The boxes by column, from the left. */
    private static final List<Sheet> ABOVE = List.of(Sheet.CONTROL, Sheet.REGISTERS, Sheet.ALU);
    private static final List<Sheet> BELOW = List.of(Sheet.INTERRUPTS, Sheet.ADDRESSES, Sheet.BUS_PORT);

    /** The tracks of each gap from left to right: before the first column, after each one and after the last. */
    private static final List<List<Net>> TRACKS = List.of(
            List.of(Net.WAITING, Net.INTERRUPT_ENABLE, Net.STORE, Net.DATA, Net.FLAGS, Net.FETCHING,
                    Net.INTERRUPT_READY, Net.CLEAR, Net.CLK),
            List.of(Net.ACKNOWLEDGE, Net.INTERRUPT_READY, Net.WAITING, Net.VECTOR, Net.HOLD, Net.FETCHING,
                    Net.OPCODE, Net.RESULT, Net.CARRY, Net.STORE, Net.COMPUTE, Net.PAIR,
                    Net.SUM, Net.NEW_FLAGS, Net.LATCH, Net.PAIR_HL, Net.REGISTER_C,
                    Net.STACK_POINTER, Net.CLEAR, Net.CLK),
            List.of(Net.STACK_POINTER, Net.ADDRESS, Net.ACCUMULATOR, Net.SUM, Net.LATCH, Net.REGISTER_C,
                    Net.PAIR_HL, Net.PAIR, Net.COMPUTE, Net.FETCHING, Net.REGISTER_MIDDLE,
                    Net.PROGRAM_COUNTER, Net.FLAGS, Net.KEPT_CARRY, Net.DMA, Net.RST,
                    Net.REGISTER_LOW, Net.RESULT, Net.DATA, Net.DATA_IN, Net.CLEAR, Net.CLK),
            List.of(Net.NEW_FLAGS, Net.CARRY, Net.RESULT, Net.WAITING, Net.DATA, Net.ACKNOWLEDGE,
                    Net.INTERRUPT_ENABLE));
    /** The lanes from top to bottom, over the boxes, between them and under them. */
    private static final List<Net> LANES_OVER = List.of(
            Net.INTERRUPT_ENABLE, Net.DATA, Net.OPCODE, Net.STORE, Net.FLAGS, Net.COMPUTE);
    private static final List<Net> LANES_BETWEEN = List.of(
            Net.STACK_POINTER, Net.LATCH, Net.NEW_FLAGS, Net.INTERRUPT_READY, Net.SUM);
    private static final List<Net> LANES_UNDER = List.of(Net.REGISTER_C, Net.PAIR_HL, Net.PAIR, Net.FETCHING,
            Net.CARRY, Net.RESULT, Net.WAITING, Net.ACKNOWLEDGE, Net.CLEAR, Net.CLK);

    /** From one track or lane to the next. */
    private static final int STEP = 2;
    /** From a box to the tracks at its right. */
    private static final int AFTER_BOX = 4;
    /** From the last track to the box at its right. */
    private static final int BEFORE_BOX = 6;
    /** From a row of boxes to the lanes next to it, with room for the labels. */
    private static final int BESIDE_LANES = 6;
    /** The signals that come up to the ALU's lower edge, each on a row of its own under it. */
    private static final List<Net> UNDER_ALU = List.of(Net.FLAGS, Net.KEPT_CARRY);
    private static final int PIN_ROWS = 4;
    /** From an input pin to its gate, with room for the constant. */
    private static final int INPUT_ROOM = 14;
    /** Each output of the bus is this much further than the one above, so their labels have room. */
    private static final int OUTPUT_STAIR = 10;

    private final SheetDrawing drawing = new SheetDrawing(Sheet.CPU.title());
    private final Map<Sheet, Component> boxes = new EnumMap<>(Sheet.class);
    private final Map<Net, Integer> lanes = new EnumMap<>(Net.class);
    /** The column where each gap's first track runs. */
    private final int[] gaps = new int[TRACKS.size()];
    private final Map<Net, Place> sources = new EnumMap<>(Net.class);
    private final Map<Net, List<Place>> targets = new EnumMap<>(Net.class);

    /** A pin and the gap it looks at. */
    private record Place(End end, int gap) {
    }

    private PartsCpu() {
        int upperBottom = ABOVE.stream().mapToInt(sheet -> sheet.size().height()).max().orElseThrow();
        int lowerTop = laneRows(LANES_BETWEEN,
                upperBottom + BESIDE_LANES + STEP * UNDER_ALU.size()) + BESIDE_LANES;
        laneRows(LANES_OVER, -BESIDE_LANES - STEP * (LANES_OVER.size() - 1));
        int left = 0;
        for (int column = 0; column < ABOVE.size(); column++) {
            gaps[column] = left + AFTER_BOX;
            left = gaps[column] + STEP * (TRACKS.get(column).size() - 1) + BEFORE_BOX;
            Sheet above = ABOVE.get(column);
            // one row lower in each column: no pin is level with one across the gap, so their wires never meet
            place(above, column, left, upperBottom - above.size().height() + column);
            place(BELOW.get(column), column, left, lowerTop + column);
            left += above.size().width();
        }
        gaps[ABOVE.size()] = left + AFTER_BOX;
        int lowerBottom = lowerTop + BELOW.stream().mapToInt(sheet -> sheet.size().height()).max().orElseThrow();
        int pins = laneRows(LANES_UNDER, lowerBottom + BESIDE_LANES) + BESIDE_LANES;
        inputs(pins);
        outputs(gaps[ABOVE.size()] + STEP * TRACKS.get(ABOVE.size()).size() + BEFORE_BOX);
        targets.forEach((net, places) -> places.forEach(target -> wire(net, target)));
        drawing.explain(0, pins - 1, """
                Every cycle Control reads a row of the microcode and gives its orders on COMPUTE
                and STORE. Registers and Addresses put their values on the wires, the ALU works
                with them, and when CLK rises the results are stored.""");
    }

    /** The component and everything it is made of. */
    static DefinitionBundle bundle() {
        return Sheet.CPU.define(body());
    }

    static CircuitBuilder body() {
        return new PartsCpu().drawing.finish();
    }

    private static DefinitionBundle bundleOf(Sheet sheet) {
        return switch (sheet) {
            case CPU -> throw new IllegalArgumentException("The CPU is not inside itself");
            case CONTROL -> ControlSheet.bundle();
            case REGISTERS -> RegistersSheet.bundle();
            case ADDRESSES -> AddressesSheet.bundle();
            case ALU -> AluSheet.bundle();
            case INTERRUPTS -> InterruptsSheet.bundle();
            case BUS_PORT -> BusPortSheet.bundle();
        };
    }

    /** Gives each of {@code nets} its row, the first one {@code top}; answers the last one's. */
    private int laneRows(List<Net> nets, int top) {
        for (int index = 0; index < nets.size(); index++) {
            lanes.put(nets.get(index), top + STEP * index);
        }
        return top + STEP * (nets.size() - 1);
    }

    private void place(Sheet sheet, int column, int left, int top) {
        // the ALU says its name inside, and its upper edge is full of wires
        Component box = drawing.box(bundleOf(sheet), left, top, sheet == Sheet.ALU ? "" : sheet.title());
        boxes.put(sheet, box);
        for (Net net : sheet.inputs()) {
            End end = new End(box, sheet.pinIndex(net));
            target(net, end, column);
        }
        for (Net net : sheet.outputs()) {
            sources.put(net, new Place(new End(box, sheet.pinIndex(net)), column + 1));
        }
    }

    private void target(Net net, End end, int gap) {
        targets.computeIfAbsent(net, ignored -> new ArrayList<>()).add(new Place(end, gap));
    }

    /**
     * IRQ next to «Interrupts» and the rest under «Addresses», next to «Bus port»; CLR is RST AND CLK. A pin that no
     * wire reaches counts as 0, as in the Java core: the ones that may be left free pass through an OR with 0.
     */
    private void inputs(int row) {
        int requestsRow = drawing.rowOf(new End(boxes.get(Sheet.INTERRUPTS),
                Sheet.INTERRUPTS.pinIndex(Net.INTERRUPT_REQUESTS)));
        restingAtZero(Net.INTERRUPT_REQUESTS, -BEFORE_BOX - 4, requestsRow - 2, 0);
        int column = gaps[2] - BEFORE_BOX - Sheet.ADDRESSES.size().width();
        int left = column - INPUT_ROOM;
        sources.put(Net.DATA_IN, new Place(drawing.input(Net.DATA_IN, left, row), 2));
        restingAtZero(Net.DMA, column, row + PIN_ROWS + 1, 2);
        restingAtZero(Net.RST, column, row + 3 * PIN_ROWS + 1, 2);
        int clockRow = row + 6 * PIN_ROWS;
        End clock = drawing.input(Net.CLK, left, clockRow);
        Component clear = drawing.place(AND, column + 12, clockRow - PIN_ROWS - 1, Map.of(), "clears");
        drawing.wire(sources.get(Net.RST).end(), drawing.end(clear, "in0"), column + 8);
        drawing.wire(clock, drawing.end(clear, "in1"), column + 8);
        sources.put(Net.CLK, new Place(clock, 2));
        sources.put(Net.CLEAR, new Place(drawing.end(clear, "out"), 2));
        drawing.explain(left, clockRow + PIN_ROWS, """
                RST clears the registers while CLK is 1: at once if it
                is pressed then, at the next edge if CLK is 0.
                The high RAM keeps what it has, as in the real one.
                RST, IRQ and DMA count as 0 if no wire reaches them.""");
    }

    /** The pin {@code net} and, at {@code left}, its OR with a constant 0; it answers two rows under {@code top}. */
    private void restingAtZero(Net net, int left, int top, int gap) {
        Component gate = drawing.place(OR, left, top, Map.of(WIDTH, net.width()), "");
        drawing.wire(drawing.input(net, left - INPUT_ROOM, top + 1), drawing.end(gate, "in0"));
        End zero = drawing.constant("0", net.width(), left - BESIDE_LANES, top + 3);
        drawing.wire(zero, drawing.end(gate, "in1"));
        sources.put(net, new Place(drawing.end(gate, "out"), gap));
    }

    private void outputs(int column) {
        int gap = ABOVE.size();
        int row = 0;
        int stair = column;
        for (Net net : List.of(Net.ADDRESS_PINS, Net.DATA_OUT, Net.READ, Net.WRITE)) {
            row = drawing.rowOf(sources.get(net).end());
            target(net, drawing.output(net, stair, row), gap);
            stair += OUTPUT_STAIR;
        }
        for (Net net : List.of(Net.WAITING, Net.ACKNOWLEDGE, Net.BOOT)) {
            row += 2 * PIN_ROWS;
            target(net, drawing.output(net, column, row), gap);
        }
        sources.put(Net.BOOT, new Place(drawing.constant("1", 1, column - AFTER_BOX, row), gap));
    }

    /**
     * From the source to its track, along the lane and by the target's track; straight if they are level. The ALU's
     * upper pins hang from their lane and its lower ones are reached from below.
     */
    private void wire(Net net, Place target) {
        Place source = sources.get(net);
        int top = drawing.rowOf(new End(boxes.get(Sheet.ALU), Sheet.ALU.pinIndex(Net.COMPUTE)));
        if (drawing.rowOf(target.end()) == top) {
            drawing.wire(source.end(), target.end(), track(net, source.gap()), lanes.get(net));
        } else if (drawing.rowOf(target.end()) == top + Sheet.ALU.size().height()) {
            drawing.wire(source.end(), target.end(), track(net, source.gap()),
                    top + Sheet.ALU.size().height() + STEP * (UNDER_ALU.indexOf(net) + 1));
        } else if (drawing.rowOf(source.end()) == drawing.rowOf(target.end())) {
            drawing.wire(source.end(), target.end());
        } else if (source.gap() == target.gap()) {
            drawing.wire(source.end(), target.end(), track(net, target.gap()));
        } else {
            drawing.wire(source.end(), target.end(), track(net, source.gap()), lanes.get(net),
                    track(net, target.gap()));
        }
    }

    private int track(Net net, int gap) {
        int index = TRACKS.get(gap).indexOf(net);
        if (index < 0) {
            throw new IllegalStateException(net + " has no track in gap " + gap);
        }
        return gaps[gap] + STEP * index;
    }
}
