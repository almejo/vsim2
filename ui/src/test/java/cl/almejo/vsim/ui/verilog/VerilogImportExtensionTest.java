package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.core.io.verilog.VerilogNotes;
import cl.almejo.vsim.core.io.verilog.YosysMessage;
import cl.almejo.vsim.core.io.verilog.YosysScripts;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.importreport.Delayer;
import cl.almejo.vsim.ui.importreport.ImportDialogs;
import cl.almejo.vsim.ui.importreport.ImportHost;
import cl.almejo.vsim.ui.importreport.ImportJob;
import cl.almejo.vsim.ui.importreport.ImportReport;
import cl.almejo.vsim.ui.importreport.ReportHost;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.ImportMenu;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowCommands;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import java.awt.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Function;

import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static org.assertj.core.api.Assertions.assertThat;

class VerilogImportExtensionTest {

    private static final Path FIXTURES = Path.of("../core/src/test/resources/verilog");
    private static final String ONE_PORT_MODULE = """
            {"ports": {"a": {"direction": "input", "bits": [2]}, "y": {"direction": "output", "bits": [2]}},
             "cells": {}, "netnames": {"a": {"bits": [2]}, "y": {"bits": [2]}}}""";
    private static final String TWO_MODULES = "{\"modules\": {\"primero\": " + ONE_PORT_MODULE
            + ", \"otro\": " + ONE_PORT_MODULE + "}}";
    private static final String NO_MODULES = "{\"modules\": {}}";

    private static final Function<String, Optional<Path>> YOSYS_ON_THE_PATH = name -> name.equals("yosys")
            ? Optional.of(Path.of("yosys")) : Optional.empty();

    @TempDir
    Path folder;

    private final List<CircuitDocument> untitled = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    private final List<String> problemDetails = new ArrayList<>();
    private final List<ImportReport> reports = new ArrayList<>();
    private final List<String> reportSummaries = new ArrayList<>();
    private final List<String> notices = new ArrayList<>();
    private final List<EditorView> shownViews = new ArrayList<>();
    private final List<OpenDocument> shownDocuments = new ArrayList<>();
    private final List<Path> remembered = new ArrayList<>();
    private final List<List<String>> offeredModules = new ArrayList<>();
    private final List<Optional<String>> preselected = new ArrayList<>();
    private final List<VerilogImportPanel> windows = new ArrayList<>();
    private final List<List<YosysMessage>> shownErrors = new ArrayList<>();
    private final List<String> shownLogs = new ArrayList<>();
    private final List<String> progressTexts = new ArrayList<>();
    private final List<String> progressNotes = new ArrayList<>();
    private final List<Long> scheduledDelays = new ArrayList<>();
    private final List<Runnable> scheduledActions = new ArrayList<>();
    private final List<Runnable> workerQueue = new ArrayList<>();
    private int windowsClosed;
    private boolean holdTheWorker;
    private Optional<Path> choice = Optional.empty();
    private Optional<List<Path>> sourceChoice = Optional.empty();
    private Optional<String> pickedModule = Optional.empty();
    private Optional<String> typedCommand = Optional.empty();

    private final WindowCommands window = new WindowCommands() {
        @Override public void newDocument() { }
        @Override public void open() { }
        @Override public void save() { }
        @Override public void saveAs() { }
        @Override public void closeWindow() { }
        @Override public void exit() { }

        @Override
        public void openUntitled(CircuitDocument document) {
            untitled.add(document);
        }

        @Override
        public Optional<EditorView> showUntitled(CircuitDocument document, String windowName) {
            openUntitled(document);
            OpenDocument shown = new OpenDocument(document, StandardComponentTypes.registry(), null, false);
            shown.showUntitledAs(windowName);
            shownDocuments.add(shown);
            EditorView shownView = new EditorView(shown, EditorServices.of(PainterRegistry.standard(),
                    ColorScheme.LIGHT), this);
            shownViews.add(shownView);
            return Optional.of(shownView);
        }
    };

    private final ImportDialogs dialogs = new ImportDialogs() {
        @Override
        public void problem(Component parent, String title, String message, String details) {
            problems.add(message);
            problemDetails.add(details);
        }

        @Override
        public void report(Component parent, String title, String summary, ImportReport report, ReportHost host) {
            reportSummaries.add(summary);
            reports.add(report);
        }

        @Override
        public void notice(EditorView view, String text) {
            notices.add(text);
        }

        @Override
        public ImportJob.Progress progress(Component parent) {
            return progress(parent, "");
        }

        @Override
        public ImportJob.Progress progress(Component parent, String text) {
            progressTexts.add(text);
            return new ImportJob.Progress() {
                @Override public void show(Runnable cancel) { }
                @Override public void hide() { }

                @Override
                public void note(String line) {
                    progressNotes.add(line);
                }
            };
        }
    };

    private final VerilogAsks asks = new VerilogAsks() {
        @Override
        public Optional<List<Path>> sources(Component parent, Path directory) {
            return sourceChoice;
        }

        @Override
        public Optional<Path> json(Component parent, Path directory) {
            return choice;
        }

        @Override
        public Optional<String> module(Component parent, String question, List<String> modules,
                                       Optional<String> preselectedModule) {
            offeredModules.add(modules);
            preselected.add(preselectedModule);
            return pickedModule;
        }

        @Override
        public void errors(Component parent, List<YosysMessage> errors, String log) {
            shownErrors.add(errors);
            shownLogs.add(log);
        }

        @Override
        public void window(Component parent, Function<Runnable, VerilogImportPanel> panelFor) {
            windows.add(panelFor.apply(() -> windowsClosed++));
        }

        @Override
        public boolean command(Component parent, YosysCommandPanel panel) {
            typedCommand.ifPresent(panel.field()::setText);
            return typedCommand.isPresent();
        }

        @Override
        public void copy(String text) { }
    };

    private OpenDocument openDocument;
    private EditorView view;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        view = new EditorView(openDocument, EditorServices.of(PainterRegistry.standard(), ColorScheme.LIGHT), window);
    }

    @AfterEach
    void close() {
        shownViews.forEach(EditorView::dispose);
        shownDocuments.forEach(OpenDocument::close);
        view.dispose();
        openDocument.close();
    }

    private VerilogImportExtension extension(FakeYosysLauncher launcher) {
        Delayer scheduler = (milliseconds, action) -> {
            scheduledDelays.add(milliseconds);
            scheduledActions.add(action);
            return () -> { };
        };
        Executor worker = task -> {
            if (holdTheWorker) {
                workerQueue.add(task);
            } else {
                task.run();
            }
        };
        return new VerilogImportExtension(() -> folder, remembered::add, asks,
                new VerilogImportExtension.Environment(launcher, YOSYS_ON_THE_PATH, Runnable::run),
                new ImportHost(component -> Optional.of(window), dialogs, worker, Runnable::run, scheduler,
                        VerilogImportExtension.TEXTS));
    }

    private VerilogImportExtension extension() {
        return extension(new FakeYosysLauncher((command, directory) -> ""));
    }

    private JMenuItem importItem() {
        JMenu importMenu = ImportMenu.find(view.menu(MenuId.FILE)).orElseThrow();
        return importMenu.getItem(importMenu.getItemCount() - 1);
    }

    /** Opens the window from the menu and presses «Importar JSON de Yosys…» in it. */
    private void importJson() {
        importItem().doClick();
        windows.getLast().jsonButton().doClick();
    }

    /** Opens the window from the menu and presses «Importar archivos .v / .sv…» in it. */
    private void importSources() {
        importItem().doClick();
        windows.getLast().sourcesButton().doClick();
    }

    private Path fixture(String name) throws IOException {
        return Files.copy(FIXTURES.resolve(name), folder.resolve(name));
    }

    private Path source(String name) throws IOException {
        return Files.writeString(folder.resolve(name), "module " + name.replaceAll("\\W", "_") + "; endmodule\n");
    }

    private Path severalModulesWithoutTop() throws IOException {
        return Files.writeString(folder.resolve("dos-modulos.json"), TWO_MODULES);
    }

    private static boolean isModulesScript(List<String> command) {
        return command.contains("-p") && command.getLast().contains(YosysScripts.TOP_FILE);
    }

    /** A Yosys that prints its version and, for a script, writes {@code netlist} as the JSON of every file. */
    private static FakeYosysLauncher yosysWriting(String netlist) {
        return new FakeYosysLauncher((command, directory) -> {
            if (!command.contains("-p")) {
                return "Yosys 0.71 (git sha1 test)\n";
            }
            Files.writeString(directory.resolve(YosysScripts.OUTPUT_FILE), netlist);
            if (isModulesScript(command)) {
                Files.writeString(directory.resolve(YosysScripts.TOP_FILE), netlist);
            }
            return "";
        });
    }

    private static String fixtureText(String name) throws IOException {
        return Files.readString(FIXTURES.resolve(name));
    }

    @Test
    void theItemIsInTheImportSubmenuAndGoesAwayOnDispose() {
        Runnable disposer = extension().install(view);

        assertThat(texts(ImportMenu.find(view.menu(MenuId.FILE)).orElseThrow())).containsExactly("Verilog (beta)…");
        disposer.run();
        assertThat(ImportMenu.find(view.menu(MenuId.FILE))).isEmpty();
    }

    @Test
    void theItemOpensTheWindowAndNothingIsImportedUntilAFileIsChosen() {
        extension().install(view);

        importItem().doClick();

        assertThat(windows).hasSize(1);
        assertThat(untitled).isEmpty();
        assertThat(problems).isEmpty();
        assertThat(remembered).isEmpty();
    }

    @Test
    void cancellingTheJsonChooserKeepsTheWindowAndDoesNothing() {
        extension().install(view);

        importJson();

        assertThat(windowsClosed).isZero();
        assertThat(untitled).isEmpty();
        assertThat(problems).isEmpty();
        assertThat(remembered).isEmpty();
    }

    @Test
    void aFileThatIsNotYosysJsonGetsItsOwnReasonAndOpensNothing() throws IOException {
        extension().install(view);
        choice = Optional.of(Files.writeString(folder.resolve("notas.json"), "esto no es JSON"));

        importJson();

        assertThat(untitled).isEmpty();
        assertThat(problems).hasSize(1);
        assertThat(problems.get(0)).contains("notas.json").contains("Yosys");
        assertThat(problemDetails.get(0)).isNotBlank();
    }

    @Test
    void aJsonWithoutModulesIsNotAYosysNetlistEither() throws IOException {
        extension().install(view);
        choice = Optional.of(Files.writeString(folder.resolve("otro.json"), "{\"nombre\": 1}"));

        importJson();

        assertThat(untitled).isEmpty();
        assertThat(problems).hasSize(1);
        assertThat(problems.get(0)).contains("otro.json");
    }

    @Test
    void aMissingFileIsReportedAsUnreadable() {
        extension().install(view);
        choice = Optional.of(folder.resolve("no-existe.json"));

        importJson();

        assertThat(untitled).isEmpty();
        assertThat(problems).hasSize(1);
        assertThat(problems.get(0)).contains("no-existe.json");
    }

    @Test
    void theFixtureOpensATabNamedAfterTheTopModuleAndItsFolderIsRemembered() throws IOException {
        extension().install(view);
        Path file = fixture("sumador-restador.bloques.json");
        choice = Optional.of(file);

        importJson();

        assertThat(problems).isEmpty();
        assertThat(untitled).hasSize(1);
        assertThat(untitled.get(0).name()).isEqualTo("sumador_restador");
        assertThat(untitled.get(0).components()).isNotEmpty();
        assertThat(shownDocuments.get(0).displayName()).isEqualTo("sumador_restador");
        assertThat(remembered).containsExactly(file);
        assertThat(windowsClosed).isEqualTo(1);
        assertThat(offeredModules).isEmpty();
    }

    @Test
    void whenTheImportLeavesNotesTheSharedReportShowsAfterTheTab() throws IOException {
        extension().install(view);
        // A state machine: until the machines are imported its cell is a note and a text on the canvas.
        choice = Optional.of(fixture("detector-101.bloques.json"));

        importJson();

        assertThat(untitled).hasSize(1);
        assertThat(reports).hasSize(1);
        assertThat(reports.get(0).isEmpty()).isFalse();
        assertThat(reportSummaries.get(0)).contains("detector_101");
    }

    /**
     * Tunnels are no loss: with nothing else to tell there is no report window, only a line in the status bar. (No
     * fixture needs a tunnel since the gate-level layout round, so the result is built here.)
     */
    @Test
    void whenTheOnlyThingToTellIsTunnelsThereIsNoReportWindowJustALine() {
        ImportHost host = new ImportHost(component -> Optional.of(window), dialogs, Runnable::run, Runnable::run,
                (milliseconds, action) -> () -> { }, new ImportHost.Texts("title", "summary", "problem"));
        ImportResult onlyTunnels = new ImportResult(new CircuitDocument(), List.of(ImportNote.about(
                ImportNote.Kind.INFORMATION, "alu_8", VerilogNotes.TUNNELS, "2", "b[4], y[4]·1")));

        host.show(view, onlyTunnels, "alu_8", "alu_8");

        assertThat(untitled).hasSize(1);
        assertThat(reports).isEmpty();
        assertThat(notices).singleElement().satisfies(line -> assertThat(line).startsWith("Conexiones por túnel (2)")
                .contains("b[4], y[4]·1"));
    }

    @Test
    void severalModulesAndNoTopAsksWhichOneAndImportsTheChosen() throws IOException {
        extension().install(view);
        choice = Optional.of(severalModulesWithoutTop());
        pickedModule = Optional.of("otro");

        importJson();

        assertThat(offeredModules).containsExactly(List.of("primero", "otro"));
        assertThat(untitled).hasSize(1);
        assertThat(untitled.get(0).name()).isEqualTo("otro");
        assertThat(shownDocuments.get(0).displayName()).isEqualTo("otro");
    }

    @Test
    void cancellingTheModuleChoiceImportsNothing() throws IOException {
        extension().install(view);
        choice = Optional.of(severalModulesWithoutTop());

        importJson();

        assertThat(offeredModules).hasSize(1);
        assertThat(untitled).isEmpty();
        assertThat(problems).isEmpty();
    }

    private static List<String> explanations(ImportReport report) {
        return report.circuits().stream().flatMap(circuit -> circuit.kinds().stream())
                .flatMap(kind -> kind.entries().stream()).map(ImportReport.Entry::explanation).toList();
    }

    @Test
    void aMachineWhoseSourceIsNotNextToTheJsonSaysWhichFileItDidNotFind() throws IOException {
        extension().install(view);
        choice = Optional.of(fixture("detector-101.bloques.json"));

        importJson();

        assertThat(explanations(reports.get(0))).anySatisfy(text -> assertThat(text)
                .contains("detector-101.v").contains("No encontr"));
    }

    @Test
    void aMachineWhoseSourceIsThereIsNamedAndGetsNoTalkOfFiles() throws IOException {
        extension().install(view);
        fixture("detector-101.v");
        choice = Optional.of(fixture("detector-101.bloques.json"));

        importJson();

        assertThat(untitled).hasSize(1);
        assertThat(reports.stream().flatMap(report -> explanations(report).stream()).toList())
                .noneSatisfy(text -> assertThat(text).contains("detector-101.v"));
    }

    @Test
    void noWindowToShowTheImportTellsTheUserInsteadOfLosingIt() throws IOException {
        Delayer never = (milliseconds, action) -> () -> { };
        new VerilogImportExtension(() -> folder, remembered::add, asks,
                new VerilogImportExtension.Environment(new FakeYosysLauncher((command, directory) -> ""),
                        name -> Optional.empty(), Runnable::run),
                new ImportHost(component -> Optional.empty(), dialogs, Runnable::run, Runnable::run, never,
                        VerilogImportExtension.TEXTS)).install(view);
        choice = Optional.of(fixture("sumador-restador.bloques.json"));

        importJson();

        assertThat(untitled).isEmpty();
        assertThat(problems).singleElement().satisfies(message -> assertThat(message).contains("sumador_restador"));
    }

    @Test
    void verilogFilesGoThroughYosysAndOpenATabNamedAfterTheModule() throws IOException {
        FakeYosysLauncher launcher = yosysWriting(fixtureText("sumador-restador.bloques.json"));
        extension(launcher).install(view);
        Path file = source("sumador.v");
        sourceChoice = Optional.of(List.of(file));

        importSources();

        assertThat(problems).isEmpty();
        assertThat(untitled).singleElement().satisfies(document -> assertThat(document.name())
                .isEqualTo("sumador_restador"));
        assertThat(offeredModules).isEmpty();
        assertThat(remembered).containsExactly(file);
        assertThat(windowsClosed).isEqualTo(1);
        assertThat(launcher.commands).hasSize(3);
        assertThat(launcher.commands.get(0)).endsWith("-V");
        assertThat(launcher.commands.get(1).getLast()).isEqualTo(YosysScripts.modules(List.of("sumador.v")));
        assertThat(launcher.commands.get(2).getLast()).isEqualTo(YosysScripts.circuit(VerilogLevel.BLOCKS,
                List.of("sumador.v"), "sumador_restador"));
    }

    @Test
    void theLevelTheUserChoseGoesToYosys() throws IOException {
        FakeYosysLauncher launcher = yosysWriting(fixtureText("sumador-restador.compuertas.json"));
        extension(launcher).install(view);
        sourceChoice = Optional.of(List.of(source("sumador.v")));
        importItem().doClick();
        windows.getLast().gatesRadio().doClick();

        windows.getLast().sourcesButton().doClick();

        assertThat(launcher.commands.getLast().getLast()).isEqualTo(YosysScripts.circuit(VerilogLevel.BASIC_GATES,
                List.of("sumador.v"), "sumador_restador"));
        assertThat(untitled).hasSize(1);
    }

    @Test
    void severalCandidateModulesAskWhichWithYosysGuessPreselected() throws IOException {
        extension(yosysWriting(TWO_MODULES)).install(view);
        sourceChoice = Optional.of(List.of(source("dos.v")));
        pickedModule = Optional.of("primero");

        importSources();

        assertThat(offeredModules).containsExactly(List.of("primero", "otro"));
        assertThat(preselected).containsExactly(Optional.empty());
        assertThat(untitled).singleElement().satisfies(document -> assertThat(document.name())
                .isEqualTo("primero"));
    }

    @Test
    void cancellingTheModuleChoiceOfFilesImportsNothingAndRunsNoSecondPass() throws IOException {
        FakeYosysLauncher launcher = yosysWriting(TWO_MODULES);
        extension(launcher).install(view);
        sourceChoice = Optional.of(List.of(source("dos.v")));

        importSources();

        assertThat(untitled).isEmpty();
        assertThat(problems).isEmpty();
        assertThat(launcher.commands).hasSize(2);
    }

    @Test
    void severalFilesAreAllGivenToYosys() throws IOException {
        FakeYosysLauncher launcher = yosysWriting(fixtureText("sumador-restador.bloques.json"));
        extension(launcher).install(view);
        sourceChoice = Optional.of(List.of(source("a.v"), source("b.sv")));

        importSources();

        assertThat(launcher.commands.get(1).getLast()).isEqualTo(YosysScripts.modules(List.of("a.v", "b.sv")));
        assertThat(progressTexts).startsWith("Yosys está leyendo a.v, b.sv…");
    }

    @Test
    void errorsInTheVerilogAreListedWithTheirLineAndNothingIsImported() throws IOException {
        FakeYosysLauncher launcher = new FakeYosysLauncher((command, directory) -> {
            if (!command.contains("-p")) {
                return "Yosys 0.71\n";
            }
            throw new FakeYosysLauncher.Failing("con-error.v:5: ERROR: syntax error, unexpected ';'\n");
        });
        extension(launcher).install(view);
        sourceChoice = Optional.of(List.of(source("con-error.v")));

        importSources();

        assertThat(untitled).isEmpty();
        assertThat(problems).isEmpty();
        assertThat(shownErrors).singleElement().satisfies(errors -> assertThat(errors).singleElement()
                .satisfies(message -> {
                    assertThat(message.file()).contains("con-error.v");
                    assertThat(message.line()).hasValue(5);
                }));
        assertThat(shownLogs.getFirst()).contains("syntax error");
    }

    @Test
    void errorsOfTheSecondPassAreListedToo() throws IOException {
        FakeYosysLauncher launcher = new FakeYosysLauncher((command, directory) -> {
            if (!command.contains("-p")) {
                return "Yosys 0.71\n";
            }
            if (isModulesScript(command)) {
                Files.writeString(directory.resolve(YosysScripts.OUTPUT_FILE), TWO_MODULES);
                Files.writeString(directory.resolve(YosysScripts.TOP_FILE), TWO_MODULES);
                return "";
            }
            throw new FakeYosysLauncher.Failing("ERROR: Module `\\hoja' is not part of the design.\n");
        });
        extension(launcher).install(view);
        sourceChoice = Optional.of(List.of(source("a.v")));
        pickedModule = Optional.of("otro");

        importSources();

        assertThat(untitled).isEmpty();
        assertThat(shownErrors).hasSize(1);
        assertThat(shownErrors.getFirst().getFirst().text()).contains("not part of the design");
    }

    @Test
    void aYosysThatCannotBeStartedAfterTheCheckSaysSoInAProblemDialog() throws IOException {
        FakeYosysLauncher launcher = new FakeYosysLauncher((command, directory) -> {
            if (command.contains("-p")) {
                throw new IOException("error=2, No such file or directory");
            }
            return "Yosys 0.71\n";
        });
        extension(launcher).install(view);
        sourceChoice = Optional.of(List.of(source("a.v")));

        importSources();

        assertThat(untitled).isEmpty();
        assertThat(problems).singleElement().satisfies(message -> assertThat(message).contains("Cambiar"));
        assertThat(problemDetails.getFirst()).contains("No such file");
    }

    @Test
    void yosysFindingNoModulesIsToldInPlainWords() throws IOException {
        extension(yosysWriting(NO_MODULES)).install(view);
        sourceChoice = Optional.of(List.of(source("vacio.v")));

        importSources();

        assertThat(untitled).isEmpty();
        assertThat(problems).singleElement().satisfies(message -> assertThat(message).contains("ningún módulo"));
    }

    @Test
    void yosysWarningsBecomeNotesInTheReportAfterTheTab() throws IOException {
        String json = fixtureText("sumador-restador.bloques.json");
        FakeYosysLauncher launcher = new FakeYosysLauncher((command, directory) -> {
            if (!command.contains("-p")) {
                return "Yosys 0.71\n";
            }
            Files.writeString(directory.resolve(YosysScripts.OUTPUT_FILE), json);
            Files.writeString(directory.resolve(YosysScripts.TOP_FILE), json);
            return "sumador.v:9: Warning: Identifier `\\x' is implicitly declared.\n";
        });
        extension(launcher).install(view);
        sourceChoice = Optional.of(List.of(source("sumador.v")));

        importSources();

        assertThat(untitled).hasSize(1);
        assertThat(reports).hasSize(1);
        assertThat(explanations(reports.getFirst())).anySatisfy(text -> assertThat(text)
                .contains("Yosys avisó").contains("implicitly declared"));
    }

    @Test
    void theProgressSaysWhichFilesYosysReadsAndTheSlowNoteComesLater() throws IOException {
        extension(yosysWriting(fixtureText("sumador-restador.bloques.json"))).install(view);
        sourceChoice = Optional.of(List.of(source("sumador.v")));
        holdTheWorker = true;
        importItem().doClick();
        workerQueue.forEach(Runnable::run);
        workerQueue.clear();
        windows.getLast().sourcesButton().doClick();

        int showAt = scheduledDelays.indexOf(ImportJob.PROGRESS_DELAY_MILLISECONDS);
        scheduledActions.get(showAt).run();
        int noteAt = scheduledDelays.size() - 1;
        assertThat(scheduledDelays.get(noteAt)).isGreaterThan(ImportJob.PROGRESS_DELAY_MILLISECONDS);
        assertThat(progressNotes).isEmpty();
        scheduledActions.get(noteAt).run();

        assertThat(progressTexts).containsExactly("Yosys está leyendo sumador.v…");
        assertThat(progressNotes).containsExactly("La primera vez Yosys se prepara; puede tardar un par de minutos.");
    }

    @Test
    void changingTheCommandSavesItAndAsksTheNewOneForItsVersion() throws IOException {
        FakeYosysLauncher launcher = yosysWriting(fixtureText("sumador-restador.bloques.json"));
        extension(launcher).install(view);
        importItem().doClick();
        typedCommand = Optional.of("  docker run yosys  ");

        windows.getLast().changeLink().doClick();

        assertThat(view.services().preferences().yosysCommand()).contains("docker run yosys");
        assertThat(launcher.commands.getLast()).containsExactly("docker", "run", "yosys", "-V");
    }

    @Test
    void cancellingTheCommandDialogChangesNothing() {
        FakeYosysLauncher launcher = yosysWriting(NO_MODULES);
        extension(launcher).install(view);
        importItem().doClick();

        windows.getLast().changeLink().doClick();

        assertThat(view.services().preferences().yosysCommand()).isEmpty();
        assertThat(launcher.commands).hasSize(1);
    }

    @Test
    void aChangeOfTheCommandInPreferencesMakesTheNextWindowAskYosysAgain() {
        FakeYosysLauncher launcher = yosysWriting(NO_MODULES);
        extension(launcher).install(view);
        importItem().doClick();
        importItem().doClick();
        assertThat(launcher.commands).as("the second window uses what is known").hasSize(1);

        view.services().preferences().setYosysCommand(Optional.of("otro"));
        view.services().preferences().setYosysCommand(Optional.empty());
        importItem().doClick();

        assertThat(launcher.commands).hasSize(2);
    }

    @Test
    void anUnrelatedPreferenceDoesNotMakeTheNextWindowAskYosysAgain() {
        FakeYosysLauncher launcher = yosysWriting(NO_MODULES);
        extension(launcher).install(view);
        importItem().doClick();

        view.services().preferences().setVerilogLevel(VerilogLevel.BASIC_GATES);
        importItem().doClick();

        assertThat(launcher.commands).hasSize(1);
    }
}
