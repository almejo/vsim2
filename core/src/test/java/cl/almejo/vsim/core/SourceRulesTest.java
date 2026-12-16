package cl.almejo.vsim.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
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
        return Stream.of("src/test/java", "src/testFixtures/java").flatMap(folder -> sourcesIn(folder).stream())
                .toList();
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
            "(?m)^(?:public |abstract |sealed |final )*class \\w+[^{;]*(?:implements [^{]*\\bBehavior\\b|extends "
            + "\\w*Behavior\\b)");

    /** A field declaration at class-member level (four spaces of indent), whatever its modifiers. */
    private static final Pattern FIELD = Pattern.compile(
            "(?m)^    (?! )(?:(?:private|protected|public|final|static|volatile) )*[\\w<>\\[\\],.? ]+ \\w+(?: = "
            + "[^;]*)?;$");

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

    /** The package where every key of the ui is declared (and its sub-packages). */
    private static final String SHORTCUTS_FOLDER = "ui/src/main/java/cl/almejo/vsim/ui/shortcuts/";

    /**
     * A call of {@code getKeyStroke} or {@code getAWTKeyStroke} (also split from its class by a line break) or a static
     * import of either; {@code getKeyStrokeForEvent} and {@code getAWTKeyStrokeForEvent} look an event up and are fine.
     */
    private static final Pattern KEY_STROKE_BUILDER = Pattern.compile(
            "\\bget(?:AWT)?KeyStroke\\s*\\(|(?m)^import static (?:javax\\.swing\\.KeyStroke|java\\.awt\\.AWTKeyStroke)"
                    + "\\.(?:get(?:AWT)?KeyStroke|\\*)\\s*;");

    /** A comment, a text block, a string or a character literal (so {@code '"'} does not open a string). */
    private static final Pattern COMMENT_OR_STRING = Pattern.compile(
            "/\\*.*?\\*/|//[^\\n]*|\"\"\"(?:\\\\.|.)*?\"\"\"|\"(?:[^\"\\\\\\n]|\\\\.)*\""
                    + "|'(?:[^'\\\\\\n]|\\\\[^\\n]+?)'", Pattern.DOTALL);

    /** Comments and string contents blanked, line breaks kept, so a match has its real line number. */
    private static String withoutCommentsOrStrings(String text) {
        Matcher matcher = COMMENT_OR_STRING.matcher(text);
        StringBuilder blanked = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(blanked, Matcher.quoteReplacement(
                    matcher.group().replaceAll("[^\\n]", " ")));
        }
        matcher.appendTail(blanked);
        return blanked.toString();
    }

    /** The lines of {@code text} (a ui source outside {@code ui.shortcuts}) that build a {@code KeyStroke} by hand. */
    static List<Integer> keyStrokeBuilderLines(String text) {
        String code = withoutCommentsOrStrings(text);
        List<Integer> lines = new ArrayList<>();
        Matcher matcher = KEY_STROKE_BUILDER.matcher(code);
        while (matcher.find()) {
            String before = code.substring(0, matcher.start());
            lines.add(1 + (int) before.chars().filter(character -> character == '\n').count());
        }
        return lines;
    }

    /**
     * conventions.md §7: every key of the ui is declared in {@code ui.shortcuts} ({@code StandardKeys},
     * {@code FixedKeys}, the catalog); nobody builds a {@code KeyStroke} anywhere else. There is no list of allowed
     * files. A {@code VK_} constant in a key listener is not checked: only the builders of a stroke are.
     */
    @Test
    void noKeyStrokeIsBuiltInTheUiOutsideTheShortcutsPackage() {
        List<String> problems = new ArrayList<>();
        for (JavaSource source : mainSources()) {
            String path = source.path().toString().replace('\\', '/');
            if (!source.module().equals("ui") || path.contains(SHORTCUTS_FOLDER)) {
                continue;
            }
            for (int line : keyStrokeBuilderLines(source.text())) {
                problems.add(path + ":" + line + " builds a KeyStroke; declare it in cl.almejo.vsim.ui.shortcuts");
            }
        }

        assertThat(problems).as("conventions.md §7: keys are declared only in ui.shortcuts").isEmpty();
    }

    @Test
    void theKeyStrokeRuleSeesACallSplitOverLinesAndAStaticImportButNotAnEventLookup() {
        String split = "class A {\n    Object key = KeyStroke\n            .getKeyStroke(KeyEvent.VK_A, 0);\n}\n";
        String imported = "import static javax.swing.KeyStroke.getKeyStroke;\nclass A {\n}\n";
        String wildcard = "import static javax.swing.KeyStroke.*;\nclass A {\n}\n";
        String fine = "class A {\n    // KeyStroke.getKeyStroke(1, 0)\n"
                + "    /** {@code KeyStroke.getKeyStroke(1, 0)} */\n"
                + "    Object key = KeyStroke.getKeyStrokeForEvent(event);\n"
                + "    String text = \"getKeyStroke(\";\n}\n";

        assertThat(keyStrokeBuilderLines(split)).containsExactly(3);
        assertThat(keyStrokeBuilderLines(imported)).containsExactly(1);
        assertThat(keyStrokeBuilderLines(wildcard)).containsExactly(1);
        assertThat(keyStrokeBuilderLines(fine)).isEmpty();
    }

    @Test
    void theKeyStrokeRuleSeesTheAwtBuilderAndNotItsEventLookup() {
        String call = "class A {\n    Object key = AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, 0);\n}\n";
        String imported = "import static java.awt.AWTKeyStroke.getAWTKeyStroke;\nclass A {\n}\n";
        String wildcard = "import static java.awt.AWTKeyStroke.*;\nclass A {\n}\n";
        String lookup = "class A {\n    Object key = AWTKeyStroke.getAWTKeyStrokeForEvent(event);\n}\n";

        assertThat(keyStrokeBuilderLines(call)).containsExactly(2);
        assertThat(keyStrokeBuilderLines(imported)).containsExactly(1);
        assertThat(keyStrokeBuilderLines(wildcard)).containsExactly(1);
        assertThat(keyStrokeBuilderLines(lookup)).isEmpty();
    }

    @Test
    void aQuoteCharacterLiteralDoesNotHideTheCodeAfterIt() {
        String code = "class A {\n    char quote = '\"';\n    Object key = KeyStroke.getKeyStroke(1, 0);\n"
                + "    char escaped = '\\'';\n    Object other = KeyStroke.getKeyStroke(2, 0);\n}\n";

        assertThat(keyStrokeBuilderLines(code)).containsExactly(3, 5);
    }

    @Test
    void aTextBlockIsBlankedAndTheCodeAfterItIsSeen() {
        String quotes = "\"\"\"";
        String code = "class A {\n    String text = " + quotes
                + "\n        KeyStroke.getKeyStroke(1, 0) \"quoted\"\n        " + quotes
                + ";\n    Object key = KeyStroke.getKeyStroke(2, 0);\n}\n";

        assertThat(keyStrokeBuilderLines(code)).containsExactly(5);
    }

    private static final int MAXIMUM_LINE_LENGTH = 120;

    /** Every Java source of the four modules' main, test and test fixture trees, in a stable order. */
    private static List<JavaSource> allSources() {
        return Stream.concat(mainSources().stream(), testSources().stream()).toList();
    }

    /** The lines of the text longer than 120 characters (characters, not bytes), as {@code line N has L characters}. */
    private static List<String> longLines(String text) {
        List<String> problems = new ArrayList<>();
        String[] lines = text.split("\\R", -1);
        for (int index = 0; index < lines.length; index++) {
            int length = lines[index].codePointCount(0, lines[index].length());
            if (length > MAXIMUM_LINE_LENGTH) {
                problems.add((index + 1) + " has " + length + " characters");
            }
        }
        return problems;
    }

    /** conventions.md §5: at most 120 characters a line, in main, tests and fixtures alike; no list of exceptions. */
    @Test
    void noLineHasMoreThan120Characters() {
        List<JavaSource> sources = allSources();
        assertThat(sources.size()).isGreaterThan(600);

        List<String> problems = new ArrayList<>();
        for (JavaSource source : sources) {
            for (String problem : longLines(source.text())) {
                problems.add(source.path().toString().replace('\\', '/') + ":" + problem);
            }
        }

        assertThat(problems).as("conventions.md §5: lines of at most 120 characters").isEmpty();
    }

    @Test
    void theLineLengthRuleCountsCharactersNotBytesAndNamesTheLine() {
        String exact = "x".repeat(MAXIMUM_LINE_LENGTH);
        String accents = "é".repeat(MAXIMUM_LINE_LENGTH);
        String over = "y".repeat(MAXIMUM_LINE_LENGTH + 1);

        assertThat(longLines(exact + "\n" + accents + "\r\n" + over + "\nshort\n"))
                .containsExactly("3 has 121 characters");
        assertThat(longLines(exact + "\n" + accents + "\n")).isEmpty();
    }
}
