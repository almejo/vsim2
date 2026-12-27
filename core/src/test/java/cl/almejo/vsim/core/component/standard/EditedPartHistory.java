package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.SimulationEngine;

import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** «Volver atrás» of a part that has just been edited: its new history starts at the edit. */
final class EditedPartHistory {

    private EditedPartHistory() {
    }

    /** After {@code run}, goes back to now and forward again; {@code shown} says what the part shows. */
    static void assertGoesBackAndForward(SimulationEngine engine, Supplier<? extends VisibleState> shown,
                                         Runnable run) {
        long start = engine.now();
        VisibleState atTheStart = shown.get();
        engine.advance(1); // the next input is never at the time of a moment
        run.run();
        long end = engine.now();
        VisibleState atTheEnd = shown.get();

        assertThat(engine.goToTime(start)).isPresent();
        assertThat(shown.get()).isEqualTo(atTheStart).isNotEqualTo(atTheEnd);
        assertThat(engine.goToTime(end)).isPresent();
        assertThat(shown.get()).isEqualTo(atTheEnd);
    }
}
