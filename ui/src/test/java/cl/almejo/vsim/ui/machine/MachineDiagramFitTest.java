package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Fitting a machine's diagram to a small room: the miniature of Moore ⇄ Mealy and the preview of «¿Qué máquina es?». */
class MachineDiagramFitTest {

    @Test
    void aDiagramGoesInTheMiddleNeverPastItsRealSize() {
        AffineTransform fit = MachineDiagramFit.fitting(new Rectangle2D.Double(0, 0, 100, 50), 400, 300, 10);

        assertThat(fit.getScaleX()).isEqualTo(1.0);
        Point2D centre = fit.transform(new Point2D.Double(50, 25), null);
        assertThat(centre.getX()).isCloseTo(200, within(0.001));
        assertThat(centre.getY()).isCloseTo(150, within(0.001));
    }

    @Test
    void aBigDiagramShrinksToFitAndAHugeOneStillDraws() {
        assertThat(MachineDiagramFit.fitting(new Rectangle2D.Double(0, 0, 760, 100), 400, 300, 10).getScaleX())
                .isCloseTo(0.5, within(0.001));
        assertThat(MachineDiagramFit.fitting(new Rectangle2D.Double(0, 0, 1_000_000, 10), 400, 300, 10)
                .getScaleX()).isEqualTo(MachineDiagramFit.SMALLEST_SCALE);
    }

    @Test
    void theMiniatureFollowsTheInterfaceSize() {
        MachineMiniature miniature = new MachineMiniature(MachineFixtures.detector(), () -> ColorScheme.LIGHT);

        assertThat(miniature.getPreferredSize()).isEqualTo(new Dimension(UIScale.scale(300), UIScale.scale(190)));
    }
}
