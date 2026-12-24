package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_ENTRANCE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_EXIT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.util.List;
import java.util.Map;

/**
 * «CPU made of parts»: the SM83 made of VSim's own parts, a component that takes the place of the «Núcleo Game Boy
 * (SM83)» on the same wires. Its sheet joins the six inner ones by tunnels with the names of {@link Net}.
 */
final class PartsCpu {

    /** The signals made on the CPU's own sheet. */
    static final List<Net> OWN_SIGNALS = List.of(Net.CLEAR, Net.BOOT);

    /** From a pin to its tunnel. */
    private static final int TUNNEL_WIRE = 2;
    private static final int PIN_ROWS = 6;
    private static final int FIRST_COLUMN = 40;
    private static final int COLUMN_WIDTH = 64;
    private static final int LOWER_ROW = 54;

    private PartsCpu() {
    }

    /** The component and everything it is made of. */
    static DefinitionBundle bundle() {
        CircuitBuilder builder = new CircuitBuilder(Sheet.CPU.title());
        addPins(builder);
        addOwnSignals(builder);
        List<DefinitionBundle> sheets = List.of(ControlSheet.bundle(), RegistersSheet.bundle(), AddressesSheet.bundle(),
                InterruptsSheet.bundle(), AluSheet.bundle(), BusPortSheet.bundle());
        List<Sheet> places = List.of(Sheet.CONTROL, Sheet.REGISTERS, Sheet.ADDRESSES, Sheet.INTERRUPTS, Sheet.ALU,
                Sheet.BUS_PORT);
        for (int index = 0; index < places.size(); index++) {
            sheets.get(index).all().forEach(builder::define);
            int left = FIRST_COLUMN + index % 3 * COLUMN_WIDTH;
            place(builder, places.get(index), sheets.get(index), left, index / 3 * LOWER_ROW);
        }
        return Sheet.CPU.define(builder);
    }

    private static void place(CircuitBuilder builder, Sheet sheet, DefinitionBundle bundle, int left, int top) {
        Component box = builder.placeByBox(SubcircuitTypes.typeIdOf(bundle.root().id()), left, top, Rotation.R0,
                Map.of(), sheet.title());
        for (Net net : sheet.inputs()) {
            builder.attach(box, sheet.pinIndex(net), TUNNEL_EXIT, named(net), "", TUNNEL_WIRE);
        }
        for (Net net : sheet.outputs()) {
            builder.attach(box, sheet.pinIndex(net), TUNNEL_ENTRANCE, named(net), "", TUNNEL_WIRE);
        }
    }

    private static Map<String, Object> named(Net net) {
        return Map.of("name", net.text());
    }

    /** The CPU's pins in a column at the left, inputs above, each one joined to a tunnel of its name. */
    private static void addPins(CircuitBuilder builder) {
        List<Net> pins = Sheet.CPU.pins();
        for (int index = 0; index < pins.size(); index++) {
            Net net = pins.get(index);
            boolean input = index < Sheet.CPU.inputs().size();
            Component pin = builder.placeByPin(input ? InterfacePins.INPUT_PIN : InterfacePins.OUTPUT_PIN,
                    new GridPoint(0, PIN_ROWS * index), 0, Rotation.R0, Map.of(WIDTH, net.width()), net.text());
            builder.attach(pin, 0, input ? TUNNEL_ENTRANCE : TUNNEL_EXIT, named(net), "", TUNNEL_WIRE);
        }
    }

    /** CLR is RST AND CLK, and BOOT is always 1. */
    private static void addOwnSignals(CircuitBuilder builder) {
        int top = PIN_ROWS * (Sheet.CPU.pins().size() + 1);
        Component clear = builder.placeByBox(AND, 0, top, Rotation.R0, Map.of(), "");
        builder.attach(clear, 0, TUNNEL_EXIT, named(Net.RST), "", TUNNEL_WIRE);
        builder.attach(clear, 1, TUNNEL_EXIT, named(Net.CLK), "", TUNNEL_WIRE);
        builder.attach(clear, 2, TUNNEL_ENTRANCE, named(Net.CLEAR), "", TUNNEL_WIRE);
        Component one = builder.placeByPin(CONSTANT, new GridPoint(0, top + 2 * PIN_ROWS), 0, Rotation.R0,
                Map.of(StandardComponentTypes.VALUE, "1", WIDTH, Net.BOOT.width()), "");
        builder.attach(one, 0, TUNNEL_ENTRANCE, named(Net.BOOT), "", TUNNEL_WIRE);
    }
}
