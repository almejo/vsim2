package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.standard.MemoryImage;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What the windows beside the circuit show at one instant of «Play hacia atrás»: the frame of every Terminal window
 * asked for and the memory of the «Mapa de memoria» (empty when it asks for none). What did not change since the
 * instant before is the same object.
 */
record OpenWindows(Map<String, TerminalWindowFrame> terminals, Optional<MappedMemory> memory) {

    static final OpenWindows NONE = new OpenWindows(Map.of(), Optional.empty());

    /** The memory simulated as {@code componentId}, as it was then. */
    record MappedMemory(String componentId, MemoryImage image) {
    }

    OpenWindows {
        Objects.requireNonNull(terminals, "terminals");
        Objects.requireNonNull(memory, "memory");
    }

    /** The memory simulated as {@code componentId} as it was then; empty when it was not the one asked for. */
    Optional<MemoryImage> memoryOf(String componentId) {
        return memory.filter(mapped -> mapped.componentId().equals(componentId)).map(MappedMemory::image);
    }
}
