package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.Animations;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.ImportMenu;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.MenuSlots;

import javax.swing.Action;
import javax.swing.JMenuItem;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Adds Herramientas ▸ «Circuito desde tabla de verdad…», «Practicar Karnaugh…» and «Circuito desde expresiones…», and
 * Archivo ▸ Importar ▸ «Tabla de verdad desde Excel/CSV…» (and their shortcut ids) to every editor view. Each click
 * opens a fresh Karnaugh wizard with an empty 3-input table (the solution, or the practice for «Practicar Karnaugh…»),
 * a fresh expressions dialog or a fresh import dialog; their «Crear» puts the circuit in a new window or over this
 * view. The view's truth-table windows ({@link EditorView#setTableWizard}), the expressions dialog's «Ver en
 * Karnaugh…» and the import's «Abrir en el asistente» can also open a (solution) wizard on their table.
 */
public final class KarnaughExtension implements EditorExtension {

    static final String SHORTCUT_ID = "tools.circuitFromTruthTable";
    static final String PRACTICE_SHORTCUT_ID = "tools.karnaughPractice";
    static final String IMPORT_SHORTCUT_ID = "file.importTruthTable";
    static final String EXPRESSIONS_SHORTCUT_ID = "tools.circuitFromExpressions";

    private final KarnaughWizard.Opener opener;
    private final TableImportPanel.Opener importOpener;
    private final ExpressionsPanel.Opener expressionsOpener;
    private final TableSources sources;
    private final KarnaughCost cost;
    private final Function<EditorView, CreationTarget> targets;
    private final Background background;

    /**
     * The real dialog, the generator's cost, the library of {@code service}, circuits built off the EDT; the import's
     * file chooser opens in {@code startDirectory} and reports the chosen file to {@code chosen} (the folder «Abrir»
     * uses and remembers).
     */
    public KarnaughExtension(LibraryService service, Supplier<Path> startDirectory, Consumer<Path> chosen) {
        this(KarnaughWizard.Opener.dialog(), TableImportPanel.Opener.dialog(), ExpressionsPanel.Opener.dialog(),
                TableSources.system(startDirectory, chosen), KarnaughCost.GENERATOR,
                view -> new ViewCreationTarget(view, service), Background.application());
    }

    /**
     * @param sources    where the import dialog reads tables
     * @param targets    where a view's wizard and import dialog create circuits
     * @param background where tables are read and circuits are built
     */
    public KarnaughExtension(KarnaughWizard.Opener opener, TableImportPanel.Opener importOpener,
                             ExpressionsPanel.Opener expressionsOpener, TableSources sources, KarnaughCost cost,
                             Function<EditorView, CreationTarget> targets, Background background) {
        this.opener = opener;
        this.importOpener = importOpener;
        this.expressionsOpener = expressionsOpener;
        this.sources = sources;
        this.cost = cost;
        this.targets = targets;
        this.background = background;
    }

    @Override
    public Runnable install(EditorView view) {
        CreationTarget target = targets.apply(view);
        BooleanSupplier animations = () -> Animations.enabled(view.services().preferences());
        Action action = Actions.of(Messages.text("action.circuitFromTruthTable"),
                () -> opener.open(view, new KarnaughWizard(new KarnaughModel(), cost, target, background,
                        animations)));
        Runnable toolsItemRemover = MenuSlots.install(view, MenuSlot.CIRCUIT_FROM_TRUTH_TABLE, action, SHORTCUT_ID);
        Action practiceAction = Actions.of(Messages.text("action.karnaughPractice"),
                () -> opener.open(view, new KarnaughWizard(new KarnaughModel(), cost, target, background,
                        KarnaughWizard.Mode.PRACTICE, animations)));
        Runnable practiceRemover = MenuSlots.install(view, MenuSlot.KARNAUGH_PRACTICE, practiceAction,
                PRACTICE_SHORTCUT_ID);
        // The truth-table window's «Abrir en el asistente de Karnaugh» opens a wizard on its table.
        view.setTableWizard(spec -> {
            KarnaughModel model = new KarnaughModel();
            model.load(spec);
            opener.open(view, new KarnaughWizard(model, cost, target, background, animations));
        });

        // «Ver en Karnaugh…» of the expressions dialog: a wizard over it on the expressions' table (read-only there),
        // showing the groups (step 3); going back leaves the expressions as they were, creating closes both.
        ExpressionsPanel.WizardOpener openInWizard = (owner, spec) ->
                openOverExpressions(owner, spec, target, animations);
        Action expressionsAction = Actions.of(Messages.text("action.circuitFromExpressions"),
                () -> expressionsOpener.open(view, new ExpressionsPanel(target, background,
                        view.services().preferences(), cost, openInWizard)));
        Runnable expressionsRemover = MenuSlots.install(view, MenuSlot.CIRCUIT_FROM_EXPRESSIONS, expressionsAction,
                EXPRESSIONS_SHORTCUT_ID);

        // «Abrir en el asistente» of the import dialog: that dialog is closed, the normal (editable) wizard opens over
        // the view on the map, with the table and the dialog's options.
        TableImportPanel.WizardOpener importInWizard = (spec, options) ->
                openOverImport(view, spec, options, target, animations);
        Action importAction = Actions.of(Messages.text("action.importTruthTable"),
                () -> importOpener.open(view, new TableImportPanel(sources, target, background, importInWizard)));
        Runnable importItemRemover = ImportMenu.add(view.menu(MenuId.FILE), new JMenuItem(importAction));
        Runnable importShortcutRemover = view.registerShortcutAction(IMPORT_SHORTCUT_ID, importAction);
        return inOrder(() -> view.setTableWizard(null), importShortcutRemover, importItemRemover, expressionsRemover,
                practiceRemover, toolsItemRemover);
    }

    /** A wizard over the expressions dialog, on its table, showing the groups (step 3). */
    private void openOverExpressions(ExpressionsPanel owner, TruthTableSpec spec, CreationTarget target,
                                     BooleanSupplier animations) {
        KarnaughModel model = new KarnaughModel();
        model.load(spec);
        KarnaughWizard wizard = new KarnaughWizard(model, cost, target, background, animations);
        wizard.showTableFromExpressions(owner::closeAfterCreating);
        wizard.goTo(KarnaughWizard.Step.GROUPS);
        opener.open(owner, wizard);
    }

    /** The normal (editable) wizard over {@code view}, on the map, with the import dialog's table and options. */
    private void openOverImport(EditorView view, TruthTableSpec spec, WizardOptions options, CreationTarget target,
                                BooleanSupplier animations) {
        KarnaughModel model = new KarnaughModel();
        model.load(spec);
        model.setOptions(options);
        KarnaughWizard wizard = new KarnaughWizard(model, cost, target, background, animations);
        wizard.goTo(KarnaughWizard.Step.MAP);
        opener.open(view, wizard);
    }

    /** What runs each of {@code removers}, in the order given. */
    private static Runnable inOrder(Runnable... removers) {
        return () -> {
            for (Runnable remover : removers) {
                remover.run();
            }
        };
    }
}
