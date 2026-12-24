package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.EditorFixture;
import cl.almejo.vsim.ui.paint.ComponentDrawing;
import cl.almejo.vsim.ui.tools.SelectTool;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.Container;
import java.awt.geom.Rectangle2D;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.onEventThread;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.tools.TestToolContext.at;
import static org.assertj.core.api.Assertions.assertThat;

/** A click on a summary of «Compacta» in an editor view: the block's tab of Propiedades comes into sight. */
class DmgCpuSummaryClickTest {

    private EditorFixture fixture;
    private EditorView view;
    private Runnable uninstall;
    private Component chip;

    @BeforeEach
    void create() {
        fixture = EditorFixture.create();
        view = fixture.view();
        uninstall = new DmgCpuExtension().install(view);
        chip = place(fixture.openDocument(), StandardComponentTypes.DMG_CPU, 0, 0,
                Map.of(DmgCpuTypes.FORM, DmgCpuTypes.FORM_COMPACT));
        fixture.openDocument().history().clear();
    }

    @AfterEach
    void close() {
        uninstall.run();
        fixture.close();
    }

    /** The summaries are 214 wide and 26 high, 29 apart from 68, in a block 184 high, 6 under the middle. */
    private void clickSummary(int row) {
        Rectangle2D box = ComponentDrawing.documentBounds(
                fixture.openDocument().registry().typeOf(chip), chip);
        double x = box.getCenterX() / GridPoint.PIXELS_PER_UNIT;
        double y = (box.getCenterY() - 92 + 6 + 68 + row * 29 + 13) / GridPoint.PIXELS_PER_UNIT;
        SelectTool tool = new SelectTool();
        onEventThread(() -> {
            tool.mousePressed(view.canvas(), at(x, y));
            tool.mouseReleased(view.canvas(), at(x, y));
        });
    }

    private static JTabbedPane tabs(Container root) {
        for (java.awt.Component child : root.getComponents()) {
            if (child instanceof JTabbedPane tabbed && DmgCpuRows.TABS_NAME.equals(child.getName())) {
                return tabbed;
            }
            if (child instanceof Container container) {
                JTabbedPane found = tabs(container);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private String shownTab() {
        return tabs(view.inspector()).getSelectedComponent().getName();
    }

    private void showAnotherSection() {
        view.inspector().addTab("other", "Otra", InspectorPanel.NOTES_ICON, new JPanel());
        view.inspector().showTab("other");
    }

    @Test
    void theClosedPanelOpensOnPropiedadesWithTheTabOfTheSummary() {
        onEventThread(view.inspector()::close);

        clickSummary(2);

        assertThat(view.inspector().isOpen()).isTrue();
        assertThat(view.inspector().selectedTab()).contains(InspectorPanel.PROPERTIES);
        assertThat(view.selection().ids()).containsExactly(chip.id());
        assertThat(shownTab()).isEqualTo(DmgCpuRows.TAB_PREFIX + DmgCpuTypes.BLOCK_SOUND);
        assertThat(fixture.openDocument().history().canUndo()).isFalse();
    }

    @Test
    void aPanelThatShowsSomethingElseGoesToPropiedadesAndALaterClickChangesTheTab() {
        onEventThread(this::showAnotherSection);

        clickSummary(1);
        assertThat(view.inspector().selectedTab()).contains(InspectorPanel.PROPERTIES);
        assertThat(shownTab()).isEqualTo(DmgCpuRows.TAB_PREFIX + DmgCpuTypes.BLOCK_VIDEO);

        clickSummary(3);
        assertThat(shownTab()).isEqualTo(DmgCpuRows.TAB_PREFIX + DmgCpuTypes.BLOCK_SYSTEM);
    }
}
