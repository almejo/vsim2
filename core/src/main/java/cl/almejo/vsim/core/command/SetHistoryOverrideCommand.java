package cl.almejo.vsim.core.command;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.simulation.history.HistoryOverride;

import java.util.Optional;

/**
 * Gives the circuit its own history settings, or takes them back to Preferencias' (Propiedades ▸ «Historia para volver
 * atrás»): one undo step. The setting lives in the file; nothing on the canvas changes, so no document listener hears
 * it and the history of «volver atrás» is neither cleared nor counted as an edit (the editor applies the new limits
 * after each undo step).
 */
public final class SetHistoryOverrideCommand extends BeforeAfterCommand<Optional<HistoryOverride>> {

    private static final String DESCRIPTION = "command.setHistoryOverride";

    private SetHistoryOverrideCommand(Optional<HistoryOverride> before, Optional<HistoryOverride> after) {
        super(before, after);
    }

    /** Empty when {@code override} is the circuit's already (no empty undo step). */
    public static Optional<SetHistoryOverrideCommand> changing(CircuitDocument document,
                                                               Optional<HistoryOverride> override) {
        if (override.equals(document.historyOverride())) {
            return Optional.empty();
        }
        return Optional.of(new SetHistoryOverrideCommand(document.historyOverride(), override));
    }

    @Override
    protected void set(CircuitDocument document, Optional<HistoryOverride> override) {
        document.setHistoryOverride(override);
    }

    @Override
    public String description() {
        return DESCRIPTION;
    }
}
