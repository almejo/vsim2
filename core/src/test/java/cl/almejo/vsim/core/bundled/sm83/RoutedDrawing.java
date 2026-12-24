package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUS_JOINER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUS_SPLITTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GROUPS;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.MUX;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.REGISTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TRIGGER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_ENTRANCE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_EXIT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.VALUE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.Map;

/**
 * The drawing of one sheet: places VSim's parts and sheets of its own, remembers what joins what and lets
 * {@link SheetRouter} draw the wires. A {@link Port} is one pin of a placed part.
 */
final class RoutedDrawing {

    private static final int BOX_WIDTH = 18;
    private static final int PIN_SPACING = 3;
    private static final int TUNNEL_WIRE = 2;

    /** One pin of a part. */
    record Port(Component component, int pin) {
    }

    /** A pin of a sheet of its own. */
    record Pin(String name, int width) {
    }

    /** A placed sheet of its own, asked for its pins by name. */
    record Box(Component component, List<String> names) {

        Port pin(String name) {
            int index = names.indexOf(name);
            if (index < 0) {
                throw new IllegalArgumentException("No pin " + name + " in " + names);
            }
            return new Port(component, index);
        }
    }

    /** A sheet of its own: what {@link #define} gives, ready to be placed. */
    record Part(DefinitionBundle bundle, List<String> names) {
    }

    private final CircuitBuilder builder;
    private final SheetRouter router;

    RoutedDrawing(String title) {
        builder = new CircuitBuilder(title);
        router = new SheetRouter(builder);
    }

    /** The finished drawing, its wires drawn. */
    CircuitBuilder finish() {
        router.routeAll();
        return builder;
    }

    void note(int x, int y, String text) {
        builder.text(x, y, text);
    }

    /** An input pin of the sheet; the port that gives its value. */
    Port input(String name, int width, int x, int y) {
        return new Port(builder.placeByPin(InterfacePins.INPUT_PIN, new GridPoint(x, y), 0, Rotation.R0,
                Map.of(WIDTH, width), name), 0);
    }

    Port input(Net net, int x, int y) {
        return input(net.text(), net.width(), x, y);
    }

    /** An output pin of the sheet; the port that takes its value. */
    Port output(String name, int width, int x, int y) {
        return new Port(builder.placeByPin(InterfacePins.OUTPUT_PIN, new GridPoint(x, y), 0, Rotation.R0,
                Map.of(WIDTH, width), name), 0);
    }

    Port output(Net net, int x, int y) {
        return output(net.text(), net.width(), x, y);
    }

    Component place(String typeId, int x, int y, Map<String, Object> parameters, String label) {
        return builder.placeByBox(typeId, x, y, Rotation.R0, parameters, label);
    }

    /** A gate of {@code inputs} one-bit inputs (ports 0 … inputs−1); its output is port {@code inputs}. */
    Component gate(String typeId, int inputs, int x, int y, String label) {
        return place(typeId, x, y, Map.of(StandardComponentTypes.GATE_INPUTS, inputs), label);
    }

    /** Data ports 0 … inputs−1, then the select and then the output: {@link #select} and {@link #result}. */
    Component mux(int inputs, int width, int x, int y, String label) {
        return place(MUX, x, y, Map.of("inputs", String.valueOf(inputs), WIDTH, width), label);
    }

    static Port data(Component mux, int index) {
        return new Port(mux, index);
    }

    static Port select(Component mux) {
        return new Port(mux, inputsOf(mux));
    }

    static Port result(Component mux) {
        return new Port(mux, inputsOf(mux) + 1);
    }

    private static int inputsOf(Component mux) {
        return Integer.parseInt((String) mux.parameters().get("inputs"));
    }

    /** A register that stores at the rising edge: ports D 0, EN 1, CLR 2, CLK 3, Q 4. */
    Component register(int width, int x, int y, String label) {
        return place(REGISTER, x, y, Map.of(WIDTH, width, TRIGGER, "rising"), label);
    }

    Port constant(int width, long value, int x, int y) {
        return new Port(place(CONSTANT, x, y, Map.of(WIDTH, width, VALUE, String.valueOf(value)), ""), 0);
    }

    /** Splits a bus: port 0 is the bus, port 1 + i the i-th group. */
    Component splitter(int width, String groups, int x, int y, String label) {
        return place(BUS_SPLITTER, x, y, Map.of(WIDTH, width, GROUPS, groups), label);
    }

    /** Makes a bus: port 0 is the bus, port 1 + i the i-th group. */
    Component joiner(int width, String groups, int x, int y, String label) {
        return place(BUS_JOINER, x, y, Map.of(WIDTH, width, GROUPS, groups), label);
    }

    Component extender(int inputWidth, int outputWidth, boolean signed, int x, int y, String label) {
        return place(WiringTypes.BIT_EXTENDER, x, y, Map.of(WiringTypes.INPUT_WIDTH, inputWidth,
                WiringTypes.OUTPUT_WIDTH, outputWidth, WiringTypes.FILL,
                signed ? WiringTypes.FILL_SIGN : WiringTypes.FILL_ZEROS), label);
    }

    /** The bits a field of the microcode takes in its half, as a group of a splitter. */
    static String bitsOf(MicroField field) {
        int first = field.firstBitInHalf();
        return field.width() == 1 ? String.valueOf(first) : first + "-" + (first + field.width() - 1);
    }

    /** A splitter of one half of the word, with one group per field asked, in that order. */
    Component fields(int x, int y, String label, MicroField... fields) {
        StringBuilder groups = new StringBuilder();
        for (MicroField field : fields) {
            groups.append(groups.isEmpty() ? "" : "|").append(bitsOf(field));
        }
        return splitter(MicroField.HALF_WIDTH, groups.toString(), x, y, label);
    }

    void wire(Port source, Port... targets) {
        for (Port target : targets) {
            router.join(source.component(), source.pin(), target.component(), target.pin());
        }
    }

    /** Joins by tunnels of {@code name}: for the clock and what else would tangle the sheet. */
    void tunnel(String name, Port source, Port... targets) {
        Component entrance = builder.attach(source.component(), source.pin(), TUNNEL_ENTRANCE,
                Map.of("name", name), "", TUNNEL_WIRE);
        for (Port target : targets) {
            builder.link(entrance, 0, exitFor(name, target), 0);
        }
    }

    /**
     * The exit of a tunnel next to {@code target}. Under a part two exits would be squeezed side by side, so there they
     * lie flat, to the left and one below the other, and a wire reaches the pin.
     */
    private Component exitFor(String name, Port target) {
        GridPoint pin = builder.pin(target.component(), target.pin());
        Bounds body = builder.registry().typeOf(target.component()).bounds(target.component());
        if (pin.y() != body.y() + body.height()) {
            return builder.attach(target.component(), target.pin(), TUNNEL_EXIT, Map.of("name", name), "",
                    TUNNEL_WIRE);
        }
        int drop = name.equals(Net.CLEAR.text()) ? TUNNEL_WIRE : 2 * TUNNEL_WIRE + 1;
        Component exit = builder.placeByPin(TUNNEL_EXIT, pin.translate(-2 * TUNNEL_WIRE, drop), 0, Rotation.R0,
                Map.of("name", name), "");
        router.join(exit, 0, target.component(), target.pin());
        return exit;
    }

    /** Places a sheet of its own. */
    Box box(Part part, int x, int y, String label) {
        part.bundle().all().forEach(builder::define);
        Component component = builder.placeByBox(SubcircuitTypes.typeIdOf(part.bundle().root().id()), x, y,
                Rotation.R0, Map.of(), label);
        return new Box(component, part.names());
    }

    /**
     * The drawing as a sheet of its own: its box has the inputs on the left and the outputs on the right, and the
     * drawing one pin of the same name and width for each. A drawing with a wiring or layout problem is refused.
     */
    static Part define(String id, String title, List<Pin> inputs, List<Pin> outputs, CircuitBuilder body) {
        return define(id, title, inputs, outputs, body, 0, size -> Optional.empty());
    }

    /** The same with a box of its own look, whose outputs begin {@code outputRows} rows lower. */
    static Part define(String id, String title, List<Pin> inputs, List<Pin> outputs, CircuitBuilder body,
                       int outputRows, Function<GridSize, Optional<SymbolDrawing>> shape) {
        List<String> problems = ExampleChecks.wiringProblems(body);
        if (!problems.isEmpty()) {
            throw new IllegalStateException(title + ": " + problems);
        }
        CircuitDocument document = body.document();
        GridSize size = new GridSize(BOX_WIDTH, PIN_SPACING * (Math.max(inputs.size(), outputs.size()) + 1));
        List<DefinitionPin> pinout = new ArrayList<>();
        List<String> names = new ArrayList<>();
        addPinout(pinout, names, document, inputs, PinDirection.INPUT, 0);
        addPinout(pinout, names, document, outputs, PinDirection.OUTPUT, outputRows);
        CircuitFragment drawn = CircuitFragment.of(document,
                document.elements().stream().map(DocumentElement::id).toList(), body.registry());
        CircuitFragment plain = new CircuitFragment(drawn.components(), drawn.wires(), drawn.labels(), List.of(),
                drawn.frames(), drawn.stickyNotes());
        return new Part(new DefinitionBundle(new ComponentDefinition(id, title, "", size, pinout, plain,
                        shape.apply(size), 1),
                document.definitions()), names);
    }

    private static void addPinout(List<DefinitionPin> pinout, List<String> names, CircuitDocument document,
                                  List<Pin> pins, PinDirection direction, int firstRow) {
        for (int row = 0; row < pins.size(); row++) {
            Pin pin = pins.get(row);
            GridPoint position = new GridPoint(direction == PinDirection.INPUT ? 0 : BOX_WIDTH,
                    PIN_SPACING * (firstRow + row + 1));
            String typeId = direction == PinDirection.INPUT ? InterfacePins.INPUT_PIN : InterfacePins.OUTPUT_PIN;
            Component drawn = document.components().stream()
                    .filter(component -> component.typeId().equals(typeId) && component.label().equals(pin.name()))
                    .findFirst().orElseThrow(() -> new IllegalStateException("No pin " + pin.name()));
            pinout.add(new DefinitionPin(new PinSpec(pin.name(), position, direction, pin.width()), drawn.id()));
            names.add(pin.name());
        }
    }
}
