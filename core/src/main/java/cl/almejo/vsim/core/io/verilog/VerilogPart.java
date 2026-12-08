package cl.almejo.vsim.core.io.verilog;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * One VSim part a Yosys cell (or a port) becomes: its type, parameters, label and, for each of its pins by name, the
 * module bits the pin carries (least significant first). An input pin's bits are what it must see; an output pin's
 * are what it drives. A cell may become several parts joined by bits of their own ({@link VerilogPartMapper}); the
 * glue that makes each pin see exactly its bits comes later ({@link BusGlue}). A pin not in {@code pinBits} stays
 * unconnected (the adder's carry in, a register's enable).
 */
record VerilogPart(String typeId, Map<String, Object> parameters, Map<String, List<YosysBit>> pinBits, String label) {

    VerilogPart {
        Objects.requireNonNull(typeId, "typeId");
        parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
        Map<String, List<YosysBit>> copied = new LinkedHashMap<>();
        pinBits.forEach((pin, bits) -> copied.put(pin, List.copyOf(bits)));
        pinBits = Collections.unmodifiableMap(copied);
        Objects.requireNonNull(label, "label");
    }

    /**
     * A map that keeps {@code entries} in the order given. {@code Map.of} changes its order from one Java run to
     * the next, and the order of a part's pins is the order its wires are routed in: with it the same Verilog could
     * be drawn two ways.
     */
    @SafeVarargs
    static <V> Map<String, V> inOrder(Map.Entry<String, ? extends V>... entries) {
        Map<String, V> ordered = new LinkedHashMap<>();
        for (Map.Entry<String, ? extends V> entry : entries) {
            ordered.put(entry.getKey(), entry.getValue());
        }
        return Collections.unmodifiableMap(ordered);
    }

    /** This part with every bit replaced as {@code resolve} says (a bit a left-out buffer copied becomes the copied). */
    VerilogPart withBitsResolved(UnaryOperator<YosysBit> resolve) {
        Map<String, List<YosysBit>> resolved = new LinkedHashMap<>();
        pinBits.forEach((pin, bits) -> resolved.put(pin, bits.stream().map(resolve).toList()));
        return new VerilogPart(typeId, parameters, resolved, label);
    }

    /** This part with {@code newLabel}. */
    VerilogPart withLabel(String newLabel) {
        return new VerilogPart(typeId, parameters, pinBits, newLabel);
    }
}
