package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.app.AppPreferences;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What one window may show when VSim starts: this release's bubbles, once per version, or else the tip of the day, at
 * most once a day and never on a first launch.
 */
class StartupNoticesTest {

    private final AppPreferences preferences = AppPreferences.inMemory();

    /** The bubbles alone: «Mostrar al iniciar» of the tip is off. */
    private StartupNotices notices(String running, boolean hasNews) {
        return bubblesOnly(running, hasNews, StartupNotices.NewsRule.ONCE_PER_VERSION);
    }

    private StartupNotices bubblesOnly(String running, boolean hasNews, StartupNotices.NewsRule rule) {
        preferences.setShowTipAtStart(false);
        return started(new StartupNotices(preferences, running, version -> hasNews, rule,
                StartupNotices.TipRule.ONCE_PER_DAY, () -> LocalDate.of(2026, 11, 10)));
    }

    /** What the application does right after making the notices of a run. */
    private static StartupNotices started(StartupNotices notices) {
        notices.markTutorialOwedOnAFirstLaunch();
        return notices;
    }

    @Test
    void makingTheNoticesWritesNothingTheStartMarksTheTutorialOwed() {
        StartupNotices notices = new StartupNotices(preferences, "0.8", version -> true,
                StartupNotices.NewsRule.ONCE_PER_VERSION, StartupNotices.TipRule.ONCE_PER_DAY, () -> today);
        assertThat(preferences.isTutorialDueStored()).isFalse();

        notices.markTutorialOwedOnAFirstLaunch();

        assertThat(preferences.tutorialDue()).isTrue();
    }

    @Test
    void theDevelopmentSwitchShowsThemOnEveryLaunchButOnlyInTheFirstWindow() {
        preferences.setNewsShownVersion("0.8");
        StartupNotices always = bubblesOnly("0.8", true, StartupNotices.NewsRule.EVERY_LAUNCH);

        assertThat(always.claimForWindow()).contains(StartupNotices.Notice.NEWS_BUBBLES);
        assertThat(always.claimForWindow()).isEmpty();
    }

    @Test
    void theDevelopmentSwitchIsOffUnlessItsPropertySaysTrue() {
        assertThat(StartupNotices.NewsRule.of(null)).isEqualTo(StartupNotices.NewsRule.ONCE_PER_VERSION);
        assertThat(StartupNotices.NewsRule.of("false")).isEqualTo(StartupNotices.NewsRule.ONCE_PER_VERSION);
        assertThat(StartupNotices.NewsRule.of("true")).isEqualTo(StartupNotices.NewsRule.EVERY_LAUNCH);
    }

    @Test
    void aFirstInstallShowsTheTutorialOnceAndThenStoresTheVersion() {
        StartupNotices first = notices("0.8", true);
        assertThat(first.isFirstLaunch()).isTrue();
        assertThat(first.claimForWindow()).contains(StartupNotices.Notice.TUTORIAL); // it wins over the bubbles
        assertThat(preferences.tutorialDue()).isTrue();

        first.shown(StartupNotices.Notice.TUTORIAL);

        // the welcome was only shown: it is still owed until «Empezar» or «No volver a mostrar»
        assertThat(preferences.tutorialDue()).isTrue();
        assertThat(preferences.newsShownVersion()).contains("0.8"); // that version's bubbles never come to a new user
        StartupNotices next = notices("0.8", true);
        assertThat(next.isFirstLaunch()).isFalse();
        assertThat(next.claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);
        next.shown(StartupNotices.Notice.TUTORIAL);
        next.tutorialSeen(); // «Empezar» or «No volver a mostrar»

        assertThat(preferences.tutorialDue()).isFalse();
        assertThat(notices("0.8", true).claimForWindow()).isEmpty();
    }

    @Test
    void aNewUserWhoStartsTheTutorialFromTheMenuBeforeTheStartsTurnGetsNothingElseThatRun() {
        StartupNotices first = notices("0.8", true);

        first.tutorialSeen(); // Ayuda ▸ «Primeros pasos» before the window settled

        assertThat(first.claimForWindow()).as("no welcome, and no bubbles over the tutorial").isEmpty();
        assertThat(preferences.newsShownVersion()).contains("0.8");
    }

    @Test
    void laterBringsTheWelcomeBackAtEveryLaunchWithNoLimitAndTheTipStaysAway() {
        for (int launch = 0; launch < 4; launch++) {
            StartupNotices notices = withTip(true);
            assertThat(notices.claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);
            notices.shown(StartupNotices.Notice.TUTORIAL); // shown, then «Más tarde» or the close box: nothing else
            assertThat(preferences.tutorialDue()).isTrue();
        }
    }

    @Test
    void startingOrNeverAgainStopsTheWelcomeForGood() {
        StartupNotices first = notices("0.8", true);
        first.claimForWindow();
        first.shown(StartupNotices.Notice.TUTORIAL);

        first.tutorialSeen();

        assertThat(preferences.tutorialDue()).isFalse();
        assertThat(notices("0.8", true).claimForWindow()).isEmpty();
    }

    @Test
    void aBuildWithoutAReadableVersionShowsTheTutorialOnlyOnce() {
        StartupNotices first = notices("desarrollo", true);
        assertThat(first.claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);

        first.shown(StartupNotices.Notice.TUTORIAL);
        first.tutorialSeen();

        // no version could be stored, so every start looks like a first launch: the tutorial is still not owed again
        assertThat(notices("desarrollo", true).claimForWindow()).isEmpty();
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void theFirstLaunchStaysTheFirstForTheWholeRunAfterTheTutorialWasShown() {
        StartupNotices first = notices("0.8", true);
        first.claimForWindow();
        first.shown(StartupNotices.Notice.TUTORIAL);

        assertThat(first.isFirstLaunch()).isTrue(); // the tip of the day asks this: never on a first launch
    }

    @Test
    void theTutorialCountsAsTheDaysTipToo() {
        StartupNotices first = withTip(false);
        first.claimForWindow();
        first.shown(StartupNotices.Notice.TUTORIAL);
        first.tutorialSeen();

        assertThat(preferences.tipShownDay()).contains(today);
        assertThat(withTip(false).claimForWindow()).isEmpty();
    }

    @Test
    void theTutorialIgnoresMostrarAlIniciarOfTheTip() {
        preferences.setShowTipAtStart(false);

        assertThat(withTip(false).claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);
    }

    @Test
    void aFirstLaunchThatOpenedFilesShowsNothingAndTheTutorialComesAtTheNextStart() {
        StartupHold hold = new StartupHold();
        hold.openedFiles();
        StartupNotices first = withHold(true, hold);

        assertThat(first.claimForWindow()).isEmpty();
        assertThat(preferences.tutorialDue()).isTrue();
        assertThat(preferences.newsShownVersion()).contains("0.8"); // so its bubbles never come to this new user

        StartupNotices next = notices("0.8", true);
        assertThat(next.isFirstLaunch()).isFalse();
        assertThat(next.claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);
    }

    @Test
    void aFirstLaunchClosedBeforeTheTutorialShowedGetsItAgain() {
        assertThat(notices("0.8", true).claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);

        assertThat(notices("0.8", true).claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);
    }

    @Test
    void anUpgradeFromTheLastReleaseGetsItsBubblesAndNeverTheTutorial() {
        preferences.setNewsShownVersion("0.9");
        StartupNotices upgraded = notices("0.10", true);

        assertThat(upgraded.claimForWindow()).contains(StartupNotices.Notice.NEWS_BUBBLES);
        assertThat(preferences.tutorialDue()).isFalse();
        upgraded.shown(StartupNotices.Notice.NEWS_BUBBLES);
        assertThat(notices("0.10", true).claimForWindow()).isEmpty();
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void theTutorialOnlyGoesToTheFirstWindow() {
        StartupNotices first = notices("0.8", true);
        Object window = new Object();

        assertThat(first.claimForWindow(window)).contains(StartupNotices.Notice.TUTORIAL);
        assertThat(first.claimForWindow(window)).contains(StartupNotices.Notice.TUTORIAL);
        assertThat(first.claimForWindow(new Object())).isEmpty();
    }

    @Test
    void theBubblesDevelopmentSwitchStillWinsOnceTheTutorialIsDoneButNotOverIt() {
        StartupNotices first = bubblesOnly("0.8", true, StartupNotices.NewsRule.EVERY_LAUNCH);
        assertThat(first.claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);
        first.shown(StartupNotices.Notice.TUTORIAL);
        first.tutorialSeen();

        assertThat(bubblesOnly("0.8", true, StartupNotices.NewsRule.EVERY_LAUNCH).claimForWindow())
                .contains(StartupNotices.Notice.NEWS_BUBBLES);
    }

    @Test
    void aNewerVersionShowsItsBubblesOnce() {
        preferences.setNewsShownVersion("0.7");
        StartupNotices updated = notices("0.8", true);

        assertThat(updated.isFirstLaunch()).isFalse();
        assertThat(updated.claimForWindow()).contains(StartupNotices.Notice.NEWS_BUBBLES);
        updated.shown(StartupNotices.Notice.NEWS_BUBBLES);

        assertThat(notices("0.8", true).claimForWindow()).isEmpty();
    }

    @Test
    void theSameVersionNeverShowsThemAgain() {
        preferences.setNewsShownVersion("0.8");

        assertThat(notices("0.8", true).claimForWindow()).isEmpty();
    }

    @Test
    void anOlderVersionThanTheStoredOneShowsNothing() {
        preferences.setNewsShownVersion("0.9");

        assertThat(notices("0.8", true).claimForWindow()).isEmpty();
    }

    @Test
    void onlyTheFirstWindowGetsThem() {
        preferences.setNewsShownVersion("0.7");
        StartupNotices running = notices("0.8", true);

        assertThat(running.claimForWindow()).contains(StartupNotices.Notice.NEWS_BUBBLES);
        assertThat(running.claimForWindow()).isEmpty();
    }

    @Test
    void claimedButNeverShownTheyComeAgainAtTheNextStart() {
        preferences.setNewsShownVersion("0.7");
        assertThat(notices("0.8", true).claimForWindow()).isPresent(); // the AI kept working until VSim closed

        assertThat(notices("0.8", true).claimForWindow()).contains(StartupNotices.Notice.NEWS_BUBBLES);
    }

    @Test
    void aVersionWithoutNewsShowsNothingAndRemembersItWasSeen() {
        preferences.setNewsShownVersion("0.7");

        assertThat(notices("0.8", false).claimForWindow()).isEmpty();

        assertThat(preferences.newsShownVersion()).contains("0.8");
    }

    @Test
    void aBuildWithoutAVersionShowsNothingAndStoresNothing() {
        preferences.setNewsShownVersion("0.7");

        assertThat(notices("unknown", true).claimForWindow()).isEmpty();

        assertThat(preferences.newsShownVersion()).contains("0.7");
    }

    @Test
    void anUnreadableStoredVersionCountsAsAnOlderOne() {
        preferences.setNewsShownVersion("garbage");

        assertThat(notices("0.8", true).claimForWindow()).contains(StartupNotices.Notice.NEWS_BUBBLES);
    }

    // --- the tip of the day ---

    private LocalDate today = LocalDate.of(2026, 11, 10);

    private StartupNotices withTip(boolean hasNews, StartupNotices.TipRule tipRule) {
        return started(new StartupNotices(preferences, "0.8", version -> hasNews,
                StartupNotices.NewsRule.ONCE_PER_VERSION, tipRule, () -> today));
    }

    private StartupNotices withHold(boolean hasNews, StartupHold hold) {
        return started(new StartupNotices(preferences, "0.8", version -> hasNews,
                StartupNotices.NewsRule.ONCE_PER_VERSION, StartupNotices.TipRule.ONCE_PER_DAY, () -> today, hold));
    }

    private StartupNotices withTip(boolean hasNews) {
        return withTip(hasNews, StartupNotices.TipRule.ONCE_PER_DAY);
    }

    @Test
    void aLaterLaunchWithoutNewsShowsTheTip() {
        preferences.setNewsShownVersion("0.8");

        assertThat(withTip(true).claimForWindow()).contains(StartupNotices.Notice.TIP_OF_THE_DAY);
    }

    @Test
    void aFirstLaunchShowsTheTutorialNeverTheTip() {
        assertThat(withTip(false).claimForWindow()).contains(StartupNotices.Notice.TUTORIAL);
    }

    @Test
    void theBubblesWinOverTheTipOnTheSameStart() {
        preferences.setNewsShownVersion("0.7");

        assertThat(withTip(true).claimForWindow()).contains(StartupNotices.Notice.NEWS_BUBBLES);
    }

    @Test
    void theDayOfTheBubblesHasNoTipEvenAtALaterStart() {
        preferences.setNewsShownVersion("0.7");
        StartupNotices morning = withTip(true);
        assertThat(morning.claimForWindow()).contains(StartupNotices.Notice.NEWS_BUBBLES);
        morning.shown(StartupNotices.Notice.NEWS_BUBBLES);

        assertThat(withTip(true).claimForWindow()).isEmpty();
        today = today.plusDays(1);
        assertThat(withTip(true).claimForWindow()).contains(StartupNotices.Notice.TIP_OF_THE_DAY);
    }

    @Test
    void theTipShowsAtMostOnceACalendarDay() {
        preferences.setNewsShownVersion("0.8");
        StartupNotices morning = withTip(true);
        assertThat(morning.claimForWindow()).contains(StartupNotices.Notice.TIP_OF_THE_DAY);
        morning.shown(StartupNotices.Notice.TIP_OF_THE_DAY);

        assertThat(withTip(true).claimForWindow()).isEmpty();
        today = today.plusDays(1);
        assertThat(withTip(true).claimForWindow()).contains(StartupNotices.Notice.TIP_OF_THE_DAY);
    }

    @Test
    void aTipClaimedButNeverShownComesAgainTheSameDay() {
        preferences.setNewsShownVersion("0.8");
        assertThat(withTip(true).claimForWindow()).contains(StartupNotices.Notice.TIP_OF_THE_DAY);

        assertThat(withTip(true).claimForWindow()).contains(StartupNotices.Notice.TIP_OF_THE_DAY);
    }

    @Test
    void mostrarAlIniciarOffShowsNoTip() {
        preferences.setNewsShownVersion("0.8");
        preferences.setShowTipAtStart(false);

        assertThat(withTip(true).claimForWindow()).isEmpty();
    }

    @Test
    void theTipsDevelopmentSwitchShowsItAtEveryLaunchButTheTutorialAndTheBubblesStillWin() {
        assertThat(withTip(false, StartupNotices.TipRule.EVERY_LAUNCH).claimForWindow())
                .contains(StartupNotices.Notice.TUTORIAL);
        preferences.setNewsShownVersion("0.8");
        preferences.setTutorialDue(false);
        assertThat(withTip(false, StartupNotices.TipRule.EVERY_LAUNCH).claimForWindow())
                .contains(StartupNotices.Notice.TIP_OF_THE_DAY);
        StartupNotices shown = withTip(false, StartupNotices.TipRule.EVERY_LAUNCH);
        shown.claimForWindow();
        shown.shown(StartupNotices.Notice.TIP_OF_THE_DAY);
        assertThat(withTip(false, StartupNotices.TipRule.EVERY_LAUNCH).claimForWindow())
                .contains(StartupNotices.Notice.TIP_OF_THE_DAY);

        preferences.setNewsShownVersion("0.7");
        assertThat(withTip(true, StartupNotices.TipRule.EVERY_LAUNCH).claimForWindow())
                .contains(StartupNotices.Notice.NEWS_BUBBLES);
    }

    @Test
    void theTipsDevelopmentSwitchIsOffUnlessItsPropertySaysTrue() {
        assertThat(StartupNotices.TipRule.of(null)).isEqualTo(StartupNotices.TipRule.ONCE_PER_DAY);
        assertThat(StartupNotices.TipRule.of("false")).isEqualTo(StartupNotices.TipRule.ONCE_PER_DAY);
        assertThat(StartupNotices.TipRule.of("true")).isEqualTo(StartupNotices.TipRule.EVERY_LAUNCH);
    }

    @Test
    void theFirstWindowGetsTheSameAnswerEachTimeItAsksAndOtherWindowsNothing() {
        preferences.setNewsShownVersion("0.8");
        StartupNotices notices = withTip(true);
        Object first = new Object();

        assertThat(notices.claimForWindow(first)).contains(StartupNotices.Notice.TIP_OF_THE_DAY);
        assertThat(notices.claimForWindow(first)).contains(StartupNotices.Notice.TIP_OF_THE_DAY);
        assertThat(notices.claimForWindow(new Object())).isEmpty();
    }
}
