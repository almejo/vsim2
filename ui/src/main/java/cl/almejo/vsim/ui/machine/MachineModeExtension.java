package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

import java.util.List;
import java.util.Objects;

/**
 * Puts the tab of every «Máquina de estados» in machine mode ({@link MachineMode}); other tabs are left as they are.
 * Installed after every extension that adds a menu item, a toolbar button or a shortcut, so it sees them all. In every
 * tab, a machine's row in Problemas goes to the machine ({@link MachineProblemNavigation}), and a machine's piece
 * shows its machine's name in Propiedades, to rename it ({@link MachineNameRows}), and a summary of its machine with
 * «Entrar ↘ para cambiarlas» ({@link MachinePieceRows}); «Duplicar como otra máquina» is offered in Editar, on a
 * machine's piece and in the palette ({@link MachineDuplicationActions}); a machine's test mode starts from Lógica ▸
 * «Probar la máquina…» and from a machine's piece too ({@link MachineTestEntries}); Lógica ▸ «Convertir a
 * circuito…», with its other entries, turns a machine into flip-flops and gates ({@link MachineConvertEntries});
 * and Lógica ▸ «¿Qué máquina es?» reads a selection as a new machine
 * ({@link MachineInferenceEntry}).
 */
public final class MachineModeExtension implements EditorExtension {

    private final MachineStateSource stateSource;
    private final MachineInferenceEntry.Screen inferenceScreen;
    private final Background background;

    public MachineModeExtension() {
        this(MachineStateSource.standard());
    }

    /** With the active state read through {@code stateSource} (tests). */
    MachineModeExtension(MachineStateSource stateSource) {
        this(stateSource, MachineInferenceScreen.dialogs(), Background.application());
    }

    /** With «¿Qué máquina es?» answering on {@code inferenceScreen} and reading on {@code background} (tests). */
    MachineModeExtension(MachineInferenceEntry.Screen inferenceScreen, Background background) {
        this(MachineStateSource.standard(), inferenceScreen, background);
    }

    private MachineModeExtension(MachineStateSource stateSource, MachineInferenceEntry.Screen inferenceScreen,
                                 Background background) {
        this.stateSource = Objects.requireNonNull(stateSource, "stateSource");
        this.inferenceScreen = Objects.requireNonNull(inferenceScreen, "inferenceScreen");
        this.background = Objects.requireNonNull(background, "background");
    }

    @Override
    public Runnable install(EditorView view) {
        // before the machine mode: a machine's tab disables «Duplicar como otra máquina» with the circuit's actions
        Runnable removeDuplication = MachineDuplicationActions.install(view);
        // before the machine mode too: a machine's tab keeps Lógica ▸ «Probar la máquina…»
        MachineTestEntries testEntries = MachineTestEntries.install(view);
        // and Lógica ▸ «Convertir a circuito…»
        MachineConvertEntries convertEntries = MachineConvertEntries.install(view);
        // and Lógica ▸ «¿Qué máquina es?»: the circuit's tabs offer it, a machine's tab disables it
        MachineInferenceEntry inferenceEntry = MachineInferenceEntry.install(view, inferenceScreen, background);
        Runnable leaveMachineMode = MachineMode.install(view, stateSource);
        testEntries.followMachineMode();
        convertEntries.followMachineMode();
        Runnable removeHelpItem = MachineTestHelp.installMenuItem(view);
        Runnable stopNavigating = MachineProblemNavigation.install(view);
        Runnable removeNameRows = view.labelFeatures().properties()
                .addComponentRows(new MachineNameRows(view.openDocument(), MachineLibrary.of(view)));
        Runnable removePieceRows = view.labelFeatures().properties()
                .addComponentRows(new MachinePieceRows(view.openDocument(), view::enterComponent));
        // last: a new view of a machine being tested (Nueva vista, the group moved) tests too, everything installed
        MachineMode.of(view).ifPresent(MachineMode::joinTheTestUnderWay);
        List<Runnable> undos = List.of(removePieceRows, removeNameRows, stopNavigating, removeHelpItem,
                convertEntries::uninstall, leaveMachineMode, inferenceEntry::uninstall, testEntries::uninstall,
                removeDuplication);
        return () -> undos.forEach(Runnable::run);
    }
}
