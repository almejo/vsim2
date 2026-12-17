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
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.place;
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
                    "Avanzar al próximo flanco de reloj", "Avanzar un ciclo de reloj",
                    "Avanzar hasta que cambie", "Guardar historia para volver atrás",
                    "Retroceder al evento anterior", "Retroceder al flanco anterior", "Retroceder un ciclo de reloj",
                    "Retroceder hasta que cambie", "---", "Pausar al detectar cortocircuito");
            int fixedStep = toolBarTexts(view.toolBar()).indexOf("Avanzar 10 t");
            assertThat(toolBarTexts(view.toolBar()).subList(fixedStep - 4, fixedStep + 12)).containsExactly(
                    "Reproducir hacia atrás", "Pausar", "Iniciar", "Reiniciar", "Avanzar 10 t", "arrow", "---",
                    "Guardar historia para volver atrás", "Retroceder hasta que cambie", "Retroceder un ciclo de reloj",
                    "Retroceder al flanco anterior", "Retroceder al evento anterior", "Avanzar al próximo evento",
                    "Avanzar al próximo flanco de reloj", "Avanzar un ciclo de reloj", "Avanzar hasta que cambie");
            assertThat(view.shortcutActions()).containsKeys("simulation.stepSize",
                    "simulation.advance", "simulation.advanceToClockEdge", "simulation.advanceClockCycle",
                    "simulation.keepHistory", "simulation.rewind", "simulation.rewindToClockEdge",
                    "simulation.rewindClockCycle", "simulation.advanceToWireChange", "simulation.rewindToWireChange");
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
        assertThat(openDocument.historySwitchListenerCount()).as("rewinds and wire changes").isEqualTo(4);

        second.dispose();
        assertThat(openDocument.historySwitchListenerCount()).isEqualTo(2);
        assertThat(texts(second.menu(MenuId.SIMULATION)))
                .startsWith("Iniciar", "Pausar", "Iniciar o pausar", "Reproducir hacia atrás", "Reiniciar",
                "Avanzar 10 t")
                .doesNotContain("Tamaño del avance…", "Avanzar al próximo evento",
                        "Avanzar al próximo flanco de reloj", "Avanzar un ciclo de reloj",
                        "Avanzar hasta que cambie", "Guardar historia para volver atrás",
                        "Retroceder al evento anterior", "Retroceder hasta que cambie");
        assertThat(second.toolBar().getComponentCount()).isEqualTo(toolBarItems - 11);
        assertThat(second.shortcutActions()).isEmpty();
        first.dispose();
        assertThat(openDocument.historySwitchListenerCount()).isZero();
        assertThat(openDocument.changeListenerCount()).isEqualTo(changeListeners);
    }

    @Test
    void theStepTextIsInTheStatusBarAfterTheHistoryMeterAndNotInTheToolbarThatCutsIt() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        try {
            place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of());
            perform(view.shortcutActions().get("simulation.keepHistory"));
            perform(view.actions().pause());
            awaitSimulation(openDocument);
            view.canvas().refreshSnapshot();
            perform(view.shortcutActions().get("simulation.advanceToClockEdge"));
            awaitSimulation(openDocument);
            view.canvas().refreshSnapshot();

            List<String> shown = labelsDeep(view.statusBar()).map(JLabel::getText).filter(Objects::nonNull).toList();
            assertThat(shown).filteredOn(text -> text.contains("próximo: ")).hasSize(1);
            assertThat(shown.subList(shown.indexOf("Historia"), shown.size()))
                    .anyMatch(text -> text.contains("próximo: "));
            assertThat(view.toolBar().getComponents()).noneMatch(child -> child instanceof JLabel label
                    && label.getText() != null && label.getText().contains("próximo:"));
        } finally {
            view.dispose();
        }
    }

    private static Stream<JLabel> labelsDeep(Container container) {
        return Stream.of(container.getComponents()).flatMap(child -> child instanceof JLabel label ? Stream.of(label)
                : child instanceof Container inner ? labelsDeep(inner) : Stream.empty());
    }

    @Test
    void theNoticesOfTheHistoryHaveOneDisplayPerView() {
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        EditorView other = new EditorView(openDocument, services, NO_WINDOW);
        try {
            assertThat(view.historyNotices()).isSameAs(view.historyNotices()).isNotSameAs(other.historyNotices());
        } finally {
            other.dispose();
            view.dispose();
        }
    }
}
