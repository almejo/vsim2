package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.importreport.Delayer;
import cl.almejo.vsim.ui.importreport.ImportDialogs;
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

import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static org.assertj.core.api.Assertions.assertThat;

class VerilogImportExtensionTest {

    private static final Path FIXTURES = Path.of("../core/src/test/resources/verilog");

    @TempDir
    Path folder;

    private final List<CircuitDocument> untitled = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    private final List<String> problemDetails = new ArrayList<>();
    private final List<ImportReport> reports = new ArrayList<>();
    private final List<String> reportSummaries = new ArrayList<>();
    private final List<EditorView> shownViews = new ArrayList<>();
    private final List<OpenDocument> shownDocuments = new ArrayList<>();
    private final List<Path> remembered = new ArrayList<>();
    private final List<List<String>> offeredModules = new ArrayList<>();
    private Optional<Path> choice = Optional.empty();
    private Optional<String> pickedModule = Optional.empty();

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
        public ImportJob.Progress progress(Component parent) {
            return new ImportJob.Progress() {
                @Override public void show(Runnable cancel) { }
                @Override public void hide() { }
            };
        }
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

    private VerilogImportExtension extension() {
        Delayer never = (milliseconds, action) -> () -> { };
        return new VerilogImportExtension(() -> folder, remembered::add, (parent, directory) -> choice,
                component -> Optional.of(window), (parent, modules) -> {
                    offeredModules.add(modules);
                    return pickedModule;
                }, dialogs, Runnable::run, Runnable::run, never);
    }

    private JMenuItem importItem() {
        JMenu importMenu = ImportMenu.find(view.menu(MenuId.FILE)).orElseThrow();
        return importMenu.getItem(importMenu.getItemCount() - 1);
    }

    private Path fixture(String name) throws IOException {
        return Files.copy(FIXTURES.resolve(name), folder.resolve(name));
    }

    private Path severalModulesWithoutTop() throws IOException {
        String module = """
                {"ports": {"a": {"direction": "input", "bits": [2]}, "y": {"direction": "output", "bits": [2]}},
                 "cells": {}, "netnames": {"a": {"bits": [2]}, "y": {"bits": [2]}}}""";
        return Files.writeString(folder.resolve("dos-modulos.json"),
                "{\"modules\": {\"primero\": " + module + ", \"otro\": " + module + "}}");
    }

    @Test
    void theItemIsInTheImportSubmenuAndGoesAwayOnDispose() {
        Runnable disposer = extension().install(view);

        assertThat(texts(ImportMenu.find(view.menu(MenuId.FILE)).orElseThrow())).containsExactly("JSON de Yosys…");
        disposer.run();
        assertThat(ImportMenu.find(view.menu(MenuId.FILE))).isEmpty();
    }

    @Test
    void cancellingTheChooserDoesNothing() {
        extension().install(view);

        importItem().doClick();

        assertThat(untitled).isEmpty();
        assertThat(problems).isEmpty();
        assertThat(remembered).isEmpty();
    }

    @Test
    void aFileThatIsNotYosysJsonGetsItsOwnReasonAndOpensNothing() throws IOException {
        extension().install(view);
        choice = Optional.of(Files.writeString(folder.resolve("notas.json"), "esto no es JSON"));

        importItem().doClick();

        assertThat(untitled).isEmpty();
        assertThat(problems).hasSize(1);
        assertThat(problems.get(0)).contains("notas.json").contains("Yosys");
        assertThat(problemDetails.get(0)).isNotBlank();
    }

    @Test
    void aJsonWithoutModulesIsNotAYosysNetlistEither() throws IOException {
        extension().install(view);
        choice = Optional.of(Files.writeString(folder.resolve("otro.json"), "{\"nombre\": 1}"));

        importItem().doClick();

        assertThat(untitled).isEmpty();
        assertThat(problems).hasSize(1);
        assertThat(problems.get(0)).contains("otro.json");
    }

    @Test
    void aMissingFileIsReportedAsUnreadable() {
        extension().install(view);
        choice = Optional.of(folder.resolve("no-existe.json"));

        importItem().doClick();

        assertThat(untitled).isEmpty();
        assertThat(problems).hasSize(1);
        assertThat(problems.get(0)).contains("no-existe.json");
    }

    @Test
    void theFixtureOpensATabNamedAfterTheTopModuleAndItsFolderIsRemembered() throws IOException {
        extension().install(view);
        Path file = fixture("sumador-restador.bloques.json");
        choice = Optional.of(file);

        importItem().doClick();

        assertThat(problems).isEmpty();
        assertThat(untitled).hasSize(1);
        assertThat(untitled.get(0).name()).isEqualTo("sumador_restador");
        assertThat(untitled.get(0).components()).isNotEmpty();
        assertThat(shownDocuments.get(0).displayName()).isEqualTo("sumador_restador");
        assertThat(remembered).containsExactly(file);
        assertThat(offeredModules).isEmpty();
    }

    @Test
    void whenTheImportLeavesNotesTheSharedReportShowsAfterTheTab() throws IOException {
        extension().install(view);
        // A state machine: until the machines are imported its cell is a note and a text on the canvas.
        choice = Optional.of(fixture("detector-101.bloques.json"));

        importItem().doClick();

        assertThat(untitled).hasSize(1);
        assertThat(reports).hasSize(1);
        assertThat(reports.get(0).isEmpty()).isFalse();
        assertThat(reportSummaries.get(0)).contains("detector_101");
    }

    @Test
    void severalModulesAndNoTopAsksWhichOneAndImportsTheChosen() throws IOException {
        extension().install(view);
        choice = Optional.of(severalModulesWithoutTop());
        pickedModule = Optional.of("otro");

        importItem().doClick();

        assertThat(offeredModules).containsExactly(List.of("primero", "otro"));
        assertThat(untitled).hasSize(1);
        assertThat(untitled.get(0).name()).isEqualTo("otro");
        assertThat(shownDocuments.get(0).displayName()).isEqualTo("otro");
    }

    @Test
    void cancellingTheModuleChoiceImportsNothing() throws IOException {
        extension().install(view);
        choice = Optional.of(severalModulesWithoutTop());

        importItem().doClick();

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

        importItem().doClick();

        assertThat(explanations(reports.get(0))).anySatisfy(text -> assertThat(text)
                .contains("detector-101.v").contains("No encontr"));
    }

    @Test
    void aMachineWhoseSourceIsThereIsNamedAndGetsNoTalkOfFiles() throws IOException {
        extension().install(view);
        fixture("detector-101.v");
        choice = Optional.of(fixture("detector-101.bloques.json"));

        importItem().doClick();

        assertThat(untitled).hasSize(1);
        assertThat(reports.stream().flatMap(report -> explanations(report).stream()).toList())
                .noneSatisfy(text -> assertThat(text).contains("detector-101.v"));
    }

    @Test
    void noWindowToShowTheImportTellsTheUserInsteadOfLosingIt() throws IOException {
        Delayer never = (milliseconds, action) -> () -> { };
        new VerilogImportExtension(() -> folder, remembered::add, (parent, directory) -> choice,
                component -> Optional.empty(), (parent, modules) -> Optional.empty(), dialogs, Runnable::run,
                Runnable::run, never).install(view);
        choice = Optional.of(fixture("sumador-restador.bloques.json"));

        importItem().doClick();

        assertThat(untitled).isEmpty();
        assertThat(problems).singleElement().satisfies(message -> assertThat(message).contains("sumador_restador"));
    }
}
