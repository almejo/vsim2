package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.Application;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.library.SwingLibraryDialogs;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.WindowCommands;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;

/**
 * A machine's tab with every editor extension of the application installed (the real menus, toolbar and features),
 * laid out at 1200 × 800 with the diagram at 900 × 600, for the tests of what works on the diagram.
 */
final class MachineViewFixture implements AutoCloseable {

    final AppPreferences preferences = AppPreferences.inMemory();
    final OpenDocument document;
    final OpenDocument place;
    final EditorView view;
    final MachineMode mode;
    final MachineCanvas canvas;
    private final LibraryService service;

    MachineViewFixture(Path directory) {
        this(directory, extensions -> extensions);
    }

    /** As above, {@code adapt} giving the extensions to install from the application's (a test swaps its fakes in). */
    MachineViewFixture(Path directory, UnaryOperator<List<EditorExtension>> adapt) {
        this(directory, adapt, NO_WINDOW);
    }

    /**
     * As above, the tab living in a window that is {@code window} (a test gives it the tabs it brings to the front).
     */
    MachineViewFixture(Path directory, UnaryOperator<List<EditorExtension>> adapt, WindowCommands window) {
        Messages.initialize(Messages.SPANISH);
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        preferences.setLibraryDirectory(Optional.of(directory.resolve("library")));
        ComponentLibrary library = new ComponentLibrary();
        service = new LibraryService(preferences, library, registry, Runnable::run);
        List<EditorExtension> extensions = new ArrayList<>(
                Application.editorExtensions(service, SwingLibraryDialogs.INSTANCE).stream()
                        .filter(extension -> !(extension instanceof MachineModeExtension))
                        .toList());
        extensions.add(new MachineModeExtension((snapshot, instancePath) -> Optional.empty()));
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, library, adapt.apply(extensions));
        document = MachineFixtures.circuitWithGeneratedMachines(2);
        place = document.openBody(MachineFixtures.DEFINITION_ID,
                Optional.of(MachineFixtures.copies(document).get(1)));
        view = new EditorView(place, services, window);
        view.setSize(1200, 800);
        view.doLayout();
        mode = MachineMode.of(view).orElseThrow();
        canvas = mode.canvas();
        canvas.setBounds(0, 0, 900, 600);
    }

    @Override
    public void close() {
        view.dispose();
        place.close();
        document.close();
        service.close();
    }
}
