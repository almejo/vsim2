package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.ElementBoxes;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Measures how long the map's picture of a CPU-sized circuit takes to build (spec §4.3: over ~16 ms on the EDT moves
 * the rasterizing to a background executor). Publishes the time through JUnit's {@link TestReporter} (the IDE and
 * JUnit's console show it; Gradle's report does not); asserts only that the picture was built, so a loaded machine
 * never fails the suite.
 */
class MapPictureBuildTimeTest {

    private static final int COLUMNS = 50;
    private static final int ROWS = 30;
    private static final int SPACING = 14;
    private static final int WARM_UP_BUILDS = 10;
    private static final int MEASURED_BUILDS = 31;

    /** About 1 500 parts in blocks under 20 titled frames, two wires per part: the size of «CPU grande». */
    private record CpuSizedContent(List<MapItem> items, List<MapLine> lines) implements MapContent {

        static CpuSizedContent build() {
            List<MapItem> items = new ArrayList<>();
            List<MapLine> lines = new ArrayList<>();
            for (int frame = 0; frame < 20; frame++) {
                int frameX = (frame % 5) * COLUMNS / 5 * SPACING;
                int frameY = (frame / 5) * ROWS / 4 * SPACING;
                items.add(new MapItem(MapItem.Kind.FRAME,
                        new Bounds(frameX, frameY, COLUMNS / 5 * SPACING - 4, ROWS / 4 * SPACING - 4),
                        "Bloque número " + frame));
            }
            for (int column = 0; column < COLUMNS; column++) {
                for (int row = 0; row < ROWS; row++) {
                    int x = column * SPACING + 2;
                    int y = row * SPACING + 2;
                    items.add(new MapItem(MapItem.Kind.PART, new Bounds(x, y, 6, 4), "Y"));
                    lines.add(new MapLine(new GridPoint(x + 6, y + 2), new GridPoint(x + SPACING + 2, y + 2)));
                    lines.add(new MapLine(new GridPoint(x + 8, y + 2), new GridPoint(x + 8, y + SPACING)));
                }
            }
            items.add(new MapItem(MapItem.Kind.NOTE, new Bounds(10, ROWS * SPACING + 10, 40, 12), ""));
            return new CpuSizedContent(List.copyOf(items), List.copyOf(lines));
        }

        @Override
        public long revision() {
            return 1;
        }

        @Override
        public Optional<Bounds> extent() {
            return items.stream().map(MapItem::bounds).reduce(Bounds::union);
        }
    }

    @Test
    void aCpuSizedCircuitBuildsItsPictureInAFewMilliseconds(TestReporter reporter) {
        CpuSizedContent content = CpuSizedContent.build();
        MapColours colours = MapColours.of(ColorScheme.LIGHT);

        long largeHiDpi = medianNanos(content, new Dimension(460, 300), 2.0, colours);
        long mediumPlain = medianNanos(content, new Dimension(220, 140), 1.0, colours);

        reporter.publishEntry("buildTime", String.format(Locale.ROOT,
                "%d items, %d wires: large at 200 %% %.2f ms, medium at 100 %% %.2f ms (median of %d)",
                content.items().size(), content.lines().size(), largeHiDpi / 1e6, mediumPlain / 1e6,
                MEASURED_BUILDS));
        assertThat(content.items()).hasSizeGreaterThan(1_500);
    }

    @Test
    void theCpuGrandeSampleBuildsItsPictureInAFewMilliseconds(TestReporter reporter) throws Exception {
        OpenDocument document = OpenDocument.open(
                Path.of("src/test/resources/cl/almejo/vsim/ui/minimap/cpu-grande.vsim"),
                StandardComponentTypes.registry());
        long boxesStart = System.nanoTime();
        MapContent content = new ElementBoxes(() -> document);
        int itemCount = content.items().size();
        long boxesNanos = System.nanoTime() - boxesStart;
        MapColours colours = MapColours.of(ColorScheme.LIGHT);

        long largeHiDpi = medianNanos(content, new Dimension(460, 300), 2.0, colours);
        long mediumPlain = medianNanos(content, new Dimension(220, 140), 1.0, colours);

        reporter.publishEntry("buildTime", String.format(Locale.ROOT,
                "cpu-grande: %d items, %d wires, boxes %.2f ms: large at 200 %% %.2f ms, medium at 100 %% %.2f ms"
                        + " (median of %d)", itemCount, content.lines().size(), boxesNanos / 1e6, largeHiDpi / 1e6,
                mediumPlain / 1e6, MEASURED_BUILDS));
        assertThat(itemCount).isPositive();
    }

    private static long medianNanos(MapContent content, Dimension size, double deviceScale, MapColours colours) {
        for (int build = 0; build < WARM_UP_BUILDS; build++) {
            new MapPicture().image(content, size, deviceScale, colours);
        }
        long[] durations = new long[MEASURED_BUILDS];
        for (int build = 0; build < MEASURED_BUILDS; build++) {
            long start = System.nanoTime();
            BufferedImage image = new MapPicture().image(content, size, deviceScale, colours);
            durations[build] = System.nanoTime() - start;
            assertThat(image.getWidth()).isEqualTo((int) Math.ceil(size.width * deviceScale));
        }
        Arrays.sort(durations);
        return durations[MEASURED_BUILDS / 2];
    }
}
