package cl.almejo.vsim.ui.background;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import java.util.List;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static org.assertj.core.api.Assertions.assertThat;

/** Simulación ▸ «Seguir simulando en segundo plano»: it keeps this circuit; the preference keeps them all. */
class KeepRunningItemTest {

    private final AppPreferences preferences = AppPreferences.inMemory();
    private OpenDocument document;
    private BackgroundCircuits circuits;
    private EditorView view;
    private int itemsWithout;
    private Runnable uninstall;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        document = OpenDocument.createEmpty(StandardComponentTypes.registry());
        circuits = new BackgroundCircuits(preferences::simulatesEveryOpenCircuit, () -> List.of(document),
                Runnable::run);
        preferences.addListener(circuits::refresh);
        circuits.refresh();
        view = new EditorView(document, new EditorServices(PainterRegistry.standard(),
                new Appearance(ColorScheme.LIGHT), preferences, new ComponentLibrary(), List.of()), NO_WINDOW);
        itemsWithout = menu().getItemCount();
        uninstall = new BackgroundExtension(circuits).install(view);
    }

    @AfterEach
    void close() {
        view.dispose();
        document.close();
    }

    private JMenu menu() {
        return view.menu(MenuId.SIMULATION);
    }

    private JMenuItem item() {
        return menu().getItem(menu().getItemCount() - 1);
    }

    @Test
    void itKeepsTheCircuitAndLetsItGo() {
        assertThat(item().getText()).isEqualTo("Seguir simulando en segundo plano");
        assertThat(item().isSelected()).isFalse();

        item().doClick();
        awaitSimulation(document); // it says it runs once it took the request
        assertThat(circuits.stateOf(document)).isEqualTo(CircuitState.RUNNING);
        assertThat(item().isSelected()).isTrue();

        item().doClick();
        awaitSimulation(document);
        assertThat(circuits.stateOf(document)).isEqualTo(CircuitState.HELD);
        assertThat(item().isSelected()).isFalse();
    }

    @Test
    void itIsCheckedAndDisabledWhileThePreferenceSimulatesEveryCircuit() {
        preferences.setSimulatesEveryOpenCircuit(true);

        assertThat(item().isSelected()).isTrue();
        assertThat(item().isEnabled()).isFalse();
        assertThat(item().getToolTipText()).contains("Simular todos los circuitos abiertos");

        preferences.setSimulatesEveryOpenCircuit(false);
        assertThat(item().isSelected()).isFalse();
        assertThat(item().isEnabled()).isTrue();
    }

    @Test
    void uninstallingTakesTheItemBack() {
        uninstall.run();

        assertThat(menu().getItemCount()).isEqualTo(itemsWithout);
    }
}
