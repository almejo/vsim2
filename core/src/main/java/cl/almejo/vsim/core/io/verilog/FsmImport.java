package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.library.ComponentDefinition;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A state machine made from a {@code $fsm} cell ({@link FsmMachines#build}), ready to be placed and wired.
 *
 * @param definition     the «Máquina de estados» definition
 * @param pinBits        machine pin name (each input, each output, {@code CLK} and, when the cell has an asynchronous
 *                       reset, {@code RST}) to the module bits it connects to (one bit each); no {@code RST} entry
 *                       means the machine's {@code RST} stays unconnected
 * @param resetActiveLow whether the module's reset net is active low ({@code ARST_POLARITY} 0): the caller wires
 *                       {@code RST} through a NOT, since the machine's {@code RST} is active high
 * @param notes          what the report says about this machine (numbered state names, renamed pins, conditions left
 *                       unsimplified)
 */
public record FsmImport(ComponentDefinition definition, Map<String, List<YosysBit>> pinBits, boolean resetActiveLow,
                        List<ImportNote> notes) {

    public FsmImport {
        Objects.requireNonNull(definition, "definition");
        Map<String, List<YosysBit>> copied = new LinkedHashMap<>();
        pinBits.forEach((pin, bits) -> copied.put(pin, List.copyOf(bits)));
        pinBits = Collections.unmodifiableMap(copied);
        notes = List.copyOf(notes);
    }
}
