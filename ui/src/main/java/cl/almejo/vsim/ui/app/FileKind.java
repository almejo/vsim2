package cl.almejo.vsim.ui.app;

/** The kinds of files whose last used folder is remembered apart ({@link LastFolder}). */
public enum FileKind {

    /** Circuits: Abrir, Guardar, Guardar como, Importar and the table file of the Karnaugh wizard. */
    CIRCUITS("files.circuitsDirectory"),
    /** Memory files: importing, linking, exporting and dumping their contents. */
    MEMORIES("files.memoriesDirectory"),
    /** Component files that come from another library or go to one. */
    COMPONENTS("files.componentsDirectory");

    private final String preferenceKey;

    FileKind(String preferenceKey) {
        this.preferenceKey = preferenceKey;
    }

    /** Where {@link AppPreferences} keeps the folder. */
    String preferenceKey() {
        return preferenceKey;
    }
}
