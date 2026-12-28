package cl.almejo.vsim.core.memory;

import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.library.ComponentDefinition;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Where a memory's linked file is, as paths: how a link is stored (relative to the circuit's folder, with {@code /}),
 * resolved, shown and made absolute or relative again for a whole document. Pure {@code java.nio}: the editor and
 * the AI's reads share it.
 */
public final class MemoryLinkPaths {

    private MemoryLinkPaths() {
    }

    /**
     * How a link to {@code file} is written: relative to the folder of {@code circuitFile} with {@code /} between
     * names («programas/rom.hex», «../datos/rom.hex»); absolute when the circuit is unsaved or the file is on another
     * drive.
     */
    public static String storedLinkPath(Path file, Optional<Path> circuitFile) {
        Path absolute = file.toAbsolutePath().normalize();
        Optional<Path> folder = circuitFile.map(circuit -> circuit.toAbsolutePath().normalize().getParent());
        if (folder.isPresent()) {
            try {
                return slashes(folder.get().relativize(absolute));
            } catch (IllegalArgumentException otherDrive) {
                return slashes(absolute);
            }
        }
        return slashes(absolute);
    }

    /** The file a stored link points at: {@code stored} against the folder of {@code circuitFile} when relative. */
    public static Path resolve(String stored, Optional<Path> circuitFile) {
        Path path = Path.of(stored);
        if (path.isAbsolute()) {
            return path.normalize();
        }
        Optional<Path> folder = circuitFile.map(circuit -> circuit.toAbsolutePath().normalize().getParent());
        return (folder.isPresent() ? folder.get().resolve(path) : path.toAbsolutePath())
                .normalize();
    }

    /**
     * The link as the user reads it: relative to the circuit when it is saved («programas/rom.hex»); an absolute one
     * as the system writes it («C:\Users\…» on Windows), not with the {@code /} it is stored with.
     */
    public static String displayPath(String stored, Optional<Path> circuitFile) {
        try {
            String shown = storedLinkPath(resolve(stored, circuitFile), circuitFile);
            Path path = Path.of(shown);
            return path.isAbsolute() ? path.toString() : shown;
        } catch (InvalidPathException unusable) {
            return stored;
        }
    }

    /** The file {@code memory} is linked to, empty when it is not linked (or the link is not a path here). */
    public static Optional<Path> linkedFile(Component memory, Optional<Path> circuitFile) {
        String link = linkOf(memory);
        if (link.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(resolve(link, circuitFile));
        } catch (InvalidPathException unusable) {
            return Optional.empty();
        }
    }

    /** Whether {@code first} and {@code second} name the same file (also through links, when both exist). */
    public static boolean isSameFile(Path first, Path second) {
        Path firstAbsolute = first.toAbsolutePath().normalize();
        Path secondAbsolute = second.toAbsolutePath().normalize();
        if (firstAbsolute.equals(secondAbsolute)) {
            return true;
        }
        try {
            return Files.exists(firstAbsolute) && Files.exists(secondAbsolute)
                    && Files.isSameFile(firstAbsolute, secondAbsolute);
        } catch (IOException exception) {
            return false;
        }
    }

    /**
     * Makes every link of {@code document}'s memories absolute against {@code circuitFile}, also those inside its
     * definitions (a link made inside a component is the component's), a circuit just read; not an edit: no undo
     * step, the document stays unmodified.
     */
    public static void absoluteLinks(CircuitDocument document, Optional<Path> circuitFile) {
        UnaryOperator<Component> absolute = absoluteLink(circuitFile);
        for (Component component : List.copyOf(document.components())) {
            Component changed = absolute.apply(component);
            if (changed != component) {
                document.replace(changed);
            }
        }
        for (ComponentDefinition definition : document.definitions()) {
            ComponentDefinition changed = definition.withBodyComponents(absolute);
            if (changed != definition) {
                document.putDefinition(changed);
            }
        }
    }

    /** A memory with its link absolute against {@code circuitFile}; any other component, or one already so, as is. */
    private static UnaryOperator<Component> absoluteLink(Optional<Path> circuitFile) {
        return component -> withAbsoluteLink(component, circuitFile);
    }

    private static Component withAbsoluteLink(Component component, Optional<Path> circuitFile) {
        Optional<Path> file = isMemory(component) ? linkedFile(component, circuitFile) : Optional.empty();
        if (file.isEmpty()) {
            return component;
        }
        String absolute = storedLinkPath(file.get(), Optional.empty());
        return absolute.equals(linkOf(component)) ? component : withLink(component, absolute);
    }

    /** What {@link CircuitFormat} writes for each component, inside definitions too: links relative to the circuit. */
    public static UnaryOperator<Component> relativeLinks(Optional<Path> circuitFile) {
        return component -> {
            Optional<Path> file = isMemory(component) ? linkedFile(component, Optional.empty()) : Optional.empty();
            return file.map(path -> withLink(component, storedLinkPath(path, circuitFile))).orElse(component);
        };
    }

    public static String linkOf(Component component) {
        return String.valueOf(component.parameters().getOrDefault(MemoryTypes.LINK, ""));
    }

    public static boolean isMemory(Component component) {
        return MemoryTypes.carriesContents(component.typeId());
    }

    private static Component withLink(Component component, String link) {
        Map<String, Object> parameters = new HashMap<>(component.parameters());
        parameters.put(MemoryTypes.LINK, link);
        return component.withParameters(parameters);
    }

    private static String slashes(Path path) {
        return path.toString().replace('\\', '/');
    }

    /** Just the name of the file a stored link points at («rom.hex»): what the AI is shown instead of a user's path. */
    public static String fileName(String stored) {
        String normalized = stored.replace('\\', '/');
        return normalized.substring(normalized.lastIndexOf('/') + 1);
    }
}
