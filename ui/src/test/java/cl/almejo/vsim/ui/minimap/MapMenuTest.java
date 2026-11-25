package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** The map's context menu: «Mover a ▸» four corners, «Tamaño ▸» the three sizes, «Contraer». Never shown. */
class MapMenuTest {

    private final List<MapPlacement> applied = new ArrayList<>();

    @BeforeEach
    void spanish() {
        Messages.initialize(Locale.forLanguageTag("es"));
    }

    private JPopupMenu menuFor(MapPlacement placement) {
        return MapMenu.of(placement, applied::add);
    }

    private static List<String> textsOf(JMenu menu) {
        List<String> texts = new ArrayList<>();
        for (int index = 0; index < menu.getItemCount(); index++) {
            texts.add(menu.getItem(index).getText());
        }
        return texts;
    }

    @Test
    void itHasTheThreeEntriesOfTheSpec() {
        JPopupMenu menu = menuFor(MapPlacement.DEFAULT);
        assertThat(menu.getComponentCount()).isEqualTo(3);
        assertThat(((JMenuItem) menu.getComponent(0)).getText()).isEqualTo("Mover a");
        assertThat(((JMenuItem) menu.getComponent(1)).getText()).isEqualTo("Tamaño");
        assertThat(((JMenuItem) menu.getComponent(2)).getText()).isEqualTo("Contraer");
    }

    @Test
    void moveToSnapsIntoEachCorner() {
        JMenu moveTo = (JMenu) menuFor(new MapPlacement(MapCorner.BOTTOM_RIGHT, 140, 90, MapSize.LARGE, false))
                .getComponent(0);
        assertThat(textsOf(moveTo)).containsExactly("Arriba a la izquierda", "Arriba a la derecha",
                "Abajo a la izquierda", "Abajo a la derecha");
        moveTo.getItem(1).doClick();
        assertThat(applied).containsExactly(new MapPlacement(MapCorner.TOP_RIGHT, MapPlacement.CORNER_GAP,
                MapPlacement.CORNER_GAP, MapSize.LARGE, false));
    }

    @Test
    void sizeIsARadioChoiceThatFollowsTheCurrentSize() {
        JMenu size = (JMenu) menuFor(MapPlacement.DEFAULT).getComponent(1);
        assertThat(textsOf(size)).containsExactly("Chico", "Mediano", "Grande");
        assertThat(size.getItem(1)).isInstanceOf(JRadioButtonMenuItem.class);
        assertThat(size.getItem(1).isSelected()).isTrue();
        assertThat(size.getItem(0).isSelected()).isFalse();
        size.getItem(2).doClick();
        assertThat(applied).containsExactly(MapPlacement.DEFAULT.withSize(MapSize.LARGE));
    }

    @Test
    void collapseIsACheckItemThatTogglesIt() {
        JCheckBoxMenuItem collapse = (JCheckBoxMenuItem) menuFor(MapPlacement.DEFAULT).getComponent(2);
        assertThat(collapse.isSelected()).isFalse();
        collapse.doClick();
        JCheckBoxMenuItem open = (JCheckBoxMenuItem) menuFor(MapPlacement.DEFAULT.withCollapsed(true)).getComponent(2);
        assertThat(open.isSelected()).isTrue();
        open.doClick();
        assertThat(applied).containsExactly(MapPlacement.DEFAULT.withCollapsed(true), MapPlacement.DEFAULT);
    }
}
