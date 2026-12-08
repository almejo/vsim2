package cl.almejo.vsim.core.geometry;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * How a part sits: an optional mirror inside its own box, then a {@link Rotation}. The mirror flips the part's local
 * coordinates left to right inside its box (x becomes width − x) before the rotation, so a mirrored part keeps exactly
 * the box it had unmirrored ({@link #bounds}): only the places of its pins and drawing change. The eight orientations
 * are the four rotations, unmirrored and mirrored.
 * <p>
 * Mirroring on screen composes with this: a left-to-right mirror of an orientation is {@link #screenMirrorHorizontal}
 * and a top-to-bottom one {@link #screenMirrorVertical}; both flip the mirror and change the rotation, and the part's
 * origin moves to {@link #originIn} the reflected box.
 */
public record Orientation(Rotation rotation, boolean mirrored) {

    /** Unturned and unmirrored: how every new part is placed. */
    public static final Orientation UPRIGHT = new Orientation(Rotation.R0, false);

    private static final List<Orientation> ALL = everyOrientation();

    public Orientation {
        Objects.requireNonNull(rotation, "rotation");
    }

    /** {@code rotation}, unmirrored. */
    public static Orientation of(Rotation rotation) {
        return new Orientation(rotation, false);
    }

    /** The eight orientations: the four rotations unmirrored ({@link #UPRIGHT} first), then the four mirrored. */
    public static List<Orientation> all() {
        return ALL;
    }

    /** The four rotations, unmirrored ({@link #UPRIGHT} first): what a part that is never stored mirrored may have. */
    public static List<Orientation> rotations() {
        return ALL.subList(0, Rotation.values().length);
    }

    private static List<Orientation> everyOrientation() {
        List<Orientation> orientations = new ArrayList<>();
        for (boolean mirror : new boolean[] {false, true}) {
            for (Rotation rotation : Rotation.values()) {
                orientations.add(new Orientation(rotation, mirror));
            }
        }
        return List.copyOf(orientations);
    }

    /**
     * Where {@code local}, a point of a part whose unturned box is {@code size} with its corner on the origin, lands
     * relative to the part's position: mirrored inside the box first (x becomes {@code size.width()} − x), then turned.
     */
    public GridPoint apply(GridPoint local, GridSize size) {
        GridPoint flipped = mirrored ? new GridPoint(size.width() - local.x(), local.y()) : local;
        return rotation.apply(flipped);
    }

    /**
     * The inverse of {@link #apply}: the point of a part of {@code size}, in its own unturned and unmirrored frame,
     * that lands on {@code placed} (relative to the part's position). A label moved by the user is kept this way, so
     * it follows the part when it turns or mirrors.
     */
    public GridPoint toLocal(GridPoint placed, GridSize size) {
        GridPoint unturned = Rotation.fromQuarterTurns(-rotation.quarterTurns()).apply(placed);
        return mirrored ? new GridPoint(size.width() - unturned.x(), unturned.y()) : unturned;
    }

    /** The box of a part of {@code size} at {@code origin}: the rotated box, the same whether mirrored or not. */
    public Bounds bounds(GridPoint origin, GridSize size) {
        return Bounds.rotated(origin, size, rotation);
    }

    /**
     * The position a part in this orientation needs for its box to be {@code box}: the corner of {@code box} the
     * rotation puts the part's local origin on (the inverse of {@link #bounds}, for any size that fits the box).
     */
    public GridPoint originIn(Bounds box) {
        GridPoint farDirection = rotation.apply(new GridPoint(1, 1));
        return new GridPoint(farDirection.x() > 0 ? box.x() : box.maximumX(),
                farDirection.y() > 0 ? box.y() : box.maximumY());
    }

    /** Turned a quarter clockwise on screen; the mirror stays. */
    public Orientation clockwise() {
        return new Orientation(rotation.clockwise(), mirrored);
    }

    /** Turned a quarter counterclockwise on screen; the mirror stays. */
    public Orientation counterClockwise() {
        return new Orientation(rotation.counterClockwise(), mirrored);
    }

    /**
     * Mirrored left to right on screen (about a vertical axis): the rotation goes the other way and the mirror flips.
     * The part's origin then is {@link #originIn} its reflected box.
     */
    public Orientation screenMirrorHorizontal() {
        return new Orientation(Rotation.fromQuarterTurns(-rotation.quarterTurns()), !mirrored);
    }

    /**
     * Mirrored top to bottom on screen (about a horizontal axis): half a turn after the left-to-right mirror, so the
     * rotation becomes 180° − rotation and the mirror flips.
     */
    public Orientation screenMirrorVertical() {
        return new Orientation(Rotation.fromQuarterTurns(2 - rotation.quarterTurns()), !mirrored);
    }
}
