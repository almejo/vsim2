package cl.almejo.vsim.ui.verilog;

import java.util.List;

/** The bundle keys of the Verilog import's own screens (the notes' keys are {@code VerilogNotes}'). */
public final class VerilogImportTexts {

    static final String MENU_ITEM = "verilogImport.dialog.menu";
    static final String SEARCH_TERMS = "verilogImport.dialog.searchTerms";
    static final String CHOOSE_TITLE = "verilogImport.dialog.choose.title";
    static final String CHOOSE_FILTER = "verilogImport.dialog.choose.filter";
    static final String CHOOSE_SOURCES_TITLE = "verilogImport.dialog.choose.sourcesTitle";
    static final String CHOOSE_SOURCES_FILTER = "verilogImport.dialog.choose.sourcesFilter";
    static final String PROGRESS_TEXT = "verilogImport.dialog.progress.text";
    static final String PROGRESS_RUN = "verilogImport.dialog.progress.run";
    static final String PROGRESS_SLOW = "verilogImport.dialog.progress.slow";
    static final String REPORT_TITLE = "verilogImport.dialog.report.title";
    static final String REPORT_SUMMARY = "verilogImport.dialog.report.summary";
    static final String MODULE_TITLE = "verilogImport.dialog.module.title";
    static final String MODULE_QUESTION = "verilogImport.dialog.module.question";
    static final String MODULE_QUESTION_SOURCES = "verilogImport.dialog.module.questionSources";
    static final String MODULE_NOTE = "verilogImport.dialog.module.note";
    static final String MODULE_IMPORT = "verilogImport.dialog.module.import";
    static final String PROBLEM_TITLE = "verilogImport.dialog.problem.title";
    static final String PROBLEM_NOT_YOSYS = "verilogImport.dialog.problem.notYosys";
    static final String PROBLEM_NO_MODULES = "verilogImport.dialog.problem.noModules";
    static final String PROBLEM_UNREADABLE = "verilogImport.dialog.problem.unreadable";
    static final String PROBLEM_UNEXPECTED = "verilogImport.dialog.problem.unexpected";
    static final String FAILURE_NOT_FOUND = "verilogImport.dialog.failure.notFound";
    static final String FAILURE_TIMEOUT = "verilogImport.dialog.failure.timeout";
    static final String FAILURE_IO = "verilogImport.dialog.failure.io";
    static final String FAILURE_NO_MODULES = "verilogImport.dialog.failure.noModules";
    static final String ERRORS_TITLE = "verilogImport.dialog.errors.title";
    static final String ERRORS_INTRO = "verilogImport.dialog.errors.intro";
    static final String ERRORS_CRASH_INTRO = "verilogImport.dialog.errors.crashIntro";
    static final String ERRORS_LINE = "verilogImport.dialog.errors.line";
    static final String ERRORS_PLACE = "verilogImport.dialog.errors.place";
    static final String ERRORS_SHOW_OUTPUT = "verilogImport.dialog.errors.showOutput";
    static final String ERRORS_CLOSE = "verilogImport.dialog.errors.close";
    static final String ERRORS_EXIT_CODE = "verilogImport.dialog.errors.exitCode";
    static final String ERRORS_NO_OUTPUT = "verilogImport.dialog.errors.noOutput";
    static final String ERRORS_NOT_A_NETLIST = "verilogImport.dialog.errors.notANetlist";
    static final String ERRORS_MISSING_MODULE = "verilogImport.dialog.errors.missingModule";
    static final String ERRORS_MISSING_MODULE_UNPLACED = "verilogImport.dialog.errors.missingModuleUnplaced";
    static final String ERRORS_CRASHED = "verilogImport.dialog.errors.crashed";
    static final String ERRORS_FAILED = "verilogImport.dialog.errors.failed";
    static final String WINDOW_TITLE = "verilogImport.window.title";
    static final String WINDOW_INTRO = "verilogImport.window.intro";
    static final String WINDOW_LEVEL = "verilogImport.window.level";
    static final String WINDOW_BLOCKS = "verilogImport.window.blocks";
    static final String WINDOW_GATES = "verilogImport.window.gates";
    static final String WINDOW_SOURCES = "verilogImport.window.sources";
    static final String WINDOW_SOURCES_HINT = "verilogImport.window.sourcesHint";
    static final String WINDOW_JSON = "verilogImport.window.json";
    static final String WINDOW_JSON_HINT = "verilogImport.window.jsonHint";
    static final String WINDOW_FOLD = "verilogImport.window.fold";
    static final String WINDOW_CANCEL = "verilogImport.window.cancel";
    static final String YOSYS_SEARCHING = "verilogImport.yosys.searching";
    static final String YOSYS_READY = "verilogImport.yosys.ready";
    static final String YOSYS_MISSING = "verilogImport.yosys.missing";
    static final String YOSYS_FAILED = "verilogImport.yosys.failed";
    static final String YOSYS_WHY_NOT_FOUND = "verilogImport.yosys.why.notFound";
    static final String YOSYS_WHY_TIMEOUT = "verilogImport.yosys.why.timeout";
    static final String YOSYS_WHY_CANCELLED = "verilogImport.yosys.why.cancelled";
    static final String YOSYS_WHY_IO = "verilogImport.yosys.why.io";
    static final String YOSYS_WHY_REJECTED = "verilogImport.yosys.why.rejected";
    static final String YOSYS_TOO_OLD = "verilogImport.yosys.tooOld";
    static final String YOSYS_INSTALL = "verilogImport.yosys.install";
    static final String YOSYS_INSTALL_TEXT = "verilogImport.yosys.installText";
    static final String YOSYS_CHANGE = "verilogImport.yosys.change";
    static final String COMMAND_TITLE = "verilogImport.command.title";
    static final String COMMAND_LABEL = "verilogImport.command.label";
    static final String COMMAND_HINT = "verilogImport.command.hint";
    static final String COMMAND_TEST = "verilogImport.command.test";
    static final String COMMAND_TESTING = "verilogImport.command.testing";
    static final String COMMAND_WORKS = "verilogImport.command.works";
    static final String COMMAND_FAILS = "verilogImport.command.fails";
    static final String COMMAND_SAVE = "verilogImport.command.save";
    static final String PREFERENCES_INTRO = "verilogImport.preferences.intro";
    static final String HELP_INTRO = "verilogImport.dialog.help.intro";
    static final String HELP_FILE_V = "verilogImport.dialog.help.fileV";
    static final String HELP_FILE_SV = "verilogImport.dialog.help.fileSv";
    static final String HELP_FILES = "verilogImport.dialog.help.files";
    static final String HELP_COPY = "verilogImport.dialog.help.copy";
    static final String EXAMPLE_FILE_V = "verilogImport.dialog.help.exampleFileV";
    static final String EXAMPLE_FILE_SV = "verilogImport.dialog.help.exampleFileSv";
    static final String EXAMPLE_MODULE = "verilogImport.dialog.help.exampleModule";

    /** Every key of this class, for the bundle check. */
    public static final List<String> MESSAGE_KEYS = List.of(MENU_ITEM, SEARCH_TERMS, CHOOSE_TITLE, CHOOSE_FILTER,
            CHOOSE_SOURCES_TITLE, CHOOSE_SOURCES_FILTER, PROGRESS_TEXT, PROGRESS_RUN, PROGRESS_SLOW, REPORT_TITLE,
            REPORT_SUMMARY, MODULE_TITLE, MODULE_QUESTION, MODULE_QUESTION_SOURCES, MODULE_NOTE, MODULE_IMPORT,
            PROBLEM_TITLE, PROBLEM_NOT_YOSYS, PROBLEM_NO_MODULES, PROBLEM_UNREADABLE, PROBLEM_UNEXPECTED,
            FAILURE_NOT_FOUND, FAILURE_TIMEOUT, FAILURE_IO, FAILURE_NO_MODULES, ERRORS_TITLE, ERRORS_INTRO,
            ERRORS_LINE, ERRORS_PLACE, ERRORS_SHOW_OUTPUT, ERRORS_CLOSE, WINDOW_TITLE, WINDOW_INTRO, WINDOW_LEVEL,
            WINDOW_BLOCKS, WINDOW_GATES,
            WINDOW_SOURCES, WINDOW_JSON, WINDOW_JSON_HINT, WINDOW_FOLD, WINDOW_CANCEL, YOSYS_SEARCHING, YOSYS_READY,
            YOSYS_MISSING, YOSYS_FAILED, YOSYS_TOO_OLD, YOSYS_WHY_NOT_FOUND, YOSYS_WHY_TIMEOUT, YOSYS_WHY_CANCELLED,
            YOSYS_WHY_IO,
            YOSYS_WHY_REJECTED, ERRORS_EXIT_CODE, ERRORS_NO_OUTPUT, ERRORS_NOT_A_NETLIST, ERRORS_FAILED,
            ERRORS_MISSING_MODULE,
            ERRORS_MISSING_MODULE_UNPLACED, ERRORS_CRASHED, ERRORS_CRASH_INTRO, WINDOW_SOURCES_HINT, YOSYS_INSTALL,
            YOSYS_INSTALL_TEXT, YOSYS_CHANGE, COMMAND_TITLE,
            COMMAND_LABEL, COMMAND_HINT, COMMAND_TEST, COMMAND_TESTING, COMMAND_WORKS, COMMAND_FAILS, COMMAND_SAVE,
            PREFERENCES_INTRO, HELP_INTRO, HELP_FILE_V, HELP_FILE_SV, HELP_FILES, HELP_COPY, EXAMPLE_FILE_V,
            EXAMPLE_FILE_SV, EXAMPLE_MODULE);

    private VerilogImportTexts() {
    }
}
