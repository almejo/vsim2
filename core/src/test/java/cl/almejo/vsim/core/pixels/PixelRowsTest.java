package cl.almejo.vsim.core.pixels;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** The image of a pixel screen: rows copied on write, so whoever was given one never sees it change. */
class PixelRowsTest {

    private static final int WIDTH = 40;
    private static final int HEIGHT = 12;

    /** The numbers of {@code image} in a table; -1 where a pixel is unknown. */
    private static int[][] numbersOf(PixelImage image) {
        int[][] numbers = new int[image.height()][image.width()];
        for (int y = 0; y < image.height(); y++) {
            for (int x = 0; x < image.width(); x++) {
                numbers[y][x] = image.unknown(x, y) ? -1 : image.number(x, y);
            }
        }
        return numbers;
    }

    @Test
    void everyPixelReadsBackForEveryNumberOfBits() {
        for (int bits : PixelFormat.BITS) {
            PixelRows rows = new PixelRows(WIDTH, HEIGHT, bits);
            int[][] expected = new int[HEIGHT][WIDTH];
            Random random = new Random(bits);
            for (int write = 0; write < 2_000; write++) {
                int row = random.nextInt(HEIGHT);
                int column = random.nextInt(WIDTH);
                boolean unknown = random.nextInt(5) == 0;
                int number = random.nextInt(1 << bits);
                rows.write(row, column, number, unknown);
                expected[row][column] = unknown ? -1 : number;
            }
            assertThat(numbersOf(rows.share())).as("%d bits", bits).isDeepEqualTo(expected);
        }
    }

    @Test
    void aSharedImageNeverChangesAndTheRowsNobodyWroteAreTheSameObjects() {
        PixelRows rows = new PixelRows(WIDTH, HEIGHT, 4);
        for (int row = 0; row < HEIGHT; row++) {
            rows.write(row, row, 9, row == 3);
        }
        PixelImage before = rows.share();
        int[][] numbersBefore = numbersOf(before);

        rows.write(5, 0, 7, false);
        rows.write(5, 1, 7, true);
        PixelImage after = rows.share();

        assertThat(numbersOf(before)).isDeepEqualTo(numbersBefore);
        assertThat(after.number(0, 5)).isEqualTo(7);
        for (int row = 0; row < HEIGHT; row++) {
            if (row == 5) {
                assertThat(after.rowIdentity(row)).isNotSameAs(before.rowIdentity(row));
            } else {
                assertThat(after.rowIdentity(row)).as("row %d", row).isSameAs(before.rowIdentity(row));
            }
        }
    }

    @Test
    void sharingAgainWithNothingWrittenGivesTheSameImage() {
        PixelRows rows = new PixelRows(WIDTH, HEIGHT, 2);
        rows.write(1, 1, 3, false);
        PixelImage image = rows.share();

        assertThat(rows.share()).isSameAs(image);
        rows.write(1, 1, 3, false);
        assertThat(rows.share()).as("the same number changes no row").isSameAs(image);
    }

    @Test
    void clearingLeavesEveryPixelAtZeroAndKnown() {
        PixelRows rows = new PixelRows(WIDTH, HEIGHT, 8);
        rows.write(2, 3, 200, false);
        rows.write(4, 5, 0, true);
        PixelImage drawn = rows.share();

        assertThat(rows.clear()).isTrue();

        assertThat(numbersOf(rows.share())).isDeepEqualTo(new int[HEIGHT][WIDTH]);
        assertThat(drawn.number(3, 2)).isEqualTo(200);
        assertThat(rows.clear()).as("nothing left to clear").isFalse();
    }

    @Test
    void aRestoredImageIsSharedAndNeverWritten() {
        PixelRows rows = new PixelRows(WIDTH, HEIGHT, 1);
        rows.write(0, 0, 1, false);
        PixelImage saved = rows.share();
        rows.write(0, 1, 1, false);

        rows.restore(saved);
        assertThat(rows.share()).isSameAs(saved);
        rows.write(0, 2, 1, false);

        assertThat(saved.number(2, 0)).isZero();
        assertThat(saved.number(1, 0)).isZero();
        assertThat(rows.share().number(2, 0)).isEqualTo(1);
        assertThat(rows.share().number(1, 0)).isZero();
    }

    @Test
    void imagesAreEqualByTheirPixels() {
        PixelRows first = new PixelRows(WIDTH, HEIGHT, 2);
        PixelRows second = new PixelRows(WIDTH, HEIGHT, 2);
        first.write(3, 3, 2, false);
        second.write(3, 3, 1, false);
        assertThat(first.share()).isNotEqualTo(second.share());

        second.write(3, 3, 2, false);
        assertThat(first.share()).isEqualTo(second.share()).hasSameHashCodeAs(second.share());

        second.write(3, 3, 0, true);
        second.write(3, 3, 2, false);
        assertThat(first.share()).as("unknown once, written again").isEqualTo(second.share());
    }

    @Test
    void anImageCountsOnlyTheRowsAnotherOneDoesNotShare() {
        PixelRows rows = new PixelRows(640, 480, 16);
        PixelImage blank = rows.share();
        for (int row = 0; row < 480; row++) {
            rows.write(row, 0, 1, false);
        }
        PixelImage full = rows.share();
        rows.write(7, 1, 1, false);
        PixelImage next = rows.share();

        assertThat(full.estimatedBytes()).as("640 x 480 x 16 bits").isBetween(614_400L, 660_000L);
        assertThat(blank.estimatedBytes()).isLessThan(8_000);
        assertThat(full.estimatedBytesNotSharedWith(full)).isZero();
        assertThat(full.estimatedBytesNotSharedWith(next)).as("one row of 1280 bytes and the list of rows")
                .isBetween(1_280L, 1_280L + 8_000);
    }
}
