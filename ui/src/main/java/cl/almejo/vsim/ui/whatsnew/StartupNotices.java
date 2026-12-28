package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.app.AppPreferences;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * What one window may show when VSim starts, for the whole application run: the «Primeros pasos» tutorial to a new
 * user or this release's «Qué hay de nuevo» bubbles or, when neither is due, the tip of the day. Never two on the
 * same start: the tutorial wins over the bubbles and the tip, the bubbles over the tip (the user, 2026-11-09); the tip
 * never shows on a first launch ({@link #isFirstLaunch}) and at most once a calendar day. A first launch makes the
 * tutorial due ({@link AppPreferences#tutorialDue}) until the user answers its welcome: «Empezar» or «No volver a
 * mostrar» ({@link #tutorialSeen()}); closing it («Más tarde», its close box or Esc) brings it back at every launch;
 * a start that opened files leaves it for the next one, and the bubbles of that version never come to the new user.
 */
final class StartupNotices {

    /** What a window may show at the start. */
    enum Notice { TUTORIAL, NEWS_BUBBLES, TIP_OF_THE_DAY }

    /** The development switch's system property: «true» shows the bubbles at every launch. */
    static final String ALWAYS_PROPERTY = "vsim.whatsNew.always";

    /** The tip's development switch: «true» shows the tip of the day at every launch. */
    static final String TIP_ALWAYS_PROPERTY = "vsim.tip.always";

    /**
     * When the bubbles come: once per version, or, with the development switch {@value #ALWAYS_PROPERTY} set to
     * «true» (Gradle's run task with -PvsimWhatsNewAlways), at every launch, to review them (the user, 2026-11-10:
     * «por ahora, deben abrir siempre para que las podamos ver y corregir»). The shipped jar never sets it.
     */
    enum NewsRule {
        ONCE_PER_VERSION, EVERY_LAUNCH;

        /** The rule {@code propertyValue} (the switch's system property, null when unset) asks for. */
        static NewsRule of(String propertyValue) {
            return Boolean.parseBoolean(propertyValue) ? EVERY_LAUNCH : ONCE_PER_VERSION;
        }

        /** The rule of this run, from the system property. */
        static NewsRule current() {
            return of(System.getProperty(ALWAYS_PROPERTY));
        }
    }

    /**
     * When the tip of the day comes by itself: at most once a calendar day and never on a first launch, or, with the
     * development switch {@value #TIP_ALWAYS_PROPERTY} set to «true» (Gradle's run task with -PvsimTipAlways), at
     * every launch, a first one included, to review the tips. «Mostrar al iniciar» off still keeps it away, and the
     * bubbles still win. The shipped jar never sets it.
     */
    enum TipRule {
        ONCE_PER_DAY, EVERY_LAUNCH;

        /** The rule {@code propertyValue} (the switch's system property, null when unset) asks for. */
        static TipRule of(String propertyValue) {
            return Boolean.parseBoolean(propertyValue) ? EVERY_LAUNCH : ONCE_PER_DAY;
        }

        /** The rule of this run, from the system property. */
        static TipRule current() {
            return of(System.getProperty(TIP_ALWAYS_PROPERTY));
        }
    }

    private final AppPreferences preferences;
    private final String runningVersion;
    private final Predicate<String> hasNews;
    private final NewsRule rule;
    private final TipRule tipRule;
    private final Supplier<LocalDate> today;
    private final boolean firstLaunch;
    /** {@link #tutorialSeen()} ran in this run. */
    private boolean tutorialSeenThisRun;
    private final StartupHold hold;
    /** The window that asked first, and what it got; null until a window asks. */
    private Object claimingWindow;
    private Optional<Notice> claimed = Optional.empty();

    /**
     * @param today the local calendar day now (a fixed one in tests)
     */
    StartupNotices(AppPreferences preferences, String runningVersion, Predicate<String> hasNews, NewsRule rule,
                   TipRule tipRule, Supplier<LocalDate> today) {
        this(preferences, runningVersion, hasNews, rule, tipRule, today, new StartupHold());
    }

    /**
     * @param hold what keeps the notices back until the start is done ({@link #whenStartIsFree})
     */
    StartupNotices(AppPreferences preferences, String runningVersion, Predicate<String> hasNews, NewsRule rule,
                   TipRule tipRule, Supplier<LocalDate> today, StartupHold hold) {
        this.hold = Objects.requireNonNull(hold, "hold");
        this.preferences = Objects.requireNonNull(preferences, "preferences");
        this.runningVersion = Objects.requireNonNull(runningVersion, "runningVersion");
        this.hasNews = Objects.requireNonNull(hasNews, "hasNews");
        this.rule = Objects.requireNonNull(rule, "rule");
        this.tipRule = Objects.requireNonNull(tipRule, "tipRule");
        this.today = Objects.requireNonNull(today, "today");
        this.firstLaunch = preferences.newsShownVersion().isEmpty();
    }

    /**
     * The start of the run, right after the notices are made: on a first launch the tutorial is owed from now on, also
     * when this run closes before it shows. Once decided it stays decided, also for a build whose version cannot be
     * stored (each of its starts looks like a first launch).
     */
    void markTutorialOwedOnAFirstLaunch() {
        if (firstLaunch && !preferences.isTutorialDueStored()) {
            preferences.setTutorialDue(true);
        }
    }

    /**
     * {@code action} (a window asking what it may show) runs now, or once the start's recovery question is answered,
     * its documents are open and the message of what did not open is closed, so a window that
     * closes meanwhile (the stand-in) never claims anything.
     */
    void whenStartIsFree(Runnable action) {
        hold.whenReleased(action);
    }

    /** Whether VSim had never run before this start (nothing stored yet when it began). */
    boolean isFirstLaunch() {
        return firstLaunch;
    }

    /** {@link #claimForWindow(Object)} for a window that asks only once. */
    Optional<Notice> claimForWindow() {
        return claimForWindow(new Object());
    }

    /**
     * What {@code window} may show: the first window that asks gets the bubbles when they are due, else the tip when
     * it is due, and gets the same answer every time it asks again (the bubbles and the tip ask separately); every
     * other window gets nothing. The bubbles are due when this version has news the user has not seen yet (a first
     * install too, the user 2026-11-10: «me gustaria en la primera instalacion»); an unreadable stored version counts
     * as an older one. When no bubbles are due the running version is stored at once, so the next start knows VSim
     * ran (the tip's «never on a first launch»); claimed bubbles and tips are stored only once shown, so if the window
     * closes first they come again at the next start.
     */
    Optional<Notice> claimForWindow(Object window) {
        Objects.requireNonNull(window, "window");
        if (claimingWindow != null) {
            return claimingWindow == window ? claimed : Optional.empty();
        }
        claimingWindow = window;
        claimed = decide();
        return claimed;
    }

    private Optional<Notice> decide() {
        Optional<ReleaseVersion> running = ReleaseVersion.parse(runningVersion);
        if (tutorialSeenThisRun) {
            // started from the menu before the start's turn: nothing else comes over it (a new user's bubbles neither)
            rememberRunningVersion(running);
            return Optional.empty();
        }
        if (preferences.tutorialDue()) {
            return decideForNewUser(running);
        }
        if (running.isPresent() && newsDue(running.get())) {
            return Optional.of(Notice.NEWS_BUBBLES);
        }
        rememberRunningVersion(running);
        return tipDue() ? Optional.of(Notice.TIP_OF_THE_DAY) : Optional.empty();
    }

    /**
     * A user who owes the tutorial: it comes unless this start opened files; either way this version's bubbles and
     * the tip stay away, and the running version is stored at once (so the next start is not a first launch).
     */
    private Optional<Notice> decideForNewUser(Optional<ReleaseVersion> running) {
        if (hold.startOpenedFiles()) {
            rememberRunningVersion(running);
            return Optional.empty();
        }
        return Optional.of(Notice.TUTORIAL);
    }

    private boolean newsDue(ReleaseVersion running) {
        return (rule == NewsRule.EVERY_LAUNCH || isNewerThanStored(running)) && hasNews.test(runningVersion);
    }

    /** «Mostrar al iniciar» on and, but with the development switch, not a first launch and not shown today. */
    private boolean tipDue() {
        if (!preferences.showTipAtStart()) {
            return false;
        }
        if (tipRule == TipRule.EVERY_LAUNCH) {
            return true;
        }
        return !firstLaunch && !preferences.tipShownDay().filter(today.get()::equals).isPresent();
    }

    /** True on a first install, with an unreadable stored version, or when the stored one is older. */
    private boolean isNewerThanStored(ReleaseVersion running) {
        return preferences.newsShownVersion().flatMap(ReleaseVersion::parse)
                .map(stored -> stored.compareTo(running) < 0).orElse(true);
    }

    /** Stores the running version as seen, unless the stored one is newer (an older VSim run after a newer one). */
    private void rememberRunningVersion(Optional<ReleaseVersion> running) {
        running.filter(this::isNewerThanStored).ifPresent(version -> preferences.setNewsShownVersion(runningVersion));
    }

    /**
     * {@code notice} was shown: after the tutorial's welcome this version's bubbles never come to its new user (it
     * stays owed until {@link #tutorialSeen()}); after the bubbles they never come again; after either, the tip not
     * again today.
     */
    void shown(Notice notice) {
        Objects.requireNonNull(notice, "notice");
        switch (notice) {
            // never with the tip the same day (mockup: the bubbles win; the tutorial wins over both)
            case TUTORIAL, NEWS_BUBBLES -> {
                rememberRunningVersion(ReleaseVersion.parse(runningVersion));
                preferences.setTipShownDay(today.get());
            }
            case TIP_OF_THE_DAY -> preferences.setTipShownDay(today.get());
        }
    }

    /**
     * The user started the tutorial (the welcome's «Empezar», Ayuda ▸ «Primeros pasos») or answered «No volver a
     * mostrar»: it is no longer owed, and a start that has not claimed yet shows nothing this run.
     */
    void tutorialSeen() {
        tutorialSeenThisRun = true;
        preferences.setTutorialDue(false);
    }
}
