package cl.almejo.vsim.ui.canvas;

import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** How far a view may pan: a drawing never leaves it, so the user always knows where it is. */
class PanLimitsTest {

    private static final double VIEW_WIDTH = 400;
    private static final double VIEW_HEIGHT = 300;
    private static final double MARGIN = 24;

    private static Point2D filling(double x, double y, double width, double height) {
        return PanLimits.toFill(new Rectangle2D.Double(x, y, width, height), VIEW_WIDTH, VIEW_HEIGHT, MARGIN);
    }

    private static Point2D inSight(double x, double y, double width, double height) {
        return PanLimits.toKeepInSight(new Rectangle2D.Double(x, y, width, height), VIEW_WIDTH, VIEW_HEIGHT);
    }

    @Test
    void aDrawingThatFitsIsBroughtBackToTheMiddle() {
        Point2D correction = filling(-500, 250, 100, 80);

        // its middle (−450, 290) goes to the view's (200, 150)
        assertThat(correction.getX()).isCloseTo(650, within(1e-9));
        assertThat(correction.getY()).isCloseTo(-140, within(1e-9));
    }

    @Test
    void aDrawingLargerThanTheViewKeepsCoveringItUpToTheMargin() {
        // 1000 wide: its left edge may come in no further than the margin, its right edge no further than the margin
        assertThat(filling(100, -400, 1000, 1000).getX()).isCloseTo(MARGIN - 100, within(1e-9));
        assertThat(filling(-900, -400, 1000, 1000).getX()).isCloseTo(VIEW_WIDTH - MARGIN - 100, within(1e-9));
        assertThat(filling(-300, -400, 1000, 1000).getY()).isCloseTo(0, within(1e-9));
        assertThat(filling(-300, -400, 1000, 1000).getX()).isCloseTo(0, within(1e-9));
    }

    @Test
    void eachSideIsLimitedOnItsOwn() {
        // wide but short: it slides sideways within its limits and stays in the middle up and down
        Point2D correction = filling(-100, 0, 1000, 60);

        assertThat(correction.getX()).isCloseTo(0, within(1e-9));
        assertThat(correction.getY()).isCloseTo(120, within(1e-9));
    }

    @Test
    void thereIsSomethingToPanOnlyWhenTheDrawingIsLargerThanTheViewOnOneSide() {
        assertThat(PanLimits.canPan(new Rectangle2D.Double(0, 0, 400, 300), VIEW_WIDTH, VIEW_HEIGHT)).isFalse();
        assertThat(PanLimits.canPan(new Rectangle2D.Double(0, 0, 401, 10), VIEW_WIDTH, VIEW_HEIGHT)).isTrue();
        assertThat(PanLimits.canPan(new Rectangle2D.Double(0, 0, 10, 301), VIEW_WIDTH, VIEW_HEIGHT)).isTrue();
    }

    @Test
    void anEditingViewMayLeaveRoomBesideTheDrawingButNeverLoseIt() {
        // a large drawing pushed far to the left: a quarter of the view's width of it comes back
        assertThat(inSight(-5000, 0, 1000, 200).getX()).isCloseTo(5000 - 1000 + VIEW_WIDTH / 4, within(1e-9));
        // far below: a quarter of the view's height of it comes back
        assertThat(inSight(0, 900, 1000, 200).getY()).isCloseTo(VIEW_HEIGHT - VIEW_HEIGHT / 4 - 900,
                within(1e-9));
        // partly shown, enough of it: left alone
        assertThat(inSight(-880, 0, 1000, 200)).isEqualTo(new Point2D.Double(0, 0));
    }

    @Test
    void aSmallDrawingInAnEditingViewStaysWhole() {
        // 60 wide, past the right edge: all of it comes back in
        assertThat(inSight(380, 100, 60, 60).getX()).isCloseTo(VIEW_WIDTH - 60 - 380, within(1e-9));
        // at the left edge, whole: left alone
        assertThat(inSight(0, 100, 60, 60).getX()).isCloseTo(0, within(1e-9));
    }
}
