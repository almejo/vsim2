package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * The buttons of a CPU part: ▶| ({@code backward} false) runs until the CPU {@code componentId} (its flat id) begins
 * its next instruction, |◀ goes back to the newest beginning before the CPU's last clock edge. {@code label} is the
 * part's name.
 */
public record InstructionRequest(String componentId, String label, boolean backward) implements ChangeRequest {

    public InstructionRequest {
        Objects.requireNonNull(componentId, "componentId");
        Objects.requireNonNull(label, "label");
    }
}
