package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;

/**
 * The English sentence the AI reads for a «Cartucho Game Boy» problem; its kind and its row come from
 * {@link GameBoyProblemViews}.
 */
public final class GameBoyCartridgeProblemViews {

    private GameBoyCartridgeProblemViews() {
    }

    /** What the AI reads about the warning. */
    static String sentence(GameBoyCartridgeProblem problem) {
        return switch (problem.cause()) {
            case UNDEFINED_CLOCK -> "A Game Boy cartridge's CLK is Z or in conflict, so there are no edges";
            case UNDEFINED_RESET -> "A Game Boy cartridge's RST was not 0 or 1 at the last edge, so it did not reset";
            case UNDEFINED_ACCESS -> "A Game Boy cartridge's RD or WR was undefined, or A was while RD or WR asked for"
                    + " an access, at the last edge: it made no access";
            case UNSUPPORTED_CONTROLLER -> "A Game Boy cartridge's header names a memory bank controller this version"
                    + " does not support: it answers as a plain 32 KB ROM (the Controlador parameter can force one)";
            case SHORTER_THAN_HEADER -> "A Game Boy cartridge's image is much shorter than its header says: banks past"
                    + " its end read 00";
            case NO_IMAGE -> "A Game Boy cartridge has no ROM image loaded: every read gives FF";
        };
    }
}
