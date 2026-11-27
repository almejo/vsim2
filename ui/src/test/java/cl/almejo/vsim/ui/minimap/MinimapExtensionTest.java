package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.EditorFixture;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.canvas.edges.EdgeHandle;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.MenuSlots;
import cl.almejo.vsim.ui.window.panes.CanvasPanes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Ver ▸ Mostrar ▸ «Minimapa»: the one switch, the arrows in every pane, and everything taken back when it goes. */
class MinimapExtensionTest {

    private static final Path RESOURCES = Path.of("src/test/resources/cl/almejo/vsim/ui/minimap");
    private static final String NAME = "Minimapa";

    private final AppPreferences preferences = AppPreferences.inMemory();
    private EditorFixture fixture;
    private EditorView view;
    private Runnable uninstall;

    private void open(String circuit) throws Exception {
        OpenDocument document = OpenDocument.open(RESOURCES.resolve(circuit + ".vsim"),
                StandardComponentTypes.registry());
        fixture = EditorFixture.around(document, preferences);
        view = fixture.view();
        CanvasPanes panes = view.canvasPanes();
        panes.setSize(1280, 800);
        panes.doLayout();
        view.canvas().applyViewState(new ViewState(1, 0, 0));
        uninstall = new MinimapExtension(pane -> Optional.empty()).install(view);
    }

    @AfterEach
    void close() {
        if (uninstall != null) {
            uninstall.run();
        }
        if (fixture != null) {
            fixture.close();
        }
    }

    private static List<EdgeArrowsHandle> arrowsOf(CircuitCanvas pane) {
        return pane.edgeHandles().stream().filter(EdgeArrowsHandle.class::isInstance)
                .map(EdgeArrowsHandle.class::cast).toList();
    }

    private static List<JCheckBoxMenuItem> items(EditorView target) {
        Optional<JMenu> show = MenuSlots.find(target.menu(MenuId.VIEW), MenuSlot.SHOW);
        List<JCheckBoxMenuItem> found = new ArrayList<>();
        for (Component child : show.map(JMenu::getMenuComponents).orElse(new Component[0])) {
            if (child instanceof JCheckBoxMenuItem item && NAME.equals(item.getText())) {
                found.add(item);
            }
        }
        return found;
    }

    @Test
    void theSwitchIsOnByDefaultAndHasACatalogEntryWithoutAKey() throws Exception {
        open("cpu-8-bits");
        assertThat(items(view)).hasSize(1);
        assertThat(items(view).getFirst().isSelected()).isTrue();
        assertThat(view.shortcutActions()).containsKey("view.minimap");
        assertThat(ShortcutCatalog.find("view.minimap")).isPresent();
        assertThat(ShortcutCatalog.find("view.minimap").orElseThrow().defaultStroke()).isEmpty();
    }

    @Test
    void aCircuitThatDoesNotFitGetsArrows() throws Exception {
        open("cpu-8-bits");
        EdgeArrowsHandle arrows = arrowsOf(view.canvas()).getFirst();
        Dimension size = view.canvas().getSize();
        assertThat(arrows.arrowAreas(size)).isNotEmpty();
    }

    @Test
    void aCircuitThatFitsHasNoArrows() throws Exception {
        open("alu-por-dentro");
        assertThat(arrowsOf(view.canvas())).hasSize(1);
        assertThat(arrowsOf(view.canvas()).getFirst().arrowAreas(view.canvas().getSize())).isEmpty();
    }

    @Test
    void turningTheSwitchOffTakesTheHandlesAwayAndOnBringsThemBack() throws Exception {
        open("cpu-8-bits");
        assertThat(arrowsOf(view.canvas())).hasSize(1);
        items(view).getFirst().doClick();
        assertThat(preferences.showMinimap()).isFalse();
        assertThat(arrowsOf(view.canvas())).isEmpty();
        preferences.setShowMinimap(true);
        assertThat(arrowsOf(view.canvas())).hasSize(1);
        assertThat(items(view).getFirst().isSelected()).isTrue();
    }

    @Test
    void everyPaneGetsItsOwnArrowsAndUnsplittingGivesThemBack() throws Exception {
        open("cpu-8-bits");
        CanvasPanes panes = view.canvasPanes();
        panes.split(CanvasPanes.Orientation.VERTICAL, 0.5);
        panes.doLayout();
        assertThat(view.panes()).hasSize(2);
        for (CircuitCanvas pane : view.panes()) {
            assertThat(arrowsOf(pane)).hasSize(1);
        }
        CircuitCanvas second = view.panes().get(1);
        panes.removeDivider(CanvasPanes.Orientation.VERTICAL);
        assertThat(view.panes()).hasSize(1);
        assertThat(arrowsOf(view.canvas())).hasSize(1);
        assertThat(arrowsOf(second)).isEmpty();
    }

    @Test
    void uninstallingRemovesEverything() throws Exception {
        open("cpu-8-bits");
        CircuitCanvas pane = view.canvas();
        int handlesBefore = pane.edgeHandles().size();
        uninstall.run();
        uninstall = null;
        assertThat(pane.edgeHandles()).hasSize(handlesBefore - 2);
        assertThat(pane.edgeHandles())
                .noneMatch(handle -> handle instanceof EdgeArrowsHandle || handle instanceof MinimapHandle);
        assertThat(items(view)).isEmpty();
        assertThat(view.shortcutActions()).doesNotContainKey("view.minimap");
    }

    private static List<MinimapHandle> mapsOf(CircuitCanvas pane) {
        return pane.edgeHandles().stream().filter(MinimapHandle.class::isInstance)
                .map(MinimapHandle.class::cast).toList();
    }

    @Test
    void theMapIsHiddenWhileTheCircuitFits() throws Exception {
        open("alu-por-dentro");
        assertThat(mapsOf(view.canvas())).hasSize(1);
        assertThat(mapsOf(view.canvas()).getFirst().area().isEmpty()).isTrue();
    }

    @Test
    void theMapShowsOnAHugeAlmostEmptyCircuit() throws Exception {
        open("enorme-casi-vacio");
        Rectangle map = mapsOf(view.canvas()).getFirst().area();
        assertThat(map.isEmpty()).isFalse();
        assertThat(map.getMaxX()).isEqualTo(view.canvas().getWidth() - MapPlacement.CORNER_GAP);
    }

    @Test
    void theArrowsKeepClearOfTheMap() throws Exception {
        open("enorme-casi-vacio");
        CircuitCanvas pane = view.canvas();
        Rectangle map = mapsOf(pane).getFirst().area();
        assertThat(arrowsOf(pane).getFirst().arrowAreas(pane.getSize()).values()).isNotEmpty()
                .noneMatch(map::intersects);
    }

    @Test
    void theSwitchTakesTheMapAwayToo() throws Exception {
        open("cpu-8-bits");
        assertThat(mapsOf(view.canvas())).hasSize(1);
        preferences.setShowMinimap(false);
        assertThat(mapsOf(view.canvas())).isEmpty();
    }

    @Test
    void theArrowsOfAHandleAreNeverInCaptures() throws Exception {
        open("cpu-8-bits");
        EdgeHandle handle = arrowsOf(view.canvas()).getFirst();
        assertThat(handle.shownInCaptures()).isFalse();
    }
}
