package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.terminal.TypingEdit;
import cl.almejo.vsim.core.value.Value;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * One change the user (or the AI) makes to a running simulation, as data. Every input reaches the engine through
 * {@code SimulationEngine#apply}, so the history of «volver atrás» can log it and replay it at the same position
 * (spec 2026-12-14-volver-atras-design §3.2).
 */
public sealed interface SimulationInput {

    /** The component the input is for. */
    String componentId();

    /** A click on an interactive part (a switch toggles). */
    record Interact(String componentId) implements SimulationInput {
    }

    /** A click on one bit (0 = least significant) of a multi-bit switch. */
    record InteractBit(String componentId, int bit) implements SimulationInput {
    }

    /** An input part (switch, push button, input pin) drives {@code value} from now on. */
    record SetInput(String componentId, Value value) implements SimulationInput {
    }

    /** Live values handed over from the document (undo/redo of a click, «Valor» typed), by component id. */
    record TakeLiveValues(Map<String, Map<String, Object>> parametersById) implements SimulationInput {
        public TakeLiveValues {
            parametersById = Map.copyOf(parametersById);
        }

        /** Not one component: the first id, or empty when there is none. */
        @Override
        public String componentId() {
            return parametersById.keySet().stream().sorted().findFirst().orElse("");
        }
    }

    /** Bytes typed into a part that accepts typing (one key's sequence). */
    record TypeBytes(String componentId, byte[] bytes) implements SimulationInput {
        public TypeBytes {
            bytes = bytes.clone();
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof TypeBytes that && componentId.equals(that.componentId)
                && Arrays.equals(bytes, that.bytes);
        }

        @Override
        public int hashCode() {
            return 31 * componentId.hashCode() + Arrays.hashCode(bytes);
        }

        @Override
        public String toString() {
            return "TypeBytes[" + componentId + ", " + Arrays.toString(bytes) + "]";
        }
    }

    /** Whole characters (each its UTF-8 bytes) typed or pasted into a part that accepts typing. */
    record TypeCharacters(String componentId, List<byte[]> characters) implements SimulationInput {
        public TypeCharacters {
            characters = characters.stream().map(byte[]::clone).toList();
        }

        @Override
        public List<byte[]> characters() {
            return characters.stream().map(byte[]::clone).toList();
        }
    }

    /** An edit of the typed text not read yet (arrows, Home, End, Supr). */
    record EditTyping(String componentId, TypingEdit edit) implements SimulationInput {
    }

    /** «Restaurar contenido inicial» of a RAM. */
    record RestoreMemory(String componentId) implements SimulationInput {
    }

    /** The Terminal window's «Limpiar». */
    record ClearTerminal(String componentId) implements SimulationInput {
    }

    /** The Terminal re-reads its glyphs from its character ROM. */
    record RereadGlyphs(String componentId) implements SimulationInput {
    }
}
