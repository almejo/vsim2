package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.util.Map;

/**
 * A sheet being drawn: places its parts by their top-left corner and its pins by the end of their wire. Each kind of
 * drawing adds its own way of taking the wires: {@link SheetDrawing}, {@link WiredDrawing} and {@link RoutedDrawing}.
 */
abstract class SheetParts {

    protected final CircuitBuilder builder;

    /** One pin of a placed part. */
    record End(Component component, int pin) {
    }

    protected SheetParts(String title) {
        builder = new CircuitBuilder(title);
    }

    /** The finished sheet, with all its wires. */
    abstract CircuitBuilder finish();

    /** An input pin of the sheet: the end that gives its value. */
    End input(String name, int width, int x, int y) {
        return sheetPin(InterfacePins.INPUT_PIN, name, width, x, y);
    }

    End input(Net net, int x, int y) {
        return input(net.text(), net.width(), x, y);
    }

    /** An output pin of the sheet: the end that takes its value. */
    End output(String name, int width, int x, int y) {
        return sheetPin(InterfacePins.OUTPUT_PIN, name, width, x, y);
    }

    End output(Net net, int x, int y) {
        return output(net.text(), net.width(), x, y);
    }

    private End sheetPin(String typeId, String name, int width, int x, int y) {
        return new End(builder.placeByPin(typeId, new GridPoint(x, y), 0, Rotation.R0, Map.of(WIDTH, width), name), 0);
    }

    Component place(String typeId, int left, int top, Map<String, Object> parameters, String label) {
        return builder.placeByBox(typeId, left, top, Rotation.R0, parameters, label);
    }

    /** A box of {@code bundle}'s component, which comes along with everything it is made of. */
    Component box(DefinitionBundle bundle, int left, int top, String label) {
        bundle.all().forEach(builder::define);
        return place(SubcircuitTypes.typeIdOf(bundle.root().id()), left, top, Map.of(), label);
    }

    Component mux(int inputs, int width, int left, int top, String label) {
        return place(StandardComponentTypes.MUX, left, top, Map.of("inputs", String.valueOf(inputs), WIDTH, width),
                label);
    }

    /** A gate of {@code inputs} one-bit inputs. */
    Component gate(String typeId, int inputs, int left, int top, String label) {
        return place(typeId, left, top, Map.of(StandardComponentTypes.GATE_INPUTS, inputs), label);
    }

    /** The same with its output negated. */
    Component negatedGate(String typeId, int inputs, int left, int top, String label) {
        return place(typeId, left, top, Map.of(StandardComponentTypes.GATE_INPUTS, inputs,
                StandardComponentTypes.NEGATE, true), label);
    }

    /** A decoder of {@code inputBits}; {@link #line} gives its outputs. */
    Component decoder(int inputBits, int left, int top, String label) {
        return place(StandardComponentTypes.DECODER, left, top, Map.of("inputBits", inputBits), label);
    }

    /** A register on the rising edge. */
    Component register(int width, int left, int top, String label) {
        return place(StandardComponentTypes.REGISTER, left, top,
                Map.of(WIDTH, width, StandardComponentTypes.TRIGGER, StandardParameters.RISING), label);
    }

    /** A splitter with its bus at the corner; {@code groups} as in the part, empty for one pin per bit. */
    Component splitter(int width, String groups, int left, int top, String label) {
        return place(StandardComponentTypes.BUS_SPLITTER, left, top,
                Map.of(WIDTH, width, StandardComponentTypes.GROUPS, groups), label);
    }

    Component splitter(int width, String groups, int left, int top) {
        return splitter(width, groups, left, top, "");
    }

    /** A joiner; its first group enters one row below the top. */
    Component joiner(int width, String groups, int left, int top, String label) {
        return place(StandardComponentTypes.BUS_JOINER, left, top,
                Map.of(WIDTH, width, StandardComponentTypes.GROUPS, groups), label);
    }

    Component joiner(int width, String groups, int left, int top) {
        return joiner(width, groups, left, top, "");
    }

    /** The bits {@code field} takes in its half of the word, as a splitter names a group. */
    static String bitsOf(MicroField field) {
        int first = field.firstBitInHalf();
        return field.width() == 1 ? String.valueOf(first) : first + "-" + (first + field.width() - 1);
    }

    End end(Component component, String pinName) {
        return new End(component, builder.registry().typeOf(component).pinIndexOf(pinName).orElseThrow(
                () -> new IllegalArgumentException(component.typeId() + " has no pin " + pinName)));
    }

    /** The output of {@code decoder} that is 1 for the code of {@code signal}. */
    End line(Component decoder, Enum<?> signal) {
        return end(decoder, "Y" + signal.ordinal());
    }

    /** The data input of {@code mux} that the code of {@code signal} chooses. */
    End data(Component mux, Enum<?> signal) {
        return end(mux, "D" + signal.ordinal());
    }

    /** The whole bus of a splitter or a joiner. */
    static End bus(Component busPart) {
        return new End(busPart, 0);
    }

    /** The pin of the {@code index}-th group of a splitter or a joiner, as its groups were written. */
    static End group(Component busPart, int index) {
        return new End(busPart, index + 1);
    }

    protected GridPoint location(End end) {
        return builder.pin(end.component(), end.pin());
    }

    /** The short explanation of the sheet, for a student. */
    void explain(int x, int y, String... lines) {
        builder.text(x, y, String.join("\n", lines));
    }
}
