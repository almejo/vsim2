package cl.almejo.vsim.ui.fullscreen;

import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.gameboy.DmgCpuExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.onEventThread;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A click on a summary of the «DMG-CPU»'s face «Compacta» in presentation mode: the right panel, hidden behind the
 * screen edge, comes into sight even when it was already open on Propiedades.
 */
class FullScreenDmgCpuSummaryClickTest {

    private FullScreenFixture fixture;
    private EditorView view;
    private Component chip;

    @BeforeEach
    void create() {
        onEventThread(() -> {
            fixture = new FullScreenFixture(List.of(new DmgCpuExtension()));
            view = fixture.addTab();
        });
        chip = place(view.openDocument(), StandardComponentTypes.DMG_CPU, 0, 0,
                Map.of(DmgCpuTypes.FORM, DmgCpuTypes.FORM_COMPACT));
    }

    @AfterEach
    void close() {
        onEventThread(fixture::close);
    }

    @Test
    void theHiddenRightBarShowsThoughThePanelWasAlreadyOpenOnPropiedades() {
        onEventThread(() -> {
            view.inspector().showTab(InspectorPanel.PROPERTIES);
            fixture.features.enter();
            fixture.layOut();
        });
        assertThat(fixture.features.edgeBars().isShown(EdgeBars.Edge.RIGHT)).isFalse();

        onEventThread(() -> view.showInProperties(chip, DmgCpuTypes.BLOCK_SOUND));

        assertThat(fixture.features.edgeBars().isShown(EdgeBars.Edge.RIGHT)).isTrue();
    }
}
