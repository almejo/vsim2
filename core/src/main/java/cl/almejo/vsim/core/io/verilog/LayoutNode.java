package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.PinSpec;

import java.util.List;
import java.util.Optional;

/** A part (or a placeholder text) as the Verilog layout sees it: its box, label width, pins and role. */
record LayoutNode(Optional<VerilogPart> part, String text, int width, int height, int labelWidth,
                  List<PinSpec> pins, LayeredPlacement.Role role) {

    /** Rows a part's label takes above it (VSim draws it there, centred). */
    static final int LABEL_ROWS = 2;
    /** The label font as core estimates it: about 5 px a character, a unit is 8 px (as the Logisim import). */
    private static final int CHARACTER_EIGHTHS = 5;
    private static final int EIGHTHS = 8;

    LayoutNode {
        pins = List.copyOf(pins);
    }

    /** The columns a label of {@code text} takes; none for a blank one. */
    static int labelWidth(String text) {
        return text.isBlank() ? 0 : Math.ceilDiv(text.length() * CHARACTER_EIGHTHS, EIGHTHS);
    }

    /** The columns it takes: its body, or its label when wider. */
    int footprint() {
        return Math.max(width, labelWidth);
    }

    /** Rows above its body that its label takes. */
    int labelRows() {
        return labelWidth > 0 ? LABEL_ROWS : 0;
    }

    int pinIndex(String name) {
        for (int index = 0; index < pins.size(); index++) {
            if (pins.get(index).name().equals(name)) {
                return index;
            }
        }
        throw new IllegalArgumentException("no pin " + name);
    }

    /** Whether {@code pin} is on its left or right side (not on its top or bottom edge). */
    boolean isOnSide(PinSpec pin) {
        return pin.position().x() == 0 || pin.position().x() == width;
    }
}
