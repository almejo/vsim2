package cl.almejo.vsim.ui.canvas;

import org.junit.jupiter.api.Test;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class PlaceGridTest {

    private final PlaceGrid<Integer> grid = new PlaceGrid<>();

    @Test
    void anAreaFindsWhatAWalkOfEverythingWouldInTheSameOrder() {
        Random random = new Random(3);
        List<Rectangle2D> boxes = new ArrayList<>();
        for (int index = 0; index < 500; index++) {
            boxes.add(box(random, 4000, 40));
            grid.add(index, boxes.get(index));
        }
        for (int query = 0; query < 300; query++) {
            Rectangle2D area = box(random, 5000, query % 3 == 0 ? 3000 : 90);
            List<Integer> walked = new ArrayList<>();
            for (int index = 0; index < boxes.size(); index++) {
                if (boxes.get(index).intersects(area)) {
                    walked.add(index);
                }
            }

            assertThat(grid.touching(area)).isEqualTo(walked);
        }
    }

    private static Rectangle2D box(Random random, int reach, int side) {
        return new Rectangle2D.Double(random.nextInt(reach) - reach / 2.0, random.nextInt(reach) - reach / 2.0,
                1 + random.nextInt(side), 1 + random.nextInt(side) * (random.nextInt(9) == 0 ? 40 : 1));
    }

    @Test
    void aSmallAreaLooksOnlyAtWhatIsNear() {
        for (int index = 0; index < 1000; index++) {
            grid.add(index, new Rectangle2D.Double(index * 100, 0, 50, 50));
        }

        assertThat(grid.touching(new Rectangle2D.Double(50_000, 10, 20, 20))).containsExactly(500);
        assertThat(grid.lookedAt()).isLessThan(5);
    }

    @Test
    void withoutAnAreaEverythingIsFound() {
        grid.add(7, new Rectangle2D.Double(0, 0, 1, 1));
        grid.add(9, new Rectangle2D.Double(9000, 0, 1, 1));

        assertThat(grid.touching(null)).containsExactly(7, 9);
    }
}
