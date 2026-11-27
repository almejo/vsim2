package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.GateCost;

import java.util.Objects;
import java.util.Optional;

/**
 * What a state code costs (the cards of step 2: «2 flip-flops · 1 compuerta»): its flip-flops and its gates (the
 * clock's inverter of a machine that reacts to the rising edge included), or the message key of why it is not
 * available.
 */
public record ConversionCost(int flipFlops, Optional<GateCost> gates, Optional<String> unavailableReason) {

    public ConversionCost {
        Objects.requireNonNull(gates, "gates");
        Objects.requireNonNull(unavailableReason, "unavailableReason");
        if (gates.isPresent() == unavailableReason.isPresent()) {
            throw new IllegalArgumentException("a cost has either gates or the reason it has none");
        }
    }

    public boolean available() {
        return unavailableReason.isEmpty();
    }
}
