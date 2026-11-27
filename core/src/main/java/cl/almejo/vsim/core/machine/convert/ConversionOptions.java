package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.GeneratorOptions;

import java.util.Objects;

/**
 * What the user chose in «Convertir a circuito»: the state code (step 2), the flip-flops and the gates (step 5). The
 * gates' form is the minimization's form. One flip-flop per state builds its equations as read from the arrows (like
 * «Circuito desde expresiones» without «Simplificar»), in the gates {@code gates} says; its form does not apply.
 */
public record ConversionOptions(StateEncoding encoding, FlipFlopKind flipFlops, GeneratorOptions gates) {

    /** Gray code, D flip-flops, the Karnaugh assistant's gates: what the assistant proposes first. */
    public static final ConversionOptions DEFAULTS =
            new ConversionOptions(StateEncoding.GRAY, FlipFlopKind.D, GeneratorOptions.DEFAULTS);

    public ConversionOptions {
        Objects.requireNonNull(encoding, "encoding");
        Objects.requireNonNull(flipFlops, "flipFlops");
        Objects.requireNonNull(gates, "gates");
    }

    public ConversionOptions withEncoding(StateEncoding newEncoding) {
        return new ConversionOptions(newEncoding, flipFlops, gates);
    }

    public ConversionOptions withFlipFlops(FlipFlopKind newFlipFlops) {
        return new ConversionOptions(encoding, newFlipFlops, gates);
    }
}
