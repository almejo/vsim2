package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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
    void theKeepLearningPageAndTheAlreadyEmptyReasonAreInBothBundles() {
        assertThat(Messages.bundle(Messages.SPANISH).getString("tutorial.page5.title")).isEqualTo("Sigue aprendiendo");
        assertThat(Messages.bundle(Locale.ENGLISH).getString("tutorial.page5.title")).isEqualTo("Keep learning");
        assertThat(Messages.bundle(Messages.SPANISH).getString("tutorial.page5.text")).contains("{help.findAction}")
                .doesNotContain("{file.save}");
        assertThat(Messages.bundle(Locale.ENGLISH).getString("tutorial.page5.text")).contains("{help.findAction}")
                .doesNotContain("{file.save}");
        assertThat(Messages.bundle(Messages.SPANISH).getString("tutorial.try.alreadyEmpty"))
                .isEqualTo("Ya tienes un circuito vacío abierto: arrastra las piezas ahí.");
        assertThat(Messages.bundle(Locale.ENGLISH).getString("tutorial.try.alreadyEmpty"))
                .isEqualTo("You already have an empty circuit open: drag the parts there.");
    }

    @Test
    void everyKeyOfThePagesIsInBothBundles() {
        for (Locale locale : new Locale[] {Messages.SPANISH, Locale.ENGLISH}) {
            for (TutorialPage page : TutorialPages.ALL) {
                assertThat(Messages.bundle(locale).getString(page.titleKey())).isNotBlank();
                assertThat(Messages.bundle(locale).getString(page.textKey())).isNotBlank();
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
