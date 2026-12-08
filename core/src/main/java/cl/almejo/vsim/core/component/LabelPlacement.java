package cl.almejo.vsim.core.component;

import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.LabelOffset;
import cl.almejo.vsim.core.geometry.GridPoint;

/**
 * Where a part's label goes, by the editor's rules: above an upright body, left of one turned a quarter (a mirror
 * changes neither), and centred on its own place when the user moved it. The moved place is kept in the part's own
 * frame ({@link LabelOffset}), so it turns and mirrors with the part like a pin. The editor ({@code LabelLayout}, in
 * document pixels with its real font) and the AI's layout check ({@code TextMeasure}, in grid units with a guessed
 * font) both place labels through here, so they never disagree on the rules; each brings its own unit and measure.
 */
public final class LabelPlacement {

    private LabelPlacement() {
    }

    /** A rectangle in whatever unit the caller measures in. */
    public record Box(double left, double top, double width, double height) {

        public double centreX() {
            return left + width / 2;
        }

        public double centreY() {
            return top + height / 2;
        }
    }

    /** True when {@code component} is turned a quarter, so its label goes left of the body rather than above it. */
    public static boolean besideBody(Component component) {
        return component.rotation().quarterTurns() % 2 == 1;
    }

    /**
     * The box of a label {@code width} × {@code height} that the user did not move: {@code gap} above the middle of
     * {@code body}, or {@code gap} left of its middle when the part is {@link #besideBody}.
     */
    public static Box nextToBody(Component component, Box body, double width, double height, double gap) {
        if (besideBody(component)) {
            return new Box(body.left() - gap - width, body.centreY() - height / 2, width, height);
        }
        return new Box(body.centreX() - width / 2, body.top() - gap - height, width, height);
    }

    /** The box of a label {@code width} × {@code height} centred on {@code centreX}, {@code centreY}. */
    public static Box centredOn(double centreX, double centreY, double width, double height) {
        return new Box(centreX - width / 2, centreY - height / 2, width, height);
    }

    /**
     * The grid point a label moved to {@code offset} is centred on: the offset placed as the part's orientation
     * says.
     */
    public static GridPoint movedCentre(ComponentType type, Component component, LabelOffset offset) {
        return component.position().plus(component.orientation().apply(new GridPoint(offset.x(), offset.y()),
                type.placedSize(component)));
    }

    /** The offset that puts the label of {@code component} on {@code centre}: the inverse of {@link #movedCentre}. */
    public static LabelOffset offsetAt(ComponentType type, Component component, GridPoint centre) {
        GridPoint relative = new GridPoint(centre.x() - component.position().x(),
                centre.y() - component.position().y());
        GridPoint local = component.orientation().toLocal(relative, type.placedSize(component));
        return new LabelOffset(local.x(), local.y());
    }
}
