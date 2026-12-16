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
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
        return plot(axis, marks, scheme, new WaveformSnapshot(1, marks.now(), head, Map.of("a", trace, "b", trace)),
                List.of("a", "b"), ROWS_HEIGHT);
    }

    private static BufferedImage plot(TimeAxis axis, WaveMarks marks, ColorScheme scheme, WaveformSnapshot snapshot,
                                      List<String> channels, int height) {
        BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        WaveformPainter.paint(graphics, snapshot, channels, axis, new Dimension(WIDTH, height), scheme,
                new WaveformPainter.RowValues(Map.of(), Map.of(), Map.of()), marks);
        graphics.dispose();
        return image;
    }

    private static BufferedImage ruler(int nowMiddle, WaveMarks marks, ColorScheme scheme) {
        BufferedImage image = new BufferedImage(WIDTH, RULER, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scheme.diagramBackground());
        graphics.fillRect(0, 0, WIDTH, RULER);
        NowHandle.paint(graphics, scheme, marks, new NowHandle.Place(nowMiddle, WIDTH, RULER));
        graphics.dispose();
        return image;
    }

    private static WaveMarks usable(long now) {
        return new WaveMarks(now, true, false, Optional.empty(), false);
    }

    /** What a history that keeps from {@code oldest} on does not reach of {@code trace}, recorded until 300. */
    private static Optional<WithoutHistory> withoutHistory(OptionalLong oldest, Trace trace) {
        return WithoutHistory.of(new WaveformSnapshot(1, 300, Map.of("a", trace)), List.of("a"), oldest, axis(), WIDTH);
    }

    private static WaveMarks withHistoryFrom(long oldest, Trace trace) {
        return new WaveMarks(300, true, false, withoutHistory(OptionalLong.of(oldest), trace), false);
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
    void theLineOfNowReachesTheBottomOfThePlotUnderTheRowsButIsNotThereWithoutRows() {
        ColorScheme scheme = ColorScheme.LIGHT;
        Trace trace = trace(0);
        WaveformSnapshot snapshot = new WaveformSnapshot(1, 100, Map.of("a", trace, "b", trace));
        int height = ROWS_HEIGHT + 80;

        BufferedImage withRows = plot(axis(), usable(100), scheme, snapshot, List.of("a", "b"), height);
        BufferedImage withoutRows = plot(axis(), usable(100), scheme, snapshot, List.of(), height);

        assertThat(count(withRows, scheme.waveNow(), 100, 100, ROWS_HEIGHT, height - 1)).as("down to the bottom")
                .isEqualTo(height - ROWS_HEIGHT);
        assertThat(count(withoutRows, scheme.waveNow(), 0, WIDTH - 1, height / 2, height - 1)).isZero();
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
        assertThat(new Color(image.getRGB(94, 14))).as("above the body: the ruler")
                .isEqualTo(scheme.diagramBackground());
    }

    @Test
    void aHandleThatCannotBeUsedIsAGreyOutlineReadableOnItsBackgroundInEverySchemeAndHidesNothing() {
        WaveMarks off = new WaveMarks(100, false, false, Optional.empty(), false);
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
        WaveMarks off = new WaveMarks(100, false, false, Optional.empty(), false);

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
        WaveMarks withHistory = withHistoryFrom(200, trace(0));
        BufferedImage hatched = plot(axis, withHistory, scheme, 300, trace(0));
        BufferedImage plain = plot(axis, usable(300), scheme, 300, trace(0));

        assertThat(differences(hatched, plain, 0, 198)).as("veiled and hatched before the edge").isPositive();
        assertThat(count(hatched, scheme.waveEdge(), 199, 200, 45, 60)).as("the thin line at the edge")
                .isPositive();
        assertThat(count(plain, scheme.waveEdge(), 199, 200, 45, 60)).isZero();
        assertThat(differences(hatched, plain, 202, WIDTH - 1)).as("nothing after the edge").isZero();
    }

    @Test
    void thereIsNoHatchWhereThereAreNoWavesNorWhenTheHistoryReachesTheStart() {
        ColorScheme scheme = ColorScheme.LIGHT;
        TimeAxis axis = axis();
        WaveMarks withHistory = withHistoryFrom(200, trace(150));
        WaveMarks atZero = withHistoryFrom(0, trace(0));

        assertThat(differences(plot(axis, withHistory, scheme, 300, trace(150)),
                plot(axis, usable(300), scheme, 300, trace(150)), 0, 148)).as("no waves before 150").isZero();
        assertThat(differences(plot(axis, atZero, scheme, 300, trace(0)),
                plot(axis, usable(300), scheme, 300, trace(0)), 0, WIDTH - 1)).isZero();
    }

    @Test
    void theLineOfTheNewestInstantShowsOnlyWithAFuture() {
        ColorScheme scheme = ColorScheme.LIGHT;
        TimeAxis axis = axis();
        WaveMarks withFuture = new WaveMarks(100, true, false, Optional.empty(), false);
        WaveMarks noFuture = new WaveMarks(300, true, false, Optional.empty(), false);

        assertThat(count(plot(axis, withFuture, scheme, 300, trace(0)), scheme.waveEdge(), 299, 300, 45, 60))
                .isPositive();
        assertThat(count(plot(axis, noFuture, scheme, 300, trace(0)), scheme.waveEdge(), 299, 300, 45, 60))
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
        NowHandle.paint(graphics, scheme, usable(100), new NowHandle.Place(100, WIDTH, 60));
        graphics.dispose();

        assertThat(new Color(image.getRGB(84, 36))).as("16 px from the middle: inside").isEqualTo(scheme.waveNow());
        assertThat(new Color(image.getRGB(66, 36))).as("beyond the 32 px of width")
                .isEqualTo(scheme.diagramBackground());
    }

    @Test
    void theThinLinesAreNeutralAndReadableInEverySchemeSoTheyAreNotTakenForASignal() {
        for (String schemeId : ColorSchemes.ids()) {
            ColorScheme scheme = ColorSchemes.byId(schemeId).orElseThrow();
            Color edge = scheme.waveEdge();
            int spread = Math.max(edge.getRed(), Math.max(edge.getGreen(), edge.getBlue()))
                    - Math.min(edge.getRed(), Math.min(edge.getGreen(), edge.getBlue()));
            assertThat(spread).as(schemeId + ": a grey").isLessThan(40);
            assertThat(ReadableColors.contrast(edge, scheme.diagramBackground())).as(schemeId)
                    .isGreaterThanOrEqualTo(ReadableColors.MINIMUM_TEXT_CONTRAST);
        }
    }

    /** A plot of {@code plotHeight} with the two rows and a history that starts at 200, and what is under the rows. */
    private static BufferedImage withFoot(int plotHeight, OptionalLong historyFrom) {
        BufferedImage image = new BufferedImage(WIDTH, plotHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        ColorScheme scheme = ColorScheme.LIGHT;
        graphics.setColor(scheme.diagramBackground());
        graphics.fillRect(0, 0, WIDTH, plotHeight);
        WaveFoot.paintNoHistoryLabel(graphics, scheme, withoutHistory(historyFrom, trace(0)),
                new Rectangle(0, ROWS_HEIGHT, WIDTH, plotHeight - ROWS_HEIGHT));
        graphics.dispose();
        return image;
    }

    @Test
    void sinHistoriaIsWrittenUnderTheRowsNeverOverThem() {
        Color text = ColorScheme.LIGHT.waveEdge();
        BufferedImage image = withFoot(ROWS_HEIGHT + 40, OptionalLong.of(200));

        assertThat(count(image, text, 0, WIDTH - 1, ROWS_HEIGHT, ROWS_HEIGHT + 39)).isPositive();
        assertThat(count(image, text, 0, WIDTH - 1, 0, ROWS_HEIGHT - 1)).as("over the rows").isZero();
        assertThat(count(image, text, 201, WIDTH - 1, 0, ROWS_HEIGHT + 39)).as("after the edge").isZero();
    }

    @Test
    void withNoRoomUnderTheRowsOrNothingHatchedSinHistoriaIsLeftOut() {
        Color text = ColorScheme.LIGHT.waveEdge();

        assertThat(count(withFoot(ROWS_HEIGHT + 6, OptionalLong.of(200)), text, 0, WIDTH - 1, 0, ROWS_HEIGHT + 5))
                .as("no room").isZero();
        assertThat(count(withFoot(ROWS_HEIGHT + 40, OptionalLong.empty()), text, 0, WIDTH - 1, 0, ROWS_HEIGHT + 39))
                .as("the whole history").isZero();
    }

    @Test
    void theRowsOfThePlotAreNeverCoveredByTheLabel() {
        ColorScheme scheme = ColorScheme.LIGHT;
        TimeAxis axis = axis();
        WaveMarks withHistory = withHistoryFrom(200, trace(0));

        assertThat(count(plot(axis, withHistory, scheme, 300, trace(0)), scheme.waveEdge(), 0, 198, 0,
                ROWS_HEIGHT - 1)).isZero();
    }

    private static BufferedImage withChip(int plotHeight, long now, boolean dragging) {
        BufferedImage image = new BufferedImage(WIDTH, plotHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        WaveMarks marks = new WaveMarks(now, true, false, Optional.empty(), dragging);
        WaveFoot.paintTimeChip(graphics, ColorScheme.LIGHT, marks, axis(),
                new Rectangle(0, ROWS_HEIGHT, WIDTH, plotHeight - ROWS_HEIGHT), new Rectangle(0, 0, WIDTH, plotHeight));
        graphics.dispose();
        return image;
    }

    @Test
    void theTimeOfADragGoesUnderTheRowsWithRoomElseAtTheBottomOfWhatIsSeen() {
        Color red = ColorScheme.LIGHT.waveNow();
        BufferedImage roomy = withChip(ROWS_HEIGHT + 40, 200, true);
        assertThat(count(roomy, red, 0, WIDTH - 1, ROWS_HEIGHT, ROWS_HEIGHT + 39)).isPositive();
        assertThat(count(roomy, red, 0, WIDTH - 1, 0, ROWS_HEIGHT - 1)).as("over the rows").isZero();
        assertThat(count(roomy, red, 180, 220, ROWS_HEIGHT, ROWS_HEIGHT + 39)).as("under the line").isPositive();

        BufferedImage full = withChip(ROWS_HEIGHT, 200, true);
        assertThat(count(full, red, 0, WIDTH - 1, ROWS_HEIGHT - 4, ROWS_HEIGHT - 1)).as("at the bottom").isPositive();
        assertThat(count(withChip(ROWS_HEIGHT + 40, 200, false), red, 0, WIDTH - 1, 0, ROWS_HEIGHT + 39))
                .as("only while dragging").isZero();
    }

    @Test
    void atASideOfThePlotTheTimeOfADragIsWhole() {
        Color red = ColorScheme.LIGHT.waveNow();
        int middle = count(withChip(ROWS_HEIGHT + 40, 100, true), red, 0, WIDTH - 1, 0, ROWS_HEIGHT + 39);

        assertThat(count(withChip(ROWS_HEIGHT + 40, 399, true), red, 0, WIDTH - 1, 0, ROWS_HEIGHT + 39))
                .isCloseTo(middle, org.assertj.core.api.Assertions.within(60));
    }
}
