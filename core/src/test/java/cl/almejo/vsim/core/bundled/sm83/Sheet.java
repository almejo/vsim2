package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * The sheets of the CPU as boxes: which signals enter on the left and leave on the right, in this order. The contract
 * between who draws a sheet and who wires it: changing a list here changes both.
 */
enum Sheet {
    CPU("sm83-cpu", "CPU made of parts",
            List.of(Net.CLK, Net.RST, Net.DATA_IN, Net.INTERRUPT_REQUESTS, Net.DMA),
            List.of(Net.ADDRESS_PINS, Net.DATA_OUT, Net.READ, Net.WRITE, Net.WAITING, Net.ACKNOWLEDGE, Net.BOOT)),
    CONTROL("sm83-control", "Control",
            List.of(Net.CLK, Net.CLEAR, Net.DATA, Net.FLAGS, Net.WAITING, Net.INTERRUPT_READY),
            List.of(Net.COMPUTE, Net.STORE, Net.OPCODE, Net.FETCHING)),
    REGISTERS("sm83-registers", "Registers",
            List.of(Net.CLK, Net.CLEAR, Net.COMPUTE, Net.STORE, Net.OPCODE, Net.RESULT, Net.NEW_FLAGS, Net.SUM,
                    Net.LATCH, Net.STACK_POINTER),
            List.of(Net.ACCUMULATOR, Net.FLAGS, Net.REGISTER_LOW, Net.REGISTER_MIDDLE, Net.PAIR, Net.PAIR_HL,
                    Net.REGISTER_C)),
    ADDRESSES("sm83-addresses", "Addresses",
            List.of(Net.CLK, Net.CLEAR, Net.COMPUTE, Net.STORE, Net.OPCODE, Net.FETCHING, Net.HOLD, Net.RESULT,
                    Net.CARRY, Net.PAIR, Net.PAIR_HL, Net.REGISTER_C, Net.VECTOR),
            List.of(Net.PROGRAM_COUNTER, Net.STACK_POINTER, Net.LATCH, Net.KEPT_CARRY, Net.SUM, Net.ADDRESS)),
    ALU("sm83-alu", "ALU",
            List.of(Net.COMPUTE, Net.STORE, Net.OPCODE, Net.DATA, Net.LATCH, Net.ACCUMULATOR, Net.REGISTER_LOW,
                    Net.REGISTER_MIDDLE, Net.PAIR, Net.PAIR_HL, Net.PROGRAM_COUNTER, Net.STACK_POINTER, Net.FLAGS,
                    Net.KEPT_CARRY),
            List.of(Net.RESULT, Net.NEW_FLAGS, Net.CARRY)),
    INTERRUPTS("sm83-interrupts", "Interrupts",
            List.of(Net.CLK, Net.CLEAR, Net.STORE, Net.FETCHING, Net.INTERRUPT_REQUESTS, Net.INTERRUPT_ENABLE),
            List.of(Net.INTERRUPT_READY, Net.HOLD, Net.VECTOR, Net.WAITING, Net.ACKNOWLEDGE)),
    BUS_PORT("sm83-bus-port", "Bus port",
            List.of(Net.CLK, Net.CLEAR, Net.RST, Net.DMA, Net.COMPUTE, Net.FETCHING, Net.ADDRESS, Net.RESULT,
                    Net.DATA_IN),
            List.of(Net.ADDRESS_PINS, Net.DATA_OUT, Net.READ, Net.WRITE, Net.DATA, Net.INTERRUPT_ENABLE));

    private static final GridSize ALU_SIZE = new GridSize(28, 42);
    /** The ALU's a above its notch and its b below; orders come from above, the flags from below. */
    private static final Map<Net, GridPoint> ALU_PINS = Map.ofEntries(
            Map.entry(Net.ACCUMULATOR, new GridPoint(0, 6)), Map.entry(Net.PAIR_HL, new GridPoint(0, 9)),
            Map.entry(Net.STACK_POINTER, new GridPoint(0, 12)),
            Map.entry(Net.DATA, new GridPoint(0, 24)), Map.entry(Net.LATCH, new GridPoint(0, 27)),
            Map.entry(Net.REGISTER_LOW, new GridPoint(0, 30)), Map.entry(Net.REGISTER_MIDDLE, new GridPoint(0, 33)),
            Map.entry(Net.PAIR, new GridPoint(0, 36)), Map.entry(Net.PROGRAM_COUNTER, new GridPoint(0, 39)),
            Map.entry(Net.COMPUTE, new GridPoint(6, 0)), Map.entry(Net.STORE, new GridPoint(14, 0)),
            Map.entry(Net.OPCODE, new GridPoint(20, 0)),
            Map.entry(Net.FLAGS, new GridPoint(8, 42)), Map.entry(Net.KEPT_CARRY, new GridPoint(14, 42)),
            Map.entry(Net.RESULT, new GridPoint(28, 18)), Map.entry(Net.NEW_FLAGS, new GridPoint(28, 21)),
            Map.entry(Net.CARRY, new GridPoint(28, 24)));
    private static final int BOX_WIDTH = 24;

    private final String id;
    private final String title;
    private final List<Net> inputs;
    private final List<Net> outputs;

    Sheet(String id, String title, List<Net> inputs, List<Net> outputs) {
        this.id = id;
        this.title = title;
        this.inputs = inputs;
        this.outputs = outputs;
    }

    String id() {
        return id;
    }

    String title() {
        return title;
    }

    List<Net> inputs() {
        return inputs;
    }

    List<Net> outputs() {
        return outputs;
    }

    /** Its pins in the order of the box: the inputs and then the outputs. */
    List<Net> pins() {
        List<Net> pins = new ArrayList<>(inputs);
        pins.addAll(outputs);
        return pins;
    }

    /** The position of the pin of {@code net} in a placed box. */
    int pinIndex(Net net) {
        return pins().indexOf(net);
    }

    /** The size of its box; the CPU's is the Java core's. */
    GridSize size() {
        if (this == CPU) {
            return StandardComponentTypes.registry().require(StandardComponentTypes.GAME_BOY_CORE).size();
        }
        if (this == ALU) {
            return ALU_SIZE;
        }
        return SheetBody.boxSize(BOX_WIDTH, inputs.size(), outputs.size());
    }

    /** Its pins in the order of the box; the CPU's are where the Java core has them. */
    private List<PinSpec> pinSpecs() {
        List<PinSpec> sides = SheetBody.sides(size().width(), inputs.stream().map(SheetBody.Pin::of).toList(),
                outputs.stream().map(SheetBody.Pin::of).toList(), 0);
        ComponentType core = StandardComponentTypes.registry().require(StandardComponentTypes.GAME_BOY_CORE);
        return switch (this) {
            case CPU -> IntStream.range(0, sides.size())
                    .mapToObj(index -> moved(sides.get(index), core.pin(index).position())).toList();
            case ALU -> IntStream.range(0, sides.size())
                    .mapToObj(index -> moved(sides.get(index), ALU_PINS.get(pins().get(index)))).toList();
            default -> sides;
        };
    }

    private static PinSpec moved(PinSpec pin, GridPoint position) {
        return new PinSpec(pin.name(), position, pin.direction(), pin.width());
    }

    /**
     * The sheet drawn in {@code body} as a component: the body has one input or output pin per signal, labeled with
     * the signal's name and as wide as it. The components of its own that it uses come along.
     */
    DefinitionBundle define(CircuitBuilder body) {
        return SheetBody.define(id, title, size(), pinSpecs(), shape(), body);
    }

    /** How its box looks, when it is not a plain one. */
    private Optional<SymbolDrawing> shape() {
        return switch (this) {
            case ALU -> Optional.of(Shapes.alu(size(), pinSpecs(), title));
            case REGISTERS -> Optional.of(Shapes.cells(size(), 8, 6, new GridSize(4, 5), 2,
                    List.of("A", "F", "B", "C", "D", "E", "H", "L")));
            case CONTROL -> Optional.of(Shapes.table(size()));
            default -> Optional.empty();
        };
    }
}
