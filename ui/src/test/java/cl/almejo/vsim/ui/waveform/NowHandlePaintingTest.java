package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.ChannelTrace;
import cl.almejo.vsim.core.waveform.Trace;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ColorSchemes;
import cl.almejo.vsim.ui.theme.ReadableColors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

import static org.assertj.core.api.Assertions.assertThat;

/** The handle, the edge of the history and the line of the newest instant, painted to an image. */
class NowHandlePaintingTest {

    private static final int WIDTH = 400;
    private static final int RULER = 30;
    private static final int ROWS_HEIGHT = 2 * 36;

    private Font originalFont;

    @BeforeEach
    void remember() {
        originalFont = UIManager.getFont("Label.font");
        UIManager.put("Label.font", new Font(Font.SANS_SERIF, Font.PLAIN, 12).deriveFont(13f));
    }

    @AfterEach
    void restore() {
        UIManager.put("Label.font", originalFont);
    }

    private static Trace trace(long from) {
        ChannelTrace channel = new ChannelTrace(1);
        channel.append(from, Value.ONE);
        return channel.snapshot();
    }

    private static TimeAxis axis() {
        TimeAxis axis = new TimeAxis();
        axis.setWidth(WIDTH);
        axis.fit(0, WIDTH); // one pixel per unit
        return axis;
    }

    private static BufferedImage plot(TimeAxis axis, WaveMarks marks, ColorScheme scheme, long head) {
        return plot(axis, marks, scheme, head, trace(0));
    }

    private static BufferedImage plot(TimeAxis axis, WaveMarks marks, ColorScheme scheme, long head, Trace trace) {
        BufferedImage image = new BufferedImage(WIDTH, ROWS_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        WaveformPainter.paint(graphics, new WaveformSnapshot(1, marks.now(), head, Map.of("a", trace, "b", trace)),
                List.of("a", "b"), axis, WIDTH, scheme, Map.of(), Map.of(), Map.of(), marks);
        graphics.dispose();
        return image;
    }

    private static BufferedImage ruler(int nowMiddle, WaveMarks marks, ColorScheme scheme) {
        BufferedImage image = new BufferedImage(WIDTH, RULER, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scheme.diagramBackground());
        graphics.fillRect(0, 0, WIDTH, RULER);
        NowHandle.paint(graphics, scheme, marks, nowMiddle, WIDTH, RULER);
        graphics.dispose();
        return image;
    }

    private static WaveMarks usable(long now) {
        return new WaveMarks(now, true, false, OptionalLong.empty(), OptionalLong.empty(), false);
    }

    private static int count(BufferedImage image, Color color, int left, int right, int top, int bottom) {
        int found = 0;
        for (int x = left; x <= right; x++) {
            for (int y = top; y <= bottom; y++) {
                if (image.getRGB(x, y) == color.getRGB()) {
                    found++;
                }
            }
        }
        return found;
    }

    @Test
    void aUsableHandleIsSolidInTheNowColourWithThreeGripMarksInTheBackgroundColour() {
        ColorScheme scheme = ColorScheme.LIGHT;
        BufferedImage image = ruler(100, usable(100), scheme);

        assertThat(new Color(image.getRGB(100, 20))).as("the middle grip mark").isEqualTo(scheme.diagramBackground());
        assertThat(new Color(image.getRGB(97, 20))).as("left grip mark").isEqualTo(scheme.diagramBackground());
        assertThat(new Color(image.getRGB(103, 20))).as("right grip mark").isEqualTo(scheme.diagramBackground());
        assertThat(new Color(image.getRGB(98, 20))).as("between the marks: solid").isEqualTo(scheme.waveNow());
        assertThat(new Color(image.getRGB(94, 20))).isEqualTo(scheme.waveNow());
        assertThat(new Color(image.getRGB(94, 14))).as("above the body: the ruler").isEqualTo(scheme.diagramBackground());
    }

    @Test
    void aHandleThatCannotBeUsedIsAGreyOutlineReadableOnItsBackgroundInEverySchemeAndHidesNothing() {
        WaveMarks off = new WaveMarks(100, false, false, OptionalLong.empty(), OptionalLong.empty(), false);
        for (String schemeId : ColorSchemes.ids()) {
            ColorScheme scheme = ColorSchemes.byId(schemeId).orElseThrow();
            BufferedImage image = ruler(100, off, scheme);
            assertThat(new Color(image.getRGB(100, 17))).as("hollow: the background inside")
                    .isEqualTo(scheme.diagramBackground());
            Color grey = scheme.waveNowOff();
            assertThat(ReadableColors.contrast(grey, scheme.diagramBackground())).isGreaterThanOrEqualTo(3.0);
            assertThat(grey).isNotEqualTo(scheme.waveNow());
            assertThat(count(image, grey, 90, 110, 14, 29)).as(schemeId + ": outline and grip in grey").isPositive();
        }
    }

    @Test
    void theLineOfNowIsGreyWhenTheHandleCannotBeUsed() {
        ColorScheme scheme = ColorScheme.LIGHT;
        WaveMarks off = new WaveMarks(100, false, false, OptionalLong.empty(), OptionalLong.empty(), false);

        assertThat(new Color(plot(axis(), off, scheme, 100).getRGB(100, 40))).isEqualTo(scheme.waveNowOff());
        assertThat(new Color(plot(axis(), usable(100), scheme, 100).getRGB(100, 40))).isEqualTo(scheme.waveNow());
    }

    @Test
    void theHandlePointEntersThePlotByThreePixels() {
        ColorScheme scheme = ColorScheme.LIGHT;
        BufferedImage image = plot(axis(), usable(100), scheme, 100);
        // the point is on the line of now; the line itself is the same colour, so look beside it
        assertThat(count(image, scheme.waveNow(), 99, 101, 0, 2)).isPositive();
    }

    @Test
    void atTheRightEdgeTheBodyIsInsideAndThePointOnTheLine() {
        ColorScheme scheme = ColorScheme.LIGHT;
        TimeAxis axis = axis();
        int middle = WaveformPainter.nowMiddle(axis, 400, WIDTH);
        BufferedImage image = ruler(middle, usable(400), scheme);

        assertThat(new Color(image.getRGB(WIDTH - 2, 17))).isEqualTo(scheme.waveNow());
        assertThat(count(image, scheme.waveNow(), WIDTH - 17, WIDTH - 1, 15, 23)).isGreaterThan(100);
    }

    private static int differences(BufferedImage first, BufferedImage second, int left, int right) {
        int found = 0;
        for (int x = left; x <= right; x++) {
            for (int y = 0; y < ROWS_HEIGHT; y++) {
                if (first.getRGB(x, y) != second.getRGB(x, y)) {
                    found++;
                }
            }
        }
        return found;
    }

    @Test
    void theHatchIsBeforeTheOldestInstantAndNotAfterIt() {
        ColorScheme scheme = ColorScheme.LIGHT;
        TimeAxis axis = axis();
        WaveMarks withHistory = new WaveMarks(300, true, false, OptionalLong.of(200), OptionalLong.empty(), false);
        BufferedImage hatched = plot(axis, withHistory, scheme, 300, trace(0));
        BufferedImage plain = plot(axis, usable(300), scheme, 300, trace(0));

        assertThat(differences(hatched, plain, 0, 198)).as("veiled and hatched before the edge").isPositive();
        assertThat(count(hatched, scheme.diagramTrace(), 199, 200, 45, 60)).as("the thin line at the edge")
                .isPositive();
        assertThat(count(plain, scheme.diagramTrace(), 199, 200, 45, 60)).isZero();
        assertThat(differences(hatched, plain, 202, WIDTH - 1)).as("nothing after the edge").isZero();
    }

    @Test
    void thereIsNoHatchWhereThereAreNoWavesNorWhenTheHistoryReachesTheStart() {
        ColorScheme scheme = ColorScheme.LIGHT;
        TimeAxis axis = axis();
        WaveMarks withHistory = new WaveMarks(300, true, false, OptionalLong.of(200), OptionalLong.empty(), false);
        WaveMarks atZero = new WaveMarks(300, true, false, OptionalLong.of(0), OptionalLong.empty(), false);

        assertThat(differences(plot(axis, withHistory, scheme, 300, trace(150)),
                plot(axis, usable(300), scheme, 300, trace(150)), 0, 148)).as("no waves before 150").isZero();
        assertThat(differences(plot(axis, atZero, scheme, 300, trace(0)),
                plot(axis, usable(300), scheme, 300, trace(0)), 0, WIDTH - 1)).isZero();
    }

    @Test
    void theLineOfTheNewestInstantShowsOnlyWithAFuture() {
        ColorScheme scheme = ColorScheme.LIGHT;
        TimeAxis axis = axis();
        WaveMarks withFuture = new WaveMarks(100, true, false, OptionalLong.empty(), OptionalLong.of(300), false);
        WaveMarks noFuture = new WaveMarks(300, true, false, OptionalLong.empty(), OptionalLong.of(300), false);

        assertThat(count(plot(axis, withFuture, scheme, 300, trace(0)), scheme.diagramTrace(), 299, 300, 45, 60))
                .isPositive();
        assertThat(count(plot(axis, noFuture, scheme, 300, trace(0)), scheme.diagramTrace(), 299, 300, 45, 60))
                .isZero();
    }

    @Test
    void theHandleGrowsWithTheInterfaceSize() {
        UIManager.put("Label.font", new Font(Font.SANS_SERIF, Font.PLAIN, 12).deriveFont(26f));
        ColorScheme scheme = ColorScheme.LIGHT;
        BufferedImage image = new BufferedImage(WIDTH, 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scheme.diagramBackground());
        graphics.fillRect(0, 0, WIDTH, 60);
        NowHandle.paint(graphics, scheme, usable(100), 100, WIDTH, 60);
        graphics.dispose();

        assertThat(new Color(image.getRGB(84, 36))).as("16 px from the middle: inside").isEqualTo(scheme.waveNow());
        assertThat(new Color(image.getRGB(66, 36))).as("beyond the 32 px of width").isEqualTo(scheme.diagramBackground());
    }
}
