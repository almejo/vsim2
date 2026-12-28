package cl.almejo.vsim.ui.paint;

import java.util.Locale;

/**
 * A colour of a face that the inspector's legend explains: implemented by the {@code Meaning} enum of each inspector
 * face, so the legend and the faces' marks ask the same {@link PanelColor}.
 */
public interface PanelMeaning {

    /** The role of the colour the face draws this meaning with. */
    PanelColor panelColor();

    /** The name of the meaning, the enum constant's. */
    String name();

    /** The bundle key of this meaning's legend line: {@code prefix} and its name in lower case. */
    default String legendKey(String prefix) {
        return prefix + name().toLowerCase(Locale.ROOT);
    }
}
