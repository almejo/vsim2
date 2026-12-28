package cl.almejo.vsim.ui.paint;

import java.awt.Color;

/**
 * The role a colour plays on the face of a part. Each inspector's {@link PanelMeaning} names one and its legend asks
 * it; the face asks it for the marks of one meaning, while the cells and lamps {@link PartPanels} shares among the
 * faces take the same colours from there. The colour is read from the scheme every time it is asked for.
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

    /** The role of an access of a bus or of memory: a read, a write, or quiet when it is neither. */
    static PanelColor ofAccess(boolean read, boolean write) {
        if (read) {
            return READ;
        }
        return write ? WRITE : DIM;
    }

    /** The colour of a text in this role: darkened as far as it needs to be read, except the quiet one. */
    Color text(ColorScheme scheme) {
        return this == DIM ? color(scheme) : PartPanels.readable(color(scheme), scheme);
    }
}
