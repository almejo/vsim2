package cl.almejo.vsim.ui.cpu6502;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.Cpu6502InspectorFace.Meaning;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** What Propiedades shows for a «CPU 6502 (W65C02S)»: its panels live, and a line per colour they use. */
class Cpu6502RowsTest {

    private OpenDocument openDocument;
    private Cpu6502Rows rows;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        rows = new Cpu6502Rows(openDocument, () -> ColorScheme.LIGHT, opened -> new SimulationSnapshot(0, 0, 0, true,
                Map.of(), Map.of("cpu", VisibleState.NONE), List.of(), Optional.empty()));
    }

    @AfterEach
    void close() {
        Messages.initialize(Messages.SPANISH);
        openDocument.close();
    }

    /** Keeps what the rows add. */
    private static final class Recorder implements PropertiesPanel.Rows {
        private final List<String> sections = new ArrayList<>();
        private final List<java.awt.Component> contents = new ArrayList<>();

        @Override
        public void add(String caption, java.awt.Component editor) {
            contents.add(editor);
        }

        @Override
        public void addWide(java.awt.Component content) {
            contents.add(content);
        }

        @Override
        public void addSection(String title) {
            sections.add(title);
        }
    }

    private Recorder rowsOf(String typeId) {
        Component part = openDocument.registry().require(typeId).newComponent(new ElementId("cpu"),
                new GridPoint(0, 0), Orientation.UPRIGHT, Map.of(), "");
        Recorder recorder = new Recorder();
        rows.addRows(part, recorder);
        return recorder;
    }

    @Test
    void itShowsTheLiveFaceAndALinePerColour() {
        Recorder recorder = rowsOf(StandardComponentTypes.CPU_6502);

        assertThat(recorder.sections).containsExactly("Estado de la CPU", "Colores");
        assertThat(recorder.contents.getFirst().getName()).isEqualTo(Cpu6502Rows.FACE_NAME);
        assertThat(recorder.contents.getFirst().getAccessibleContext().getAccessibleName())
                .startsWith("CPU 6502 (W65C02S). PC ").contains("Reinicio");
        assertThat(((Container) recorder.contents.getLast()).getComponentCount())
                .isEqualTo(2 * Meaning.values().length);
    }

    @Test
    void anotherPartGetsNothing() {
        assertThat(rowsOf(StandardComponentTypes.GAME_BOY_CORE).contents).isEmpty();
    }
}
