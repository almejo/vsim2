package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;

import java.util.List;
import java.util.Map;

/**
 * What one Yosys cell becomes ({@link VerilogPartMapper}): its VSim parts, the bits it only copies ({@code aliases}:
 * a bit of its output that is just another bit or a constant, so no part is needed for it) and its notes. No parts
 * and no aliases means VSim has no part for the cell: it is {@link #unsupported}, and its notes say so.
 */
record CellMapping(List<VerilogPart> parts, Map<YosysBit.Net, YosysBit> aliases, List<ImportNote> notes) {

    CellMapping {
        parts = List.copyOf(parts);
        aliases = Map.copyOf(aliases);
        notes = List.copyOf(notes);
    }

    /** Whether the cell was left out: nothing stands for it in the circuit. */
    boolean unsupported() {
        return parts.isEmpty() && aliases.isEmpty();
    }
}
