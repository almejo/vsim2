package cl.almejo.vsim.ui.importreport;

import java.util.List;

/** The bundle keys of the import report (shared by every importer); the notes' own keys are each importer's. */
public final class ImportReportTexts {

    public static final String KIND_DIFFERENT = "logisimImport.report.kind.different";
    public static final String KIND_APPROXIMATED = "logisimImport.report.kind.approximated";
    public static final String KIND_UNSUPPORTED = "logisimImport.report.kind.unsupported";
    public static final String KIND_INVALID = "logisimImport.report.kind.invalid";
    public static final String CIRCUIT_PROJECT = "logisimImport.report.circuit.project";
    public static final String CIRCUIT_NAMED = "logisimImport.report.circuit.named";
    public static final String REPEATED = "logisimImport.report.repeated";
    public static final String PLACE_TOOLTIP = "logisimImport.report.place.tooltip";
    public static final String PART = "logisimImport.report.part";
    public static final String PART_LABELED = "logisimImport.report.part.labeled";
    public static final String PART_INSIDE = "logisimImport.report.part.inside";
    public static final String PART_LABELED_INSIDE = "logisimImport.report.part.labeledInside";
    public static final String PART_TEXT = "logisimImport.report.part.text";
    /** The place of a note in the source file: its formatted position (for instance {@code Logisim (1, 2)}). */
    public static final String PLACE_SOURCE = "logisimImport.report.place.source";

    public static final String CLOSE = "logisimImport.report.close";
    public static final String PROGRESS_TITLE = "logisimImport.progress.title";
    public static final String PROGRESS_CANCEL = "logisimImport.progress.cancel";

    /** Every key of this class, for the bundle check. */
    public static final List<String> MESSAGE_KEYS = List.of(KIND_DIFFERENT, KIND_APPROXIMATED, KIND_UNSUPPORTED,
            KIND_INVALID, CIRCUIT_PROJECT, CIRCUIT_NAMED, REPEATED, PLACE_SOURCE, PLACE_TOOLTIP, PART, PART_LABELED,
            PART_INSIDE, PART_LABELED_INSIDE, PART_TEXT, CLOSE, PROGRESS_TITLE, PROGRESS_CANCEL);

    private ImportReportTexts() {
    }
}
