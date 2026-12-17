package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.core.component.standard.PixelScreenTypes;

import java.util.List;
import java.util.Optional;

/**
 * Why the parameters of a «Pantalla de píxeles» do not go together, told to the AI in words, with what works instead
 * (core gives a bundle key and its arguments): «width 50 is not a multiple of pixels-per-write (8): use 48 or 56».
 */
final class PixelScreenProblems {

    private PixelScreenProblems() {
    }

    /** The sentence for a refusal of {@link PixelScreenTypes}; empty for a key of another part. */
    static Optional<String> describe(String messageKey, List<Object> arguments) {
        return Optional.ofNullable(switch (messageKey) {
            case PixelScreenTypes.WIDTH_NOT_MULTIPLE -> "width " + arguments.get(0)
                    + " is not a multiple of pixels-per-write (" + arguments.get(1) + "): use " + arguments.get(2)
                    + " or " + arguments.get(3) + ", or fewer pixels-per-write";
            case PixelScreenTypes.WRITE_TOO_WIDE -> "pixels-per-write " + arguments.get(1) + " of " + arguments.get(0)
                    + " bits do not fit in the 64 bits of D: with bits " + arguments.get(0)
                    + ", pixels-per-write is at most " + arguments.get(2);
            case PixelScreenTypes.GREENS_NEED_FEW_BITS -> "palette greens needs 1 or 2 bits, not " + arguments.get(0)
                    + ": use colors or greys";
            case PixelScreenTypes.COLORS_NEED_MANY_BITS -> "palette colors needs 4 or 8 bits, not "
                    + arguments.get(0) + ": use greens, greys or own";
            case PixelScreenTypes.OWN_PALETTE_NEEDS_FEW_BITS -> "palette own needs 1, 2 or 4 bits, not "
                    + arguments.get(0) + ": use colors or greys";
            default -> null;
        });
    }
}
