package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.VALUE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.bundled.sm83.SheetBody.Pin;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * The drawing of one sheet: places VSim's parts and sheets of its own, remembers what joins what and lets
 * {@link SheetRouter} draw the wires. An {@link End} is one pin of a placed part.
 */
final class RoutedDrawing extends SheetParts {

    /** A placed sheet of its own, asked for its pins by name. */
    record Box(Component component, List<String> names) {

        End pin(String name) {
            int index = names.indexOf(name);
            if (index < 0) {
                throw new IllegalArgumentException("No pin " + name + " in " + names);
            }
            return new End(component, index);
        }
    }

    /** A sheet of its own: what {@link #define} gives, ready to be placed. */
    record Part(DefinitionBundle bundle, List<String> names) {
    }

    private final String title;
    private final SheetRouter router;
    /** The pins of the sheet by name, as wide as they were drawn. */
    private final Map<String, Pin> pins = new HashMap<>();

    RoutedDrawing(String title) {
        super(title);
        this.title = title;
        router = new SheetRouter(builder);
    }

    @Override
    End input(String name, int width, int x, int y) {
        pins.put(name, new Pin(name, width));
        return super.input(name, width, x, y);
    }

    @Override
    End output(String name, int width, int x, int y) {
        pins.put(name, new Pin(name, width));
        return super.output(name, width, x, y);
    }

    /** The finished drawing as a sheet of its own, whose box has its pins in this order. */
    Part part(String id, List<String> inputs, List<String> outputs) {
        return part(id, inputs, outputs, 0, size -> Optional.empty());
    }

    /** The same with a box of its own look, whose outputs begin {@code outputRows} rows lower. */
    Part part(String id, List<String> inputs, List<String> outputs, int outputRows,
              Function<GridSize, Optional<SymbolDrawing>> shape) {
        return define(id, title, inputs.stream().map(pins::get).toList(), outputs.stream().map(pins::get).toList(),
                finish(), outputRows, shape);
    }

    /** The finished drawing, its wires drawn. */
    @Override
    CircuitBuilder finish() {
        router.routeAll();
        return builder;
    }

    static End data(Component mux, int index) {
        return new End(mux, index);
    }

    static End select(Component mux) {
        return new End(mux, inputsOf(mux));
    }

    static End result(Component mux) {
        return new End(mux, inputsOf(mux) + 1);
    }

    private static int inputsOf(Component mux) {
        return Integer.parseInt((String) mux.parameters().get("inputs"));
    }

    End constant(int width, long value, int x, int y) {
        return new End(place(CONSTANT, x, y, Map.of(WIDTH, width, VALUE, String.valueOf(value)), ""), 0);
    }

    Component extender(int inputWidth, int outputWidth, boolean signed, int x, int y, String label) {
        return place(WiringTypes.BIT_EXTENDER, x, y, Map.of(WiringTypes.INPUT_WIDTH, inputWidth,
                WiringTypes.OUTPUT_WIDTH, outputWidth, WiringTypes.FILL,
                signed ? WiringTypes.FILL_SIGN : WiringTypes.FILL_ZEROS), label);
    }

    /** A splitter of one half of the word, with one group per field asked, in that order. */
    Component fields(int x, int y, String label, MicroField... fields) {
        StringBuilder groups = new StringBuilder();
        for (MicroField field : fields) {
            groups.append(groups.isEmpty() ? "" : "|").append(bitsOf(field));
        }
        return splitter(MicroField.HALF_WIDTH, groups.toString(), x, y, label);
    }

    void wire(End source, End... targets) {
        for (End target : targets) {
            router.join(source.component(), source.pin(), target.component(), target.pin());
        }
    }

    /** Places a sheet of its own. */
    Box box(Part part, int x, int y, String label) {
        return new Box(box(part.bundle(), x, y, label), part.names());
    }

    /**
     * The drawing as a sheet of its own: its box has the inputs on the left and the outputs on the right, and the
     * drawing one pin of the same name and width for each. A drawing with a wiring or layout problem is refused.
     */
    static Part define(String id, String title, List<Pin> inputs, List<Pin> outputs, CircuitBuilder body) {
        return define(id, title, inputs, outputs, body, 0, size -> Optional.empty());
    }

    private static Part define(String id, String title, List<Pin> inputs, List<Pin> outputs, CircuitBuilder body,
                       int outputRows, Function<GridSize, Optional<SymbolDrawing>> shape) {
        List<String> problems = ExampleChecks.wiringProblems(body);
        if (!problems.isEmpty()) {
            throw new IllegalStateException(title + ": " + problems);
        }
        return new Part(SheetBody.define(id, title, inputs, outputs, outputRows, shape, body),
                Stream.concat(inputs.stream(), outputs.stream()).map(Pin::name).toList());
    }
}
