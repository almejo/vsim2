package cl.almejo.vsim.ui.logisim;

import java.util.List;

/** The bundle keys of the Logisim import's own screens (the notes' keys are {@code LogisimNotes}'). */
public final class LogisimImportTexts {

    static final String MENU_ITEM = "logisimImport.menu";
    static final String CHOOSE_TITLE = "logisimImport.choose.title";
    static final String CHOOSE_FILTER = "logisimImport.choose.filter";
    static final String PROGRESS_TITLE = "logisimImport.progress.title";
    static final String PROGRESS_TEXT = "logisimImport.progress.text";
    static final String PROGRESS_CANCEL = "logisimImport.progress.cancel";
    static final String REPORT_TITLE = "logisimImport.report.title";
    static final String REPORT_SUMMARY = "logisimImport.report.summary";
    static final String CLOSE = "logisimImport.report.close";
    static final String PROBLEM_TITLE = "logisimImport.problem.title";
    static final String PROBLEM_NOT_XML = "logisimImport.problem.notXml";
    static final String PROBLEM_NOT_LOGISIM = "logisimImport.problem.notLogisim";
    static final String PROBLEM_UNREADABLE = "logisimImport.problem.unreadable";
    static final String PROBLEM_UNEXPECTED = "logisimImport.problem.unexpected";

    /** Every key of this class, for the bundle check. */
    public static final List<String> MESSAGE_KEYS = List.of(MENU_ITEM, CHOOSE_TITLE, CHOOSE_FILTER, PROGRESS_TITLE,
            PROGRESS_TEXT, PROGRESS_CANCEL, REPORT_TITLE, REPORT_SUMMARY, CLOSE, PROBLEM_TITLE,
            PROBLEM_NOT_XML, PROBLEM_NOT_LOGISIM, PROBLEM_UNREADABLE, PROBLEM_UNEXPECTED);

    private LogisimImportTexts() {
    }
}
