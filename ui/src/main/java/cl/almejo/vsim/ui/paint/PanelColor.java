package cl.almejo.vsim.ui.paint;

import java.awt.Color;
import java.util.Locale;

/**
 * The role a colour plays on the face of a part: what each inspector's meaning is drawn with, so the face and its
 * legend cannot disagree. The colour itself is read from the scheme every time it is asked for.
 */
public enum PanelColor {
    /** Lit: what changed, or is in use. */
    LIT,
    /** A read. */
    READ,
    /** A write. */
    WRITE,
    /** Something quiet. */
    DIM,
    /** A signal at 1. */
    SIGNAL,
    /** Stopped, blocked or in trouble. */
    STOPPED;

    /** This role's colour in {@code scheme}. */
    public Color color(ColorScheme scheme) {
        return switch (this) {
            case LIT -> PartPanels.lit(scheme);
            case READ -> PartPanels.read(scheme);
            case WRITE -> PartPanels.write(scheme);
            case DIM -> PartPanels.dim(scheme);
            case SIGNAL -> scheme.wireOne();
            case STOPPED -> PartPanels.stopped(scheme);
        };
    }

    /** The bundle key of the legend line of {@code meaning}: {@code prefix} and its name in lower case. */
    public static String legendKey(String prefix, Enum<?> meaning) {
        return prefix + meaning.name().toLowerCase(Locale.ROOT);
    }
}
