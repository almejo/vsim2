package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.standard.MemoryImage;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What the windows beside the circuit show at one instant of «Play hacia atrás»: the frame of every Terminal window asked
 * for and the memory of the «Mapa de memoria» (empty when it asks for none). What did not change since the instant
 * before is the same object.
 */
record OpenWindows(Map<String, TerminalWindowFrame> terminals, Optional<MemoryImage> memory) {

    static final OpenWindows NONE = new OpenWindows(Map.of(), Optional.empty());

    OpenWindows {
        Objects.requireNonNull(terminals, "terminals");
        Objects.requireNonNull(memory, "memory");
    }
}
