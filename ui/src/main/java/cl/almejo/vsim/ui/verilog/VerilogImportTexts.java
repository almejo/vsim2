package cl.almejo.vsim.ui.verilog;

import java.util.List;

/** The bundle keys of the Yosys JSON import's own screens (the notes' keys are {@code VerilogNotes}'). */
public final class VerilogImportTexts {

    static final String MENU_ITEM = "verilogImport.dialog.menu";
    static final String SEARCH_TERMS = "verilogImport.dialog.searchTerms";
    static final String CHOOSE_TITLE = "verilogImport.dialog.choose.title";
    static final String CHOOSE_FILTER = "verilogImport.dialog.choose.filter";
    static final String PROGRESS_TEXT = "verilogImport.dialog.progress.text";
    static final String REPORT_TITLE = "verilogImport.dialog.report.title";
    static final String REPORT_SUMMARY = "verilogImport.dialog.report.summary";
    static final String MODULE_TITLE = "verilogImport.dialog.module.title";
    static final String MODULE_QUESTION = "verilogImport.dialog.module.question";
    static final String PROBLEM_TITLE = "verilogImport.dialog.problem.title";
    static final String PROBLEM_NOT_YOSYS = "verilogImport.dialog.problem.notYosys";
    static final String PROBLEM_NO_MODULES = "verilogImport.dialog.problem.noModules";
    static final String PROBLEM_UNREADABLE = "verilogImport.dialog.problem.unreadable";
    static final String PROBLEM_UNEXPECTED = "verilogImport.dialog.problem.unexpected";
    static final String HELP_TITLE = "verilogImport.dialog.help.title";
    static final String HELP_INTRO = "verilogImport.dialog.help.intro";
    static final String HELP_BLOCKS_V = "verilogImport.dialog.help.blocksV";
    static final String HELP_BLOCKS_SV = "verilogImport.dialog.help.blocksSv";
    static final String HELP_GATES_V = "verilogImport.dialog.help.gatesV";
    static final String HELP_GATES_SV = "verilogImport.dialog.help.gatesSv";
    static final String HELP_COPY = "verilogImport.dialog.help.copy";
    static final String HELP_INSTALL = "verilogImport.dialog.help.install";
    static final String EXAMPLE_FILE_V = "verilogImport.dialog.help.exampleFileV";
    static final String EXAMPLE_FILE_SV = "verilogImport.dialog.help.exampleFileSv";
    static final String EXAMPLE_MODULE = "verilogImport.dialog.help.exampleModule";

    /** Every key of this class, for the bundle check. */
    public static final List<String> MESSAGE_KEYS = List.of(MENU_ITEM, SEARCH_TERMS, CHOOSE_TITLE, CHOOSE_FILTER,
            PROGRESS_TEXT, REPORT_TITLE, REPORT_SUMMARY, MODULE_TITLE, MODULE_QUESTION, PROBLEM_TITLE,
            PROBLEM_NOT_YOSYS, PROBLEM_NO_MODULES, PROBLEM_UNREADABLE, PROBLEM_UNEXPECTED, HELP_TITLE, HELP_INTRO,
            HELP_BLOCKS_V, HELP_BLOCKS_SV, HELP_GATES_V, HELP_GATES_SV, HELP_COPY, HELP_INSTALL, EXAMPLE_FILE_V,
            EXAMPLE_FILE_SV, EXAMPLE_MODULE);

    private VerilogImportTexts() {
    }
}
