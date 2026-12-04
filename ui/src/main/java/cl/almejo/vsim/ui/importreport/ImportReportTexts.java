package cl.almejo.vsim.ui.importreport;

import java.util.List;

/** The bundle keys of the import report (shared by every importer); the notes' own keys are each importer's. */
public final class ImportReportTexts {

    public static final String KIND_DIFFERENT = "importReport.kind.different";
    public static final String KIND_APPROXIMATED = "importReport.kind.approximated";
    public static final String KIND_UNSUPPORTED = "importReport.kind.unsupported";
    public static final String KIND_INVALID = "importReport.kind.invalid";
    /** The heading over the informational lines, which are not warnings. */
    public static final String INFORMATION_TITLE = "importReport.information.title";
    public static final String CIRCUIT_PROJECT = "importReport.circuit.project";
    public static final String CIRCUIT_NAMED = "importReport.circuit.named";
    public static final String REPEATED = "importReport.repeated";
    public static final String PLACE_TOOLTIP = "importReport.place.tooltip";
    public static final String PART = "importReport.part";
    public static final String PART_LABELED = "importReport.part.labeled";
    public static final String PART_INSIDE = "importReport.part.inside";
    public static final String PART_LABELED_INSIDE = "importReport.part.labeledInside";
    public static final String PART_TEXT = "importReport.part.text";
    /** The place of a note in the source file: its formatted position (for instance {@code Logisim (1, 2)}). */
    public static final String PLACE_SOURCE = "importReport.place.source";

    /** No window could show the imported document: its name. */
    public static final String NO_WINDOW = "importReport.noWindow";

    public static final String CLOSE = "importReport.close";
    public static final String PROGRESS_TITLE = "importReport.progress.title";
    public static final String PROGRESS_CANCEL = "importReport.progress.cancel";

    /** Every key of this class, for the bundle check. */
    public static final List<String> MESSAGE_KEYS = List.of(KIND_DIFFERENT, KIND_APPROXIMATED, KIND_UNSUPPORTED,
            KIND_INVALID, INFORMATION_TITLE, CIRCUIT_PROJECT, CIRCUIT_NAMED, REPEATED, PLACE_SOURCE, PLACE_TOOLTIP, PART, PART_LABELED,
            PART_INSIDE, PART_LABELED_INSIDE, PART_TEXT, CLOSE, PROGRESS_TITLE, PROGRESS_CANCEL,
            NO_WINDOW);

    private ImportReportTexts() {
    }
}
