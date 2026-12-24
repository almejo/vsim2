package cl.almejo.vsim.ui.riscv;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.riscv.Rv32Csr;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.RiscvCoreInspectorFace;
import cl.almejo.vsim.ui.paint.RiscvCoreSamples;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** What Propiedades shows for a «CPU RISC-V»: the face, every control register and the legend of the colours. */
class RiscvCoreRowsTest {

    private OpenDocument openDocument;
    private final AtomicReference<VisibleState> shown = new AtomicReference<>(VisibleState.NONE);
    private RiscvCoreRows rows;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        rows = new RiscvCoreRows(openDocument, () -> ColorScheme.LIGHT, opened -> new SimulationSnapshot(0, 0, 0,
                true, Map.of(), Map.of("c1", shown.get()), List.of(), Optional.empty()));
    }

    @AfterEach
    void close() {
        Messages.initialize(Messages.SPANISH);
        openDocument.close();
    }

    private static final class Recorder implements PropertiesPanel.Rows {
        private final List<String> sections = new ArrayList<>();
        private final List<java.awt.Component> wide = new ArrayList<>();

        @Override
        public void add(String caption, java.awt.Component editor) {
            wide.add(editor);
        }

        @Override
        public void addWide(java.awt.Component content) {
            wide.add(content);
        }

        @Override
        public void addSection(String title) {
            sections.add(title);
        }
    }

    private Recorder rowsOf(String typeId) {
        Component part = place(openDocument, typeId, 0, 0, Map.of());
        Recorder recorder = new Recorder();
        rows.addRows(part, recorder);
        return recorder;
    }

    private static JTable tableIn(Container root) {
        for (java.awt.Component child : root.getComponents()) {
            if (child instanceof JTable table) {
                return table;
            }
            if (child instanceof Container container && tableIn(container) != null) {
                return tableIn(container);
            }
        }
        return null;
    }

    @Test
    void anotherPartGetsNoRows() {
        assertThat(rowsOf(StandardComponentTypes.RAM).sections).isEmpty();
    }

    @Test
    void theProcessorHasItsStateItsControlRegistersAndTheLegend() {
        Recorder recorder = rowsOf(StandardComponentTypes.RISCV_CORE);

        assertThat(recorder.sections).containsExactly("Estado de la CPU", "Registros de control (CSR)", "Colores");
        assertThat(recorder.wide).anyMatch(component -> RiscvCoreRows.FACE_NAME.equals(component.getName()));
        assertThat(recorder.wide).anyMatch(component -> RiscvCoreRows.LEGEND_NAME.equals(component.getName()));
    }

    @Test
    void everyControlRegisterIsListedWithItsNameAndValueTheUsefulOnesFirst() {
        shown.set(RiscvCoreSamples.after(3, RiscvCoreSamples.MOCKUP_PROGRAM));
        Recorder recorder = rowsOf(StandardComponentTypes.RISCV_CORE);
        JTable table = recorder.wide.stream().filter(JScrollPane.class::isInstance)
                .map(component -> tableIn((Container) component)).findFirst().orElseThrow();

        List<String> names = new ArrayList<>();
        for (int row = 0; row < table.getRowCount(); row++) {
            names.add((String) table.getValueAt(row, 0));
        }

        assertThat(names).hasSize(Rv32Csr.addresses().size())
                .containsExactlyInAnyOrderElementsOf(Rv32Csr.addresses().stream().map(Rv32Csr::name).toList());
        assertThat(names.indexOf("mepc")).isLessThan(12);
        assertThat(table.getValueAt(names.indexOf("misa"), 1)).isEqualTo("40101105");
    }

    @Test
    void theFaceIsPaintedAndNamedForScreenReaders() {
        shown.set(RiscvCoreSamples.after(4, RiscvCoreSamples.MOCKUP_PROGRAM));

        assertThat(RiscvCoreInspectorFace.summary(shown.get())).contains("0000000C", "sb a0,0(a1)", "máquina");
        assertThat(rowsOf(StandardComponentTypes.RISCV_CORE).wide.getFirst().getAccessibleContext()
                .getAccessibleName()).contains("CPU RISC-V", "sb a0,0(a1)");
    }

    @Test
    void aStoppedProcessorIsSaidSoInItsSummary() {
        assertThat(RiscvCoreInspectorFace.summary(RiscvCoreSamples.after(1, RiscvCoreSamples.ECALL_PROGRAM)))
                .contains("Detenida: ecall", "mtvec");
    }
}
