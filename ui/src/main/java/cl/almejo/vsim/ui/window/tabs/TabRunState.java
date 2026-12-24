package cl.almejo.vsim.ui.window.tabs;

import cl.almejo.vsim.ui.background.CircuitState;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Objects;

/**
 * What a circuit's tab tells about its simulation.
 *
 * @param inView whether some tab of the circuit is in view: a click on the icon says and does another thing if not
 */
public record TabRunState(CircuitState state, boolean inView) {

    public TabRunState {
        Objects.requireNonNull(state, "state");
    }

    /** What the simulation does and what a click on the icon changes. */
    String tooltip() {
        return switch (state) {
            case RUNNING -> Messages.text(inView ? "tab.run.running" : "tab.run.runningInBackground");
            case PAUSED -> Messages.text(inView ? "tab.run.paused" : "tab.run.pausedInBackground");
            case HELD -> Messages.text("tab.run.held");
        };
    }
}
