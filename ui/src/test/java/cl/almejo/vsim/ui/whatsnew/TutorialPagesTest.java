package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/** The five pages of the tutorial and the bundle keys they and the window use. */
class TutorialPagesTest {

    @Test
    void thereAreFivePagesInOrderWithTheTargetsOfTheSpec() {
        assertThat(TutorialPages.ALL).extracting(TutorialPage::titleKey).containsExactly("tutorial.page1.title",
                "tutorial.page2.title", "tutorial.page3.title", "tutorial.page4.title", "tutorial.page5.title");
        assertThat(TutorialPages.of(3)).isSameAs(TutorialPages.ALL.get(2));
        assertThat(TutorialPages.ALL).extracting(TutorialPage::targetId).containsExactly(NewsTargets.PALETTE,
                NewsTargets.CANVAS, NewsTargets.TOOLBAR_SIMULATION, "menu.logic", "menu.file");
    }

    @Test
    void thePagesTryAnEmptyCircuitThenTheTwoScenes() {
        assertThat(TutorialPages.ALL).extracting(TutorialPage::scene).containsExactly(Optional.empty(),
                Optional.of("step-2.vsim"), Optional.of("step-3.vsim"), Optional.of("step-3.vsim"),
                Optional.of("step-3.vsim"));
    }

    @Test
    void onlyThePageOfTheTruthTableOpensAnActionByItsShortcutId() {
        assertThat(TutorialPages.ALL).extracting(TutorialPage::thenOpens).containsExactly(Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.of("simulation.truthTable"), Optional.empty());
        TutorialPages.ALL.forEach(page -> page.thenOpens().ifPresent(id ->
                assertThat(cl.almejo.vsim.ui.shortcuts.ShortcutCatalog.find(id)).as(id).isPresent()));
    }

    @Test
    void eachPageSaysWhyItsTargetCannotBeShownWithItsOwnReasonInBothBundles() {
        assertThat(TutorialPages.ALL).extracting(TutorialPage::hiddenReasonKey).containsExactly(
                "tutorial.where.palette", "tutorial.where.missing", "tutorial.where.toolbar", "tutorial.where.missing",
                "tutorial.where.missing");
        for (Locale locale : new Locale[] {Messages.SPANISH, Locale.ENGLISH}) {
            TutorialPages.ALL.forEach(page -> assertThat(Messages.bundle(locale).getString(page.hiddenReasonKey()))
                    .isNotBlank());
        }
    }

    @Test
    void theKeepLearningPageNamesTheCommandPaletteByItsAction() {
        for (Locale locale : new Locale[] {Messages.SPANISH, Locale.ENGLISH}) {
            assertThat(Messages.bundle(locale).getString("tutorial.page5.text")).as(locale.toString())
                    .contains("{help.findAction}");
        }
    }

    @Test
    void everyKeyInTheTutorialsTextsIsAFixedKeyOrAnActionOfTheShortcutCatalog() {
        List<String> keys = new ArrayList<>();
        TutorialPages.ALL.forEach(page -> keys.addAll(List.of(page.titleKey(), page.textKey())));
        keys.add("tutorial.welcome.text");
        for (Locale locale : new Locale[] {Messages.SPANISH, Locale.ENGLISH}) {
            for (String key : keys) {
                String text = Messages.bundle(locale).getString(key);
                assertThat(text).as(locale + " " + key).isNotBlank();
                NewsText.parse(text).stream().filter(NewsText.Key.class::isInstance).map(NewsText.Key.class::cast)
                        .forEach(shown -> assertThat(NewsText.isKnown(shown.name()))
                                .as(locale + " " + key + " {" + shown.name() + "}").isTrue());
            }
        }
    }

    @Test
    void bothBundlesHaveTheSameTutorialKeys() throws IOException {
        assertThat(tutorialKeys("es")).isNotEmpty().isEqualTo(tutorialKeys("en"));
    }

    private static Set<String> tutorialKeys(String language) throws IOException {
        Properties properties = new Properties();
        try (InputStream stream = TutorialPagesTest.class
                .getResourceAsStream("/i18n/messages_" + language + ".properties")) {
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        Set<String> keys = new TreeSet<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("tutorial.")) {
                keys.add(key);
            }
        }
        return keys;
    }
}
