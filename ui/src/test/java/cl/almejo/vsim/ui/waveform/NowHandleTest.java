package cl.almejo.vsim.ui.waveform;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.UIManager;
import java.awt.Font;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;

import static org.assertj.core.api.Assertions.assertThat;

class NowHandleTest {

    private Font originalFont;

    @BeforeEach
    void remember() {
        originalFont = UIManager.getFont("Label.font");
        interfaceFont(13);
    }

    @AfterEach
    void restore() {
        UIManager.put("Label.font", originalFont);
    }

    private static void interfaceFont(float size) {
        UIManager.put("Label.font", new Font(Font.SANS_SERIF, Font.PLAIN, 12).deriveFont(size));
    }

    @Test
    void theRulerIs30PixelsHighAt100Percent() {
        assertThat(TimeRuler.rulerHeight()).isEqualTo(30);
    }

    @Test
    void theHandleIs16WideAnd18TallWithItsPointThreePixelsInsideThePlot() {
        Rectangle bounds = NowHandle.outline(new NowHandle.Place(100, 400, 30)).getBounds();

        assertThat(bounds.width).isEqualTo(16);
        assertThat(bounds.height).isEqualTo(18);
        assertThat(bounds.y + bounds.height).as("the point, 3 px under the ruler").isEqualTo(30 + 3);
        assertThat(NowHandle.outline(new NowHandle.Place(100, 400, 30)).contains(100.5, 32))
                .as("the point is on the line")
                .isTrue();
    }

    @Test
    void whatIsGrabbedIs18PixelsEachSideInTheRulerAndNotOneMore() {
        assertThat(NowHandle.grabs(100, new Point(82, 10), NowHandle.Zone.RULER)).isTrue();
        assertThat(NowHandle.grabs(100, new Point(118, 10), NowHandle.Zone.RULER)).isTrue();
        assertThat(NowHandle.grabs(100, new Point(81, 10), NowHandle.Zone.RULER)).isFalse();
        assertThat(NowHandle.grabs(100, new Point(119, 10), NowHandle.Zone.RULER)).isFalse();
    }

    @Test
    void whatIsGrabbedIs6PixelsEachSideInAnyRowAndNotOneMore() {
        assertThat(NowHandle.grabs(100, new Point(94, 50), NowHandle.Zone.PLOT)).isTrue();
        assertThat(NowHandle.grabs(100, new Point(106, 50), NowHandle.Zone.PLOT)).isTrue();
        assertThat(NowHandle.grabs(100, new Point(93, 50), NowHandle.Zone.PLOT)).isFalse();
        assertThat(NowHandle.grabs(100, new Point(107, 50), NowHandle.Zone.PLOT)).isFalse();
    }

    @Test
    void theGrabbedDistancesGrowWithTheInterfaceSize() {
        interfaceFont(26);
        assertThat(NowHandle.grabs(200, new Point(164, 10), NowHandle.Zone.RULER)).isTrue();
        assertThat(NowHandle.grabs(200, new Point(163, 10), NowHandle.Zone.RULER)).isFalse();
        assertThat(NowHandle.grabs(200, new Point(212, 80), NowHandle.Zone.PLOT)).isTrue();
        assertThat(NowHandle.grabs(200, new Point(213, 80), NowHandle.Zone.PLOT)).isFalse();
        assertThat(NowHandle.outline(new NowHandle.Place(200, 800, 60)).getBounds().width).isEqualTo(32);
        interfaceFont(9.75f);
        assertThat(NowHandle.outline(new NowHandle.Place(100, 400, 22)).getBounds().width).isBetween(11, 13);
    }

    @Test
    void atTheRightEdgeTheWholeBodyIsInsideAndItsPointIsOnTheLine() {
        int plotWidth = 400;
        int lineMiddle = plotWidth - 1;
        Shape outline = NowHandle.outline(new NowHandle.Place(lineMiddle, plotWidth, 30));

        assertThat(outline.getBounds().x + outline.getBounds().width).isLessThanOrEqualTo(plotWidth);
        assertThat(outline.getBounds().x).isGreaterThanOrEqualTo(plotWidth - 20);
        assertThat(outline.contains(lineMiddle - 0.5, 32)).as("the point stays on the line").isTrue();
    }
}
