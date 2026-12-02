package cl.almejo.vsim.core.io.verilog;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/** The program that runs Yosys, as the words of its command line (a Docker command has many). */
public record YosysCommand(List<String> words) {

    /** The programs {@link #findOnPath} looks for, in this order: the native one, then the pipx one. */
    private static final List<String> PROGRAMS = List.of("yosys", "yowasp-yosys");
    /** What a Windows program may be called besides its bare name. */
    private static final List<String> WINDOWS_SUFFIXES = List.of(".exe", ".cmd", ".bat");
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
            .contains("windows");

    public YosysCommand {
        words = List.copyOf(words);
    }

    /** Splits {@code text} on spaces; a part in single or double quotes stays one word, without its quotes. */
    public static YosysCommand parse(String text) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean inWord = false;
        char quote = 0;
        for (char character : text.toCharArray()) {
            if (quote != 0) {
                if (character == quote) {
                    quote = 0;
                } else {
                    word.append(character);
                }
            } else if (character == '"' || character == '\'') {
                quote = character;
                inWord = true;
            } else if (Character.isWhitespace(character)) {
                if (inWord) {
                    words.add(word.toString());
                    word.setLength(0);
                    inWord = false;
                }
            } else {
                word.append(character);
                inWord = true;
            }
        }
        if (inWord) {
            words.add(word.toString());
        }
        return new YosysCommand(words);
    }

    /** The first of {@code yosys}, {@code yowasp-yosys} that {@code which} finds. */
    public static Optional<YosysCommand> findOnPath(Function<String, Optional<Path>> which) {
        for (String program : PROGRAMS) {
            Optional<Path> found = which.apply(program);
            if (found.isPresent()) {
                return Optional.of(new YosysCommand(List.of(found.get().toString())));
            }
        }
        return Optional.empty();
    }

    /** Looks a program up in the {@code PATH} and in {@code ~/.local/bin} (where pipx puts it). */
    public static Function<String, Optional<Path>> systemPath() {
        List<Path> folders = new ArrayList<>();
        String path = System.getenv("PATH");
        if (path != null) {
            for (String folder : path.split(File.pathSeparator)) {
                try {
                    folders.add(Path.of(folder));
                } catch (InvalidPathException ignored) {
                    // a PATH entry that is not a path cannot hold the program
                }
            }
        }
        return systemPath(folders, Path.of(System.getProperty("user.home", "")));
    }

    /** Looks a program up in {@code folders}, then in {@code home/.local/bin}. */
    public static Function<String, Optional<Path>> systemPath(List<Path> folders, Path home) {
        List<Path> searched = new ArrayList<>(folders);
        searched.add(home.resolve(".local").resolve("bin"));
        return program -> searched.stream().map(folder -> executableIn(folder, program))
                .flatMap(Optional::stream).findFirst();
    }

    private static Optional<Path> executableIn(Path folder, String program) {
        List<String> names = new ArrayList<>(List.of(program));
        if (WINDOWS) {
            WINDOWS_SUFFIXES.forEach(suffix -> names.add(program + suffix));
        }
        return names.stream().map(folder::resolve)
                .filter(file -> Files.isRegularFile(file) && Files.isExecutable(file)).findFirst();
    }
}
