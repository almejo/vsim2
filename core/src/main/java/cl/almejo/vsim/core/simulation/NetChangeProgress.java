package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * A search ({@link ChangeRequest}) that is going on: what was asked and the time it has got to. Backward that is a time
 * of the past being looked at, not the one the simulation shows.
 */
public record NetChangeProgress(ChangeRequest request, long time) {

    public NetChangeProgress {
        Objects.requireNonNull(request, "request");
    }
}
