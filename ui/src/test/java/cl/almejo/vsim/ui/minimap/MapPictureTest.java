package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ColorSchemes;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class MapPictureTest {

    private static final MapColours COLOURS = new MapColours(new Color(0xFFFFFF), new Color(0xF0E0A0),
            new Color(0x808080), new Color(0xA00000), new Color(0x00C000), new Color(0x102030), new Color(0x8080FF),
            new Color(0x0050FF), new Color(0xFF0000));
    private static final Dimension MEDIUM_PICTURE = new Dimension(220, 140);
    private static final double NO_DEVICE_SCALE = 1.0;

    /** A map content fixed for the test: the extent is the union of everything, as a real content's. */
    private record FixedContent(long revision, List<MapItem> items, List<MapLine> lines) implements MapContent {

        @Override
        public Optional<Bounds> extent() {
            Optional<Bounds> fromItems = items.stream().map(MapItem::bounds).reduce(Bounds::union);
            Optional<Bounds> fromLines = lines.stream().map(line -> Bounds.of(line.start(), line.end()))
                    .reduce(Bounds::union);
            return fromItems.map(bounds -> fromLines.map(bounds::union).orElse(bounds)).or(() -> fromLines);
        }
    }

    private static MapItem part(int x, int y) {
        return new MapItem(MapItem.Kind.PART, new Bounds(x, y, 1, 1), "");
    }

    private static MapLine line(int startX, int startY, int endX, int endY) {
        return new MapLine(new GridPoint(startX, startY), new GridPoint(endX, endY));
    }

    private static int countPixels(BufferedImage image, Color colour) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                count += image.getRGB(x, y) == colour.getRGB() ? 1 : 0;
            }
        }
        return count;
    }

    /** Pixels close to {@code colour}: antialiased text and dots blend their edges into what lies behind. */
    private static int countLike(BufferedImage image, Color colour) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                Color pixel = new Color(image.getRGB(x, y));
                boolean near = Math.abs(pixel.getRed() - colour.getRed()) < 90
                        && Math.abs(pixel.getGreen() - colour.getGreen()) < 90
                        && Math.abs(pixel.getBlue() - colour.getBlue()) < 90;
                count += near ? 1 : 0;
            }
        }
        return count;
    }

    private static int countDifferentFrom(BufferedImage image, Color colour) {
        return image.getWidth() * image.getHeight() - countPixels(image, colour);
    }

    @Test
    void wiresAreLeftOutUnderAScaleOfEightHundredthsOfTheCircuitAtOneHundredPercent() {
        double pixelsPerUnitAtTheThreshold = 0.08 * GridPoint.PIXELS_PER_UNIT;

        assertThat(MapPicture.drawsWires(pixelsPerUnitAtTheThreshold)).isTrue();
        assertThat(MapPicture.drawsWires(pixelsPerUnitAtTheThreshold * 0.99)).isFalse();
    }

    @Test
    void aSmallCircuitShowsItsWires() {
        MapContent content = new FixedContent(1, List.of(part(0, 0), part(100, 40)), List.of(line(0, 20, 100, 20)));

        BufferedImage image = new MapPicture().image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, COLOURS);

        assertThat(countPixels(image, COLOURS.wire())).isGreaterThan(100);
    }

    @Test
    void aHugeCircuitLeavesItsWiresOut() {
        MapContent content = new FixedContent(1, List.of(part(0, 0), part(10_000, 4_000)),
                List.of(line(0, 2_000, 10_000, 2_000)));

        BufferedImage image = new MapPicture().image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, COLOURS);

        assertThat(countPixels(image, COLOURS.wire())).isZero();
    }

    @Test
    void aSparseCircuitKeepsEveryPartAtLeastThreePixelsWide() {
        MapContent content = new FixedContent(1, List.of(part(0, 0), part(10_000, 6_000)), List.of());

        BufferedImage image = new MapPicture().image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, COLOURS);

        assertThat(countPixels(image, COLOURS.part())).isGreaterThanOrEqualTo(2 * 3 * 3);
    }

    @Test
    void aCrowdedCircuitDrawsItsTinyPartsAsFaintDotsOfOneOrTwoPixels() {
        List<MapItem> parts = new ArrayList<>();
        for (int index = 0; index < 200; index++) {
            parts.add(part(index * 50, 0));
        }
        parts.add(part(5_000, 6_000));
        MapContent content = new FixedContent(1, parts, List.of());

        BufferedImage image = new MapPicture().image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, COLOURS);

        assertThat(countPixels(image, COLOURS.part())).isZero();
        BufferedImage lonePart = image.getSubimage(image.getWidth() / 2 - 6, image.getHeight() - 30, 12, 30);
        assertThat(countDifferentFrom(lonePart, COLOURS.background())).isBetween(1, 4);
    }

    @Test
    void aFrameTitleThatFitsIsWrittenWhole() {
        FontMetrics metrics = metrics();

        assertThat(MapPicture.fittedTitle("ALU", 120, metrics)).contains("ALU");
    }

    @Test
    void aLongFrameTitleIsEllipsizedToTheFrameWidth() {
        FontMetrics metrics = metrics();

        Optional<String> title = MapPicture.fittedTitle("Búsqueda y decodificación de instrucciones", 80, metrics);

        assertThat(title).isPresent();
        assertThat(title.orElseThrow()).startsWith("Bú").endsWith("…");
        assertThat(metrics.stringWidth(title.orElseThrow())).isLessThanOrEqualTo(80 - 2 * MapPicture.TITLE_INSET);
    }

    @Test
    void aFrameUnderFortyPixelsWideHasNoTitle() {
        assertThat(MapPicture.fittedTitle("A", 39.9, metrics())).isEmpty();
    }

    @Test
    void aNarrowFrameOnTheMapShowsNoTitleAndAWideOneDoes() {
        MapItem wideFrame = new MapItem(MapItem.Kind.FRAME, new Bounds(0, 0, 300, 100), "Banco de registros");
        MapItem narrowFrame = new MapItem(MapItem.Kind.FRAME, new Bounds(0, 0, 10, 100), "Banco de registros");
        MapItem farPart = part(300, 100);

        BufferedImage wide = new MapPicture().image(new FixedContent(1, List.of(wideFrame, farPart), List.of()),
                MEDIUM_PICTURE, NO_DEVICE_SCALE, COLOURS);
        BufferedImage narrow = new MapPicture().image(new FixedContent(1, List.of(narrowFrame, farPart), List.of()),
                MEDIUM_PICTURE, NO_DEVICE_SCALE, COLOURS);

        assertThat(countLike(wide, COLOURS.frameTitle())).isPositive();
        assertThat(countLike(narrow, COLOURS.frameTitle())).isZero();
    }

    @Test
    void aFrameTitleStaysReadableOverAFrameFullOfParts() {
        MapItem frame = new MapItem(MapItem.Kind.FRAME, new Bounds(0, 0, 300, 100), "Banco de registros");
        List<MapItem> crowded = new ArrayList<>(List.of(frame));
        for (int x = 0; x < 300; x += 4) {
            for (int y = 0; y < 40; y += 4) {
                crowded.add(new MapItem(MapItem.Kind.PART, new Bounds(x, y, 4, 4), ""));
            }
        }

        BufferedImage alone = new MapPicture().image(new FixedContent(1, List.of(frame), List.of()), MEDIUM_PICTURE,
                NO_DEVICE_SCALE, COLOURS);
        BufferedImage full = new MapPicture().image(new FixedContent(1, crowded, List.of()), MEDIUM_PICTURE,
                NO_DEVICE_SCALE, COLOURS);

        assertThat(countLike(full, COLOURS.frameTitle()))
                .as("the parts must not cover the title")
                .isGreaterThanOrEqualTo(countLike(alone, COLOURS.frameTitle()) * 9 / 10);
    }

    @Test
    void theSameContentSizeAndColoursReuseTheCachedImage() {
        MapPicture picture = new MapPicture();
        MapContent content = new FixedContent(1, List.of(part(0, 0), part(100, 40)), List.of());
        MapColours sameColours = new MapColours(COLOURS.background(), COLOURS.frameFill(), COLOURS.frameOutline(),
                COLOURS.frameTitle(), COLOURS.wire(), COLOURS.part(), COLOURS.note(), COLOURS.viewBox(),
                COLOURS.problem());

        BufferedImage first = picture.image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, COLOURS);
        BufferedImage second = picture.image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, sameColours);

        assertThat(second).isSameAs(first);
    }

    @Test
    void otherColoursRebuildTheImage() {
        MapPicture picture = new MapPicture();
        MapContent content = new FixedContent(1, List.of(part(0, 0), part(100, 40)), List.of());

        BufferedImage light = picture.image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, MapColours.of(ColorScheme.LIGHT));
        BufferedImage dark = picture.image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, MapColours.of(ColorSchemes.DARK));

        assertThat(dark).isNotSameAs(light);
        assertThat(dark.getRGB(0, 0)).isNotEqualTo(light.getRGB(0, 0));
    }

    @Test
    void aNewRevisionOrAnotherSizeRebuildsTheImage() {
        MapPicture picture = new MapPicture();
        List<MapItem> items = List.of(part(0, 0), part(100, 40));

        BufferedImage first = picture.image(new FixedContent(1, items, List.of()), MEDIUM_PICTURE, NO_DEVICE_SCALE,
                COLOURS);
        BufferedImage moved = picture.image(new FixedContent(2, items, List.of()), MEDIUM_PICTURE, NO_DEVICE_SCALE,
                COLOURS);
        BufferedImage resized = picture.image(new FixedContent(2, items, List.of()), new Dimension(150, 90),
                NO_DEVICE_SCALE, COLOURS);

        assertThat(moved).isNotSameAs(first);
        assertThat(resized).isNotSameAs(moved);
    }

    @Test
    void theImageIsBuiltAtDevicePixels() {
        MapContent content = new FixedContent(1, List.of(part(0, 0), part(100, 40)), List.of());

        BufferedImage image = new MapPicture().image(content, MEDIUM_PICTURE, 2.0, COLOURS);

        assertThat(image.getWidth()).isEqualTo(440);
        assertThat(image.getHeight()).isEqualTo(280);
    }

    @Test
    void theCircuitKeepsItsProportionsCentredInThePicture() {
        MapPicture picture = new MapPicture();
        MapContent content = new FixedContent(1, List.of(part(0, 0), part(92, 92)), List.of());

        picture.image(content, MEDIUM_PICTURE, NO_DEVICE_SCALE, COLOURS);

        assertThat(picture.scale()).isCloseTo((140 - 2.0 * MapPicture.MARGIN) / 93, within(1e-9));
        Point2D centre = picture.gridToMap(46.5, 46.5);
        assertThat(centre.getX()).isCloseTo(110, within(1e-9));
        assertThat(centre.getY()).isCloseTo(70, within(1e-9));
    }

    @Test
    void mapToGridUndoesGridToMap() {
        MapPicture picture = new MapPicture();
        picture.image(new FixedContent(1, List.of(part(-40, 10), part(300, 90)), List.of()), MEDIUM_PICTURE,
                NO_DEVICE_SCALE, COLOURS);

        Point2D onTheMap = picture.gridToMap(123, 45);
        Point2D back = picture.mapToGrid(onTheMap.getX(), onTheMap.getY());

        assertThat(back.getX()).isCloseTo(123, within(1e-9));
        assertThat(back.getY()).isCloseTo(45, within(1e-9));
    }

    @Test
    void aViewBoxUnderTenPixelsIsMarkedWithARing() {
        assertThat(MapPicture.needsRing(new Rectangle2D.Double(0, 0, 9.9, 40))).isTrue();
        assertThat(MapPicture.needsRing(new Rectangle2D.Double(0, 0, 40, 9.9))).isTrue();
        assertThat(MapPicture.needsRing(new Rectangle2D.Double(0, 0, 10, 10))).isFalse();
    }

    @Test
    void theRingIsPaintedAroundATinyViewBox() {
        MapPicture picture = new MapPicture();
        picture.image(new FixedContent(1, List.of(part(0, 0), part(10_000, 6_000)), List.of()), MEDIUM_PICTURE,
                NO_DEVICE_SCALE, COLOURS);
        BufferedImage frame = blank();

        Graphics2D graphics = frame.createGraphics();
        picture.paintViewBox(graphics, new Rectangle2D.Double(5_000, 3_000, 10, 10), COLOURS);
        graphics.dispose();

        Point2D centre = picture.gridToMap(5_005, 3_005);
        int ringPixels = 0;
        for (int x = (int) centre.getX() + 4; x < (int) centre.getX() + 16; x++) {
            ringPixels += sameHue(frame.getRGB(x, (int) centre.getY()), COLOURS.viewBox()) ? 1 : 0;
        }
        assertThat(ringPixels).isPositive();
    }

    @Test
    void aProblemDotIsAtLeastFivePixelsAcrossOnAHugeCircuit() {
        MapPicture picture = new MapPicture();
        picture.image(new FixedContent(1, List.of(part(0, 0), part(10_000, 6_000)), List.of()), MEDIUM_PICTURE,
                NO_DEVICE_SCALE, COLOURS);
        BufferedImage frame = blank();

        Graphics2D graphics = frame.createGraphics();
        picture.paintProblems(graphics, List.of(new MapProblem(new Bounds(5_000, 3_000, 1, 1), "Entrada sin conectar")),
                COLOURS);
        graphics.dispose();

        assertThat(countLike(frame, COLOURS.problem())).isGreaterThanOrEqualTo(5 * 3);
    }

    @Test
    void aProblemWithAWideBoxIsStillASmallDot() {
        MapPicture picture = new MapPicture();
        picture.image(new FixedContent(1, List.of(part(0, 0), part(200, 120)), List.of()), MEDIUM_PICTURE,
                NO_DEVICE_SCALE, COLOURS);
        BufferedImage frame = blank();

        Graphics2D graphics = frame.createGraphics();
        picture.paintProblems(graphics, List.of(new MapProblem(new Bounds(0, 0, 200, 120), "Cortocircuito")),
                COLOURS);
        graphics.dispose();

        int dotSide = 9; // 7 px and a pixel of antialiasing on each side
        assertThat(countLike(frame, COLOURS.problem())).isBetween(5 * 3, dotSide * dotSide);
    }

    private static boolean sameHue(int rgb, Color colour) {
        Color pixel = new Color(rgb);
        return pixel.getBlue() > pixel.getRed() + 60 && colour.getBlue() > colour.getRed();
    }

    private static BufferedImage blank() {
        BufferedImage image = new BufferedImage(MEDIUM_PICTURE.width, MEDIUM_PICTURE.height,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        graphics.dispose();
        return image;
    }

    private static FontMetrics metrics() {
        Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        FontMetrics metrics = graphics.getFontMetrics(new Font(Font.SANS_SERIF, Font.BOLD, 10));
        graphics.dispose();
        return metrics;
    }
}
