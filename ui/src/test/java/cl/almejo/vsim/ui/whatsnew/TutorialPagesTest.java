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
