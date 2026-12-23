package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.SharingBehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.pixels.OutOfRange;
import cl.almejo.vsim.core.pixels.PixelImage;
import cl.almejo.vsim.core.pixels.PixelRows;
import cl.almejo.vsim.core.value.Value;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * «Pantalla de píxeles» (spec §3.1): on the chosen clock edge with WE = 1, the numbers on D go to the image, the
 * leftmost pixel in the most significant bits. «En orden» they land where the cursor is and it moves on, to the next
 * row and from the last one back to the corner; INI = 1 at the edge takes it to the corner first, even with WE = 0.
 * «Por coordenadas» one pixel lands at X, Y; outside the image, or with an undefined coordinate, it lands nowhere and
 * is counted ({@link OutOfRange}). CLR = 1 clears at once and wins over the clock. Unconnected, WE counts as 1 and INI
 * and CLR as 0; with a conflict on one of them the edge does nothing, as in the Terminal. It drives nothing.
 *
 * <p>The image is kept by rows copied on write ({@link PixelRows}): publishing it and the photos of «volver atrás»
 * share them. A behaviour rebuilt with the same size, bits and mode keeps the image ({@link #adoptStateFrom}).
 */
final class PixelScreenBehavior implements Behavior {

    /** The cursor's column and row while the next write lands nowhere. */
    private static final int NOWHERE = -1;

    /** A screen at one instant («volver atrás»): it shares the rows nobody wrote since. */
    record State(PixelImage image, int cursorColumn, int cursorRow, OutOfRange outOfRange, Value clock, long writes)
            implements SharingBehaviorState {

        /** Rough bytes of the state besides its image. */
        private static final long FIXED_BYTES = 128;

        State {
            Objects.requireNonNull(image, "image");
            Objects.requireNonNull(outOfRange, "outOfRange");
            Objects.requireNonNull(clock, "clock");
        }

        @Override
        public long estimatedBytes() {
            return FIXED_BYTES + image.estimatedBytes();
        }

        @Override
        public long estimatedBytesNotSharedWith(BehaviorState newer) {
            if (newer == this) {
                return 0;
            }
            return newer instanceof State later ? FIXED_BYTES + image.estimatedBytesNotSharedWith(later.image)
                    : estimatedBytes();
        }
    }

    /** Hands each behaviour a number of its own for {@link PixelScreenState#owner()}. */
    private static final AtomicLong OWNERS = new AtomicLong();

    private final long owner = OWNERS.incrementAndGet();
    private final PixelScreenSettings settings;
    private final ClockEdgeDetector edge;
    private final PixelRows rows;
    private int cursorColumn;
    private int cursorRow;
    private OutOfRange outOfRange = OutOfRange.NONE;
    /** The writes since the image was blank: «Reiniciar» and CLR start it again, the outside ones count. */
    private long writes;
    /** Grows with every change of what is shown, restores included, so two images never have the same one. */
    private long version;
    private PixelScreenState published;

    PixelScreenBehavior(Map<String, Object> parameters) {
        settings = PixelScreenTypes.settings(parameters);
        edge = ClockEdgeDetector.of(parameters);
        rows = new PixelRows(settings.width(), settings.height(), settings.bits());
    }

    @Override
    public void adoptStateFrom(Behavior previous) {
        if (previous instanceof PixelScreenBehavior screen && settings.keepsTheImageOf(screen.settings)) {
            rows.restore(screen.rows.share());
            // a write never starts in the middle of another one
            cursorColumn = screen.cursorColumn - screen.cursorColumn % settings.pixelsPerWrite();
            cursorRow = screen.cursorRow;
            outOfRange = screen.outOfRange;
            writes = screen.writes;
        }
    }

    @Override
    public void initialize(BehaviorContext context) {
        edge.start(context.input(PixelScreenPinout.CLOCK));
        if (settings.byCoordinates()) {
            followCoordinates(context);
        }
        if (BlockSignals.control(context.input(PixelScreenPinout.CLEAR), false).orElse(false)) {
            clear();
        }
    }

    @Override
    public Optional<ClockStep> ignoredStep(int pinIndex) {
        return edge.ignoredStep(pinIndex, PixelScreenPinout.CLOCK);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        boolean clockEdge = pinIndex == PixelScreenPinout.CLOCK
                && edge.step(context.input(PixelScreenPinout.CLOCK));
        if (pinIndex == PixelScreenPinout.CLOCK && !clockEdge) {
            return; // every other pin was heard when it moved
        }
        if (settings.byCoordinates() && (pinIndex == PixelScreenPinout.COLUMN || pinIndex == PixelScreenPinout.ROW)) {
            followCoordinates(context);
        }
        Optional<Boolean> clear = BlockSignals.control(context.input(PixelScreenPinout.CLEAR), false);
        if (clear.isEmpty()) {
            return;
        }
        if (clear.get()) {
            clear();
        } else if (clockEdge) {
            clockEdge(context);
        }
    }

    private void clockEdge(BehaviorContext context) {
        if (!settings.byCoordinates()) {
            Optional<Boolean> home = BlockSignals.control(context.input(PixelScreenPinout.HOME), false);
            if (home.isEmpty()) {
                return;
            }
            if (home.get()) {
                moveCursor(0, 0);
            }
        }
        if (!BlockSignals.control(context.input(PixelScreenPinout.WRITE_ENABLE), true).orElse(false)) {
            return;
        }
        if (settings.byCoordinates()) {
            writePoint(context);
        } else {
            writeInOrder(context.input(PixelScreenPinout.DATA));
        }
    }

    private void writeInOrder(Value data) {
        writePixels(data);
        int nextColumn = cursorColumn + settings.pixelsPerWrite();
        boolean rowEnded = nextColumn >= settings.width();
        moveCursor(rowEnded ? 0 : nextColumn, rowEnded ? (cursorRow + 1) % settings.height() : cursorRow);
    }

    private void writePoint(BehaviorContext context) {
        if (cursorColumn == NOWHERE) {
            outOfRange = outOfRange.plus(coordinate(context, PixelScreenPinout.COLUMN),
                    coordinate(context, PixelScreenPinout.ROW));
            writes++;
            version++;
        } else {
            writePixels(context.input(PixelScreenPinout.DATA));
        }
    }

    /** Puts the numbers of {@code data} from the cursor to the right; one with an undefined bit is unknown. */
    private void writePixels(Value data) {
        long mask = Value.maskFor(settings.bits());
        for (int pixel = 0; pixel < settings.pixelsPerWrite(); pixel++) {
            int shift = (settings.pixelsPerWrite() - 1 - pixel) * settings.bits();
            boolean unknown = data.conflict() || (data.highImpedanceMask() >>> shift & mask) != 0;
            rows.write(cursorRow, cursorColumn + pixel, (int) (data.bits() >>> shift & mask), unknown);
        }
        writes++;
        version++;
    }

    /** «Por coordenadas» the cursor is where the next write lands: X, Y now, or nowhere. */
    private void followCoordinates(BehaviorContext context) {
        int column = coordinate(context, PixelScreenPinout.COLUMN);
        int row = coordinate(context, PixelScreenPinout.ROW);
        boolean inside = column != OutOfRange.UNKNOWN && column < settings.width()
                && row != OutOfRange.UNKNOWN && row < settings.height();
        moveCursor(inside ? column : NOWHERE, inside ? row : NOWHERE);
    }

    private static int coordinate(BehaviorContext context, int pinIndex) {
        return (int) BlockSignals.unsigned(context.input(pinIndex)).orElse(OutOfRange.UNKNOWN);
    }

    private void moveCursor(int column, int row) {
        if (column != cursorColumn || row != cursorRow) {
            cursorColumn = column;
            cursorRow = row;
            version++;
        }
    }

    private void clear() {
        if (!settings.byCoordinates()) {
            moveCursor(0, 0);
        }
        if (rows.clear() || outOfRange.count() > 0 || writes > 0) {
            outOfRange = OutOfRange.NONE;
            writes = 0;
            version++;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(rows.share(), cursorColumn, cursorRow, outOfRange, edge.previousClock(), writes);
    }

    @Override
    public void restoreState(BehaviorState state) {
        State saved = (State) state;
        rows.restore(saved.image());
        cursorColumn = saved.cursorColumn();
        cursorRow = saved.cursorRow();
        outOfRange = saved.outOfRange();
        writes = saved.writes();
        edge.restorePreviousClock(saved.clock());
        version++;
    }

    @Override
    public VisibleState visibleState() {
        if (published == null || published.version() != version) {
            published = new PixelScreenState(owner, version, rows.share(), cursorColumn, cursorRow, outOfRange,
                    writes);
        }
        return published;
    }
}
