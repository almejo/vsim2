package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Optional;

/** How the Propiedades panel says a part is turned and mirrored, as words: «Girada 90°, espejada». */
final class OrientationText {

    private OrientationText() {
    }

    /** The words for {@code orientation}; empty for a part that is neither turned nor mirrored. */
    static Optional<String> of(Orientation orientation) {
        boolean turned = orientation.rotation() != Rotation.R0;
        int degrees = orientation.rotation().quarterTurns() * 90;
        if (turned && orientation.mirrored()) {
            return Optional.of(Messages.format("orientation.turnedMirrored", degrees));
        }
        if (turned) {
            return Optional.of(Messages.format("orientation.turned", degrees));
        }
        return orientation.mirrored() ? Optional.of(Messages.text("orientation.mirrored")) : Optional.empty();
    }
}
