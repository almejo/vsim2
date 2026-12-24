package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * «Avanzar hasta que cambie» ({@code backward} false) or «Retroceder hasta que cambie»: go to the instant where the
 * net {@code netId} changes value. {@code label} is the name the user gave it («Lleno»), kept as it is so the answer
 * can say it even when the circuit was edited meanwhile.
 */
public record NetChangeRequest(String netId, String label, boolean backward) implements ChangeRequest {

    public NetChangeRequest {
        Objects.requireNonNull(netId, "netId");
        Objects.requireNonNull(label, "label");
    }
}
