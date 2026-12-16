package cl.almejo.vsim.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Source rules that PMD cannot express, checked over the {@code src/main/java} trees of the four modules. The
 * rest of the automatic rules live in {@code config/pmd/vsim-rules.xml} (PMD) and the CPD task of the root build;
 * every rule of conventions.md with an automatic check names it. A new rule adds a test here that uses
 * {@link #mainSources()}.
 */
class SourceRulesTest {

    static final List<String> MODULES = List.of("core", "automation", "mcp", "ui");

    /** One Java source of a module's {@code src/main/java}: its path from the repository root and its text. */
    record JavaSource(String module, Path path, String text) {
    }

    /** The repository root: the closest ancestor of the working directory that holds the four modules. */
    static Path repositoryRoot() {
        Path start = Path.of("").toAbsolutePath();
        Path directory = start;
        while (directory != null) {
            if (hasAllModules(directory)) {
                return directory;
            }
            directory = directory.getParent();
        }
        throw new IllegalStateException("Repository root not found from " + start);
    }

    private static boolean hasAllModules(Path directory) {
        return MODULES.stream()
                .allMatch(module -> Files.isDirectory(directory.resolve(module).resolve("src/main/java")));
    }

    /** Every Java file of the four modules' {@code src/main/java}, in a stable order. */
    static List<JavaSource> mainSources() {
        return sourcesIn("src/main/java");
    }

    /** Every source of the tests and the test fixtures. */
    private static List<JavaSource> testSources() {
        return Stream.of("src/test/java", "src/testFixtures/java").flatMap(folder -> sourcesIn(folder).stream()).toList();
    }

    private static List<JavaSource> sourcesIn(String folder) {
        Path root = repositoryRoot();
        List<JavaSource> sources = new ArrayList<>();
        for (String module : MODULES) {
            Path start = root.resolve(module).resolve(folder);
            if (!Files.isDirectory(start)) {
                continue; // not every module has test fixtures
            }
            try (Stream<Path> paths = Files.walk(start)) {
                for (Path path : paths.filter(candidate -> candidate.toString().endsWith(".java")).sorted().toList()) {
                    sources.add(new JavaSource(module, root.relativize(path), Files.readString(path)));
                }
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
        return sources;
    }

    @Test
    void findsTheFourModulesSourceTrees() {
        List<JavaSource> sources = mainSources();

        for (String module : MODULES) {
            assertThat(sources).as("sources of " + module).anyMatch(source -> source.module().equals(module));
        }
        // Hundreds of files; a walk that silently found nothing would make every later rule pass.
        assertThat(sources.size()).isGreaterThan(300);
        assertThat(sources).allMatch(source -> source.text().contains("package "));
    }

    @Test
    void noJavadocDanglesOrPointsToItself() {
        List<String> problems = new ArrayList<>();
        for (JavaSource source : mainSources()) {
            for (String problem : JavadocRules.problems(source.text())) {
                problems.add(source.path() + " " + problem);
            }
        }

        assertThat(problems).as("conventions.md §5: a /** */ documents a declaration and never links to itself")
                .isEmpty();
    }

    /** An import of one name: the name as the source uses it. */
    private static final Pattern IMPORT = Pattern.compile("(?m)^import (?:static )?[\\w.]+\\.(\\w+);$");

    /** PMD's UnnecessaryImport looks at src/main only. */
    @Test
    void theTestsHaveNoUnusedImport() {
        List<JavaSource> sources = testSources();
        assertThat(sources.size()).isGreaterThan(300);

        List<String> problems = sources.stream()
                .flatMap(source -> unusedImports(source.text()).map(name -> source.path() + " never uses " + name))
                .toList();

        assertThat(problems).as("conventions.md: no dead code, no unused import").isEmpty();
    }

    private static Stream<String> unusedImports(String text) {
        String code = IMPORT.matcher(text).replaceAll("");
        return IMPORT.matcher(text).results().map(match -> match.group(1))
                .filter(name -> !Pattern.compile("\\b" + name + "\\b").matcher(code).find());
    }

    /** A class that is a {@code Behavior} (implements it, or extends a {@code ...Behavior} class). */
    private static final Pattern BEHAVIOR_CLASS = Pattern.compile(
            "(?m)^(?:public |abstract |sealed |final )*class \\w+[^{;]*(?:implements [^{]*\\bBehavior\\b|extends \\w*Behavior\\b)");

    /** A field declaration at class-member level (four spaces of indent), whatever its modifiers. */
    private static final Pattern FIELD = Pattern.compile(
            "(?m)^    (?! )(?:(?:private|protected|public|final|static|volatile) )*[\\w<>\\[\\],.? ]+ \\w+(?: = [^;]*)?;$");

    /** Whether the source declares an instance field that is not final. */
    private static boolean hasMutableField(String text) {
        return FIELD.matcher(text).results().map(match -> match.group())
                .anyMatch(line -> !line.matches(".*\\b(?:final|static|abstract|return)\\b.*"));
    }

    @Test
    void aBehaviorWithMutableFieldsSavesAndRestoresItsState() {
        List<String> problems = new ArrayList<>();
        for (JavaSource source : mainSources()) {
            if (!BEHAVIOR_CLASS.matcher(source.text()).find() || !hasMutableField(source.text())) {
                continue;
            }
            if (!source.text().contains("BehaviorState saveState()") || !source.text().contains("restoreState(")) {
                problems.add(source.path() + " keeps mutable fields but does not override saveState and restoreState");
            }
        }

        assertThat(problems).as("spec volver-atras §4.2: a behaviour with state saves it, or the history rewinds wrong")
                .isEmpty();
    }
}
