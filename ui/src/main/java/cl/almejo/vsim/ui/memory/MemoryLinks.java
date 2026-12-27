package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.CompositeCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.memory.MemoryFileEncoding;
import cl.almejo.vsim.core.memory.MemoryLinkPaths;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;

import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.KeyboardFocusManager;
import java.beans.PropertyChangeListener;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Memories linked to a text file (memory spec §8.2): «Enlazar…», «Desenlazar…» and «Abrir en editor externo» for the
 * content editor and the inspector, the one {@link LinkedMemoryWatcher} of each open document, and where the link
 * points.
 * <p>
 * While a circuit is open its memories keep their links <b>absolute</b>; the file keeps them relative to the
 * circuit's folder ({@link MemoryLinkPaths#storedLinkPath}), written by {@link MemoryLinkPaths#relativeLinks} when
 * saving and read back by {@link MemoryLinkPaths#absoluteLinks} when opening. So «Guardar como» to another folder, an
 * unsaved circuit and a part pasted into another circuit all keep pointing at the same file. VSim never writes a
 * linked file.
 */
public final class MemoryLinks implements MemoryLinkActions {

    /** How often each document's linked files are looked at, besides when a window gets the focus. */
    static final int POLL_INTERVAL_MILLISECONDS = 1000;

    /** Starts polling a document's linked files; returns what stops it. Injectable so tests poll by hand. */
    public interface PollScheduler {

        /** Never polls by itself: tests call {@link LinkedMemoryWatcher#poll()}. */
        PollScheduler MANUAL = poll -> () -> { };

        Runnable start(Runnable poll);

        /** Every second and whenever a VSim window gets the focus, on the EDT; the first poll right after starting. */
        static PollScheduler swing() {
            return PollScheduler::startSwingPolling;
        }

        private static Runnable startSwingPolling(Runnable poll) {
            Timer timer = new Timer(POLL_INTERVAL_MILLISECONDS, event -> poll.run());
            timer.setRepeats(true);
            timer.start();
            PropertyChangeListener focus = event -> {
                if (event.getNewValue() != null) {
                    poll.run();
                }
            };
            KeyboardFocusManager focusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
            focusManager.addPropertyChangeListener("activeWindow", focus);
            SwingUtilities.invokeLater(poll);
            return () -> {
                timer.stop();
                focusManager.removePropertyChangeListener("activeWindow", focus);
            };
        }
    }

    /** A document's watcher and how many views of it are open. */
    private static final class Watched {
        private final LinkedMemoryWatcher watcher;
        private final Runnable stop;
        private int views;

        private Watched(LinkedMemoryWatcher watcher, Runnable stop) {
            this.watcher = watcher;
            this.stop = stop;
        }
    }

    private final MemoryLinkPrompts prompts;
    private final ExternalEditor externalEditor;
    private final PollScheduler scheduler;
    private final MemoryFileImport fileImport;
    private final Map<OpenDocument, Watched> watched = new IdentityHashMap<>();

    public MemoryLinks(MemoryLinkPrompts prompts, ExternalEditor externalEditor, PollScheduler scheduler) {
        this.prompts = prompts;
        this.externalEditor = externalEditor;
        this.scheduler = scheduler;
        this.fileImport = new MemoryFileImport(prompts);
    }

    /** The application's: real file choosers, the system's editor, polling every second and on focus. */
    public static MemoryLinks standard() {
        return new MemoryLinks(new SwingMemoryLinkPrompts(), ExternalEditor.system(), PollScheduler.swing());
    }

    /** Making a memory of a file (Archivo ▸ Importar, a drop). */
    public MemoryFileImport fileImport() {
        return fileImport;
    }

    // Link actions

    @Override
    public void link(EditorView view, ElementId componentId) {
        prompts.chooseLink(view, MemoryFolder.startOf(view)).ifPresent(chosen -> linkChosen(view, componentId, chosen));
    }

    private void linkChosen(EditorView view, ElementId componentId, ChosenFile chosen) {
        MemoryFolder.remember(view, chosen.file());
        link(view.openDocument(), componentId, chosen.file(), chosen.encoding())
                .ifPresent(message -> prompts.inform(view, message));
    }

    /**
     * Links the memory {@code componentId} to {@code file}: its contents become the file's (a copy kept in the
     * circuit), one undo step. Empty when done; the message for the user when the file cannot be read (nothing
     * changes then).
     */
    Optional<String> link(OpenDocument document, ElementId componentId, Path file) {
        return link(document, componentId, file, MemoryFileEncoding.AUTO);
    }

    /**
     * As {@link #link(OpenDocument, ElementId, Path)}, reading the file as {@code encoding} says (a binary file only
     * goes in a memory of words of whole bytes that holds all of it). The memory also remembers the file's name and
     * how it was read, for its face.
     */
    Optional<String> link(OpenDocument document, ElementId componentId, Path file, MemoryFileEncoding encoding) {
        Optional<Component> component = memory(document, componentId);
        if (component.isEmpty()) {
            return Optional.empty();
        }
        MemoryFileIo.Loaded read;
        try {
            read = MemoryFileIo.load(file, encoding)
                    .forMemory(component.get(), document.registry().typeOf(component.get()));
        } catch (MemoryFileIo.Unreadable problem) {
            return Optional.of(problem.getMessage());
        }
        Map<String, Object> changes = new HashMap<>(read.sourceParameters());
        changes.put(MemoryTypes.CONTENTS, read.contents().encode());
        changes.put(MemoryTypes.LINK, MemoryLinkPaths.storedLinkPath(file, Optional.empty()));
        document.execute(changing(document, component.get(), changes, "command.linkMemory"));
        return Optional.empty();
    }

    /** The content editor asked first: the link goes, the contents stay in the circuit. One undo step. */
    @Override
    public void unlink(EditorView view, ElementId componentId) {
        memory(view.openDocument(), componentId).filter(component -> !MemoryLinkPaths.linkOf(component).isEmpty())
                .ifPresent(component -> view.openDocument().execute(changing(view.openDocument(), component,
                        Map.of(MemoryTypes.LINK, ""), "command.unlinkMemory")));
    }

    @Override
    public void openExternal(EditorView view, ElementId componentId) {
        Optional<Component> component = memory(view.openDocument(), componentId);
        Optional<Path> file = component.flatMap(memory ->
                MemoryLinkPaths.linkedFile(memory, view.openDocument().path()));
        if (file.isEmpty()) {
            return;
        }
        String shown = MemoryLinkPaths.displayPath(MemoryLinkPaths.linkOf(component.get()), view.openDocument().path());
        if (!Files.isRegularFile(file.get())) {
            prompts.inform(view, Messages.format("memory.link.missing", shown));
            return;
        }
        if (!externalEditor.open(file.get(), view.services().preferences().externalEditor())) {
            prompts.inform(view, Messages.format("memory.external.failed", shown));
        }
    }

    // Watchers

    /** The watcher of {@code document}, made (and its polling started) by the first of its views. */
    LinkedMemoryWatcher acquireWatcher(OpenDocument document) {
        Watched entry = watched.computeIfAbsent(document, key -> {
            LinkedMemoryWatcher watcher = new LinkedMemoryWatcher(key);
            return new Watched(watcher, scheduler.start(watcher::poll));
        });
        entry.views++;
        return entry.watcher;
    }

    /** One view of {@code document} closed; the last one stops its watcher. */
    void releaseWatcher(OpenDocument document) {
        Watched entry = watched.get(document);
        if (entry != null && --entry.views == 0) {
            watched.remove(document);
            entry.stop.run();
        }
    }

    /** The watcher of {@code document} while one of its views is open. */
    public Optional<LinkedMemoryWatcher> watcherOf(OpenDocument document) {
        return Optional.ofNullable(watched.get(document)).map(entry -> entry.watcher);
    }

    /** Whether any memory of {@code document} is linked to {@code file}: VSim never writes such a file. */
    public static boolean isLinkedByAny(OpenDocument document, Path file) {
        for (Component component : List.copyOf(document.document().components())) {
            if (MemoryLinkPaths.isMemory(component) && MemoryLinkPaths.linkedFile(component, document.path())
                    .filter(linked -> MemoryLinkPaths.isSameFile(linked, file)).isPresent()) {
                return true;
            }
        }
        return false;
    }

    // Helpers shared by the memory package

    /**
     * One undo step named {@code descriptionKey} that sets {@code changes} on the parameters {@code component} has
     * when it runs.
     */
    static Command changing(OpenDocument document, Component component, Map<String, Object> changes,
                            String descriptionKey) {
        ComponentType type = document.registry().typeOf(component);
        Map<String, Object> parameters = new HashMap<>(component.parameters());
        parameters.putAll(changes);
        return new CompositeCommand(descriptionKey,
                List.of(new ChangeParametersCommand(component.id(), type, parameters)));
    }

    static Optional<Component> memory(OpenDocument document, ElementId componentId) {
        return document.document().component(componentId).filter(MemoryLinkPaths::isMemory);
    }
}
