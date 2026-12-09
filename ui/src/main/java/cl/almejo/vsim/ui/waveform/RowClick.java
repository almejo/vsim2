package cl.almejo.vsim.ui.waveform;

import java.awt.event.InputEvent;

/**
 * How a left click on a waveform row selects, from its modifiers: alone, Ctrl (⌘ on macOS) adds or takes away the
 * row, Mayús selects the range from the last clicked row, both add that range. The one place that reads them.
 */
enum RowClick {
    SINGLE, TOGGLE, RANGE, ADD_RANGE;

    static RowClick of(InputEvent event) {
        boolean toggle = event.isControlDown() || event.isMetaDown();
        if (event.isShiftDown()) {
            return toggle ? ADD_RANGE : RANGE;
        }
        return toggle ? TOGGLE : SINGLE;
    }
}
