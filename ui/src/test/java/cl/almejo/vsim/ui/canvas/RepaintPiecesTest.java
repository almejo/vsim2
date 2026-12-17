package cl.almejo.vsim.ui.canvas;

import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class RepaintPiecesTest {

    private static final Rectangle PANE = new Rectangle(1600, 900);

    private final RepaintPieces pieces = new RepaintPieces(PANE);

    @Test
    void placesFarApartStayApart() {
        pieces.add(new Rectangle(0, 0, 20, 20));
        pieces.add(new Rectangle(1500, 800, 20, 20));

        assertThat(pieces.pieces()).containsExactly(new Rectangle(0, 0, 20, 20), new Rectangle(1500, 800, 20, 20));
        assertThat(pieces.takeMostOfThePane()).isFalse();
    }

    @Test
    void placesCloseTogetherAreOnePiece() {
        pieces.add(new Rectangle(100, 100, 20, 20));
        pieces.add(new Rectangle(140, 100, 20, 20));

        assertThat(pieces.pieces()).containsExactly(new Rectangle(100, 100, 60, 20));
    }

    @Test
    void whatIsOutOfThePaneIsLeftOut() {
        pieces.add(new Rectangle(-50, -50, 20, 20));
        pieces.add(new Rectangle(1590, 890, 50, 50));

        assertThat(pieces.pieces()).containsExactly(new Rectangle(1590, 890, 10, 10));
    }

    @Test
    void manyPlacesAreFewPiecesThatHaveThemAll() {
        Random random = new Random(7);
        List<Rectangle> places = new ArrayList<>();
        for (int count = 0; count < 200; count++) {
            Rectangle place = new Rectangle(random.nextInt(1500), random.nextInt(800), 5 + random.nextInt(60), 5);
            places.add(place);
            pieces.add(place);
        }

        assertThat(pieces.pieces()).hasSizeLessThanOrEqualTo(RepaintPieces.MAXIMUM);
        assertThat(places).allMatch(place -> pieces.pieces().stream().anyMatch(piece -> piece.contains(place)));
    }

    @Test
    void moreThanHalfOfThePaneIsMostOfIt() {
        pieces.add(new Rectangle(0, 0, 900, 900));

        assertThat(pieces.takeMostOfThePane()).isTrue();
    }
}
