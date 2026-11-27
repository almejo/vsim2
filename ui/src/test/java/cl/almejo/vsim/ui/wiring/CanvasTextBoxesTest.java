package cl.almejo.vsim.ui.wiring;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.NoteStyle;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CanvasTextBoxesTest {

    @Test
    void aFreeTextBoxStartsAtItsPositionAndHasSomeWidth() {
        TextLabel label = new TextLabel(new ElementId("t1"), new GridPoint(5, 6), "Hola", NoteStyle.PLAIN);
        Bounds bounds = new CanvasTextBoxes(null).freeText(label);
        assertThat(bounds.x()).isEqualTo(5);
        assertThat(bounds.y()).isEqualTo(6);
        assertThat(bounds.width()).isGreaterThanOrEqualTo(1);
    }
}
