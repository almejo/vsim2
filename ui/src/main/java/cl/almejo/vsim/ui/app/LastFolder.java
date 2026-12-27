package cl.almejo.vsim.ui.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The folder the file choosers of one kind of file start in, remembered between sessions. A folder that is no longer
 * there is skipped; with none left, the choosers start in the user's Documents folder.
 */
public final class LastFolder {

    private final AppPreferences preferences;
    private final FileKind kind;

    public LastFolder(AppPreferences preferences, FileKind kind) {
        this.preferences = preferences;
        this.kind = kind;
    }

    /** The folder of the circuit's file (empty when it was never saved), else the last used one. */
    public Path circuitFirst(Optional<Path> circuitFile) {
        return firstThere(folderOf(circuitFile), preferences.lastFolder(kind));
    }

    /** The last used folder, else the one of the circuit's file: for files that often live apart from the circuit. */
    public Path rememberedFirst(Optional<Path> circuitFile) {
        return firstThere(preferences.lastFolder(kind), folderOf(circuitFile));
    }

    /** The next chooser starts where {@code file} is. */
    public void remember(Path file) {
        folderOf(Optional.of(file)).ifPresent(folder -> preferences.setLastFolder(kind, folder));
    }

    private static Optional<Path> folderOf(Optional<Path> file) {
        return file.map(Path::toAbsolutePath).map(Path::getParent);
    }

    private static Path firstThere(Optional<Path> first, Optional<Path> second) {
        return Stream.of(first, second).flatMap(Optional::stream).filter(Files::isDirectory).findFirst()
                .orElseGet(UserFolders::documents);
    }
}
