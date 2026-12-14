package cl.almejo.vsim.core.simulation.history;

/** Why the history of «volver atrás» was cleared; the UI tells the user in the status bar. */
public enum HistoryClearReason {
    /** An edit changed what the simulation sees (parts added, removed or rebuilt, wiring). */
    EDIT,
    /** «Reiniciar». */
    RESTART,
    /** A memory's contents changed: memory editor, ROM contents, linked file reloaded. */
    MEMORY_EDIT,
    /** The user switched the history off. */
    TURNED_OFF
}
