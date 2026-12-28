package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.ui.i18n.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Component;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Reads the circuit files the user asks for and, when one cannot be read, tells the user why ({@link FileProblem})
 * through the {@link FileProblemDialog} seam, besides logging it. Inside {@link #collecting} the problems go to
 * who asked instead (the start, which tells them all in one {@link UnopenedFiles} once a window is open).
 */
final class OpeningFiles {

    private static final Logger LOGGER = LoggerFactory.getLogger(OpeningFiles.class);

    private final ComponentTypeRegistry registry;
    private final FileProblemDialog dialog;
    /** Who keeps the problems while {@link #collecting}; empty otherwise. */
    private Optional<Consumer<FileProblem>> collector = Optional.empty();

    OpeningFiles(ComponentTypeRegistry registry, FileProblemDialog dialog) {
        this.registry = registry;
        this.dialog = dialog;
    }

    /** The document of {@code file}; empty (after telling the user) when it cannot be read. */
    Optional<OpenDocument> read(Path file, Component requester) {
        try {
            OpenDocument opened = OpenDocument.open(file, registry);
            opened.setHeld(true); // it starts when a tab of it is first seen
            return Optional.of(opened);
        } catch (CircuitFormatException exception) {
            report(file, exception, requester);
            return Optional.empty();
        }
    }

    /** Logs and tells the user (or, inside {@link #collecting}, hands over) why {@code file} did not open. */
    void report(Path file, CircuitFormatException exception, Component requester) {
        LOGGER.warn("Could not open {}", file, exception);
        FileProblem problem = FileProblem.of(file, exception);
        collector.ifPresentOrElse(keeper -> keeper.accept(problem), () -> dialog.show(requester,
                Messages.text("fileproblem.title"), problem.message(), problem.details()));
    }

    /** Runs {@code openings}; the problems met meanwhile go to {@code keeper} instead of a dialog each. */
    void collecting(Consumer<FileProblem> keeper, Runnable openings) {
        Optional<Consumer<FileProblem>> previous = collector;
        collector = Optional.of(keeper);
        try {
            openings.run();
        } finally {
            collector = previous;
        }
    }
}
