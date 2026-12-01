package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.machine.MachineKind;
import cl.almejo.vsim.core.machine.MachineKindChange.Direction;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static org.assertj.core.api.Assertions.assertThat;

/** «⇄ Pasar a Mealy» / «⇄ Pasar a Moore» in the machine's Propiedades: preview, one undo step, refusals. */
class MachineKindChangeRowsTest {

    private OpenDocument document;
    private OpenDocument place;
    private EditorView view;
    private MachineMode mode;
    private final List<String> notices = new ArrayList<>();
    private final List<KindChangePreview> shown = new ArrayList<>();
    private boolean answer = true;
    private MachineKindChangeRows rows;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(), List.of(new MachineModeExtension()));
        document = MachineFixtures.circuitWithGeneratedMachines(1);
        place = document.openBody(MachineFixtures.DEFINITION_ID,
                Optional.of(MachineFixtures.copies(document).getFirst()));
        view = new EditorView(place, services, NO_WINDOW);
        view.setSize(1200, 800);
        view.doLayout();
        mode = MachineMode.of(view).orElseThrow();
        rows = new MachineKindChangeRows(mode.canvas(), notices::add, Background.inline());
        rows.askWith((parent, preview) -> {
            shown.add(preview);
            return answer;
        });
    }

    @AfterEach
    void close() {
        view.dispose();
        place.close();
        document.close();
    }

    private StateMachine circuitsMachine() {
        return document.document().definition(MachineFixtures.DEFINITION_ID)
                .flatMap(ComponentDefinition::machine).orElseThrow();
    }

    @Test
    void aMooreMachineOffersOnlyPasarAMealy() {
        assertThat(rows.toMealyButton().isVisible()).isTrue();
        assertThat(rows.toMealyButton().isEnabled()).isTrue();
        assertThat(rows.toMealyButton().getText()).isEqualTo("⇄ Pasar a Mealy");
        assertThat(rows.toMooreButton().isVisible()).isFalse();
    }

    @Test
    void thePreviewIsShownBeforeAnythingChangesAndAcceptingIsOneUndoStep() {
        StateMachine before = circuitsMachine();

        answer = false;
        rows.toMealyButton().doClick();
        assertThat(shown).hasSize(1);
        assertThat(shown.getFirst().merges()).hasSize(1);
        assertThat(circuitsMachine()).isEqualTo(before);

        answer = true;
        rows.toMealyButton().doClick();
        assertThat(MachineKind.of(circuitsMachine()).mealy()).isTrue();
        assertThat(MachineKind.of(circuitsMachine()).moore()).isFalse();
        assertThat(rows.toMooreButton().isVisible()).isTrue();
        assertThat(rows.toMealyButton().isVisible()).isFalse();

        perform(view.actions().undo());
        assertThat(circuitsMachine()).isEqualTo(before);
    }

    @Test
    void aMachineWithoutOutputsHasNothingToChange() {
        mode.canvas().edit(machine -> machine.withStates(machine.states().stream()
                .map(state -> state.withOutputs(List.of())).toList()));
        rows.refresh();

        assertThat(rows.toMealyButton().isEnabled()).isFalse();
    }

    @Test
    void inTheTestModeTheButtonsAreDisabledAndARequestIsRefusedWithAReason() {
        StateMachine before = circuitsMachine();
        mode.startTest();
        assertThat(mode.inspectorRows().kindChange().orElseThrow().toMealyButton().isEnabled()).isFalse();

        rows.testingChanged(true);
        rows.request(Direction.TO_MEALY);

        assertThat(shown).isEmpty();
        assertThat(notices).hasSize(1);
        assertThat(notices.getFirst()).contains("prueba");
        assertThat(circuitsMachine()).isEqualTo(before);
    }

    @Test
    void whileAnotherViewTestsTheMachineARequestIsRefusedWithAReason() {
        StateMachine before = circuitsMachine();
        OpenDocument otherPlace = document.openBody(MachineFixtures.DEFINITION_ID,
                Optional.of(MachineFixtures.copies(document).getFirst()));
        EditorView other = new EditorView(otherPlace, view.services(), NO_WINDOW);
        try {
            MachineMode.of(other).orElseThrow().startTest();

            rows.refresh();
            assertThat(rows.toMealyButton().isEnabled()).isFalse();
            rows.request(Direction.TO_MEALY);

            assertThat(shown).isEmpty();
            assertThat(notices).singleElement().asString().contains("prueba");
            assertThat(circuitsMachine()).isEqualTo(before);
        } finally {
            other.dispose();
            otherPlace.close();
        }
    }

    @Test
    void ifTheMachineChangedWhileThePreviewWasOpenNothingIsOverwritten() {
        rows.askWith((parent, preview) -> {
            mode.canvas().edit(machine -> machine.withInitialStateId(Optional.of("s1")));
            return true;
        });
        rows.request(Direction.TO_MEALY);

        assertThat(MachineKind.of(circuitsMachine()).moore()).isTrue();
        assertThat(notices).hasSize(1);
    }
}
