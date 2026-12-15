package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JToolBar;
import java.util.ArrayList;
import java.util.List;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static org.assertj.core.api.Assertions.assertThat;

class StepExtensionTest {

    private OpenDocument openDocument;
    private EditorServices services;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(), List.of(new StepExtension()));
    }

    @AfterEach
    void close() {
        openDocument.close();
    }

    /** Button texts (no ActionIcons here, so buttons keep their action names), «label» and «---» for the rest. */
    private static List<String> toolBarTexts(JToolBar toolBar) {
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : toolBar.getComponents()) {
            texts.add(child instanceof StepSizeButton ? "arrow"
                    : child instanceof AbstractButton button ? button.getText()
                    : child instanceof JLabel ? "label" : "---");
        }
        return texts;
    }

    @Test
    void theItemsAndTheButtonsFollowTheFixedStep() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            assertThat(texts(view.menu(MenuId.SIMULATION))).containsExactly("Iniciar", "Pausar",
                    "Iniciar o pausar", "Reproducir hacia atrás", "Reiniciar",
                    "Avanzar 10 t", "Tamaño del avance…", "Avanzar al próximo evento",
                    "Avanzar al próximo flanco de reloj", "Avanzar un ciclo de reloj", "Guardar historia para volver atrás",
                    "Retroceder al evento anterior", "Retroceder al flanco anterior", "Retroceder un ciclo de reloj",
                    "---", "Pausar al detectar cortocircuito");
            int fixedStep = toolBarTexts(view.toolBar()).indexOf("Avanzar 10 t");
            assertThat(toolBarTexts(view.toolBar()).subList(fixedStep - 4, fixedStep + 11)).containsExactly(
                    "Reproducir hacia atrás", "Pausar", "Iniciar", "Reiniciar", "Avanzar 10 t", "arrow", "---", "Guardar historia para volver atrás",
                    "Retroceder un ciclo de reloj",
                    "Retroceder al flanco anterior", "Retroceder al evento anterior", "Avanzar al próximo evento",
                    "Avanzar al próximo flanco de reloj", "Avanzar un ciclo de reloj", "label");
            assertThat(view.shortcutActions()).containsKeys("simulation.stepSize",
                    "simulation.advance", "simulation.advanceToClockEdge", "simulation.advanceClockCycle",
                    "simulation.keepHistory", "simulation.rewind", "simulation.rewindToClockEdge",
                    "simulation.rewindClockCycle");
        } finally {
            view.dispose();
        }
    }

    @Test
    void twoViewsOfACircuitEachTakesBackWhatItAdded() {
        int changeListeners = openDocument.changeListenerCount();
        EditorView first = new EditorView(openDocument, services, NO_WINDOW);
        EditorView second = new EditorView(openDocument, services, NO_WINDOW);
        int toolBarItems = second.toolBar().getComponentCount();
        assertThat(openDocument.historySwitchListenerCount()).isEqualTo(2);

        second.dispose();
        assertThat(openDocument.historySwitchListenerCount()).isEqualTo(1);
        assertThat(texts(second.menu(MenuId.SIMULATION))).startsWith("Iniciar", "Pausar", "Iniciar o pausar", "Reproducir hacia atrás", "Reiniciar", "Avanzar 10 t")
                .doesNotContain("Tamaño del avance…", "Avanzar al próximo evento",
                        "Avanzar al próximo flanco de reloj", "Avanzar un ciclo de reloj",
                        "Guardar historia para volver atrás", "Retroceder al evento anterior");
        assertThat(second.toolBar().getComponentCount()).isEqualTo(toolBarItems - 10);
        assertThat(second.shortcutActions()).isEmpty();
        first.dispose();
        assertThat(openDocument.historySwitchListenerCount()).isZero();
        assertThat(openDocument.changeListenerCount()).isEqualTo(changeListeners);
    }
}
