package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.theme.ErrorTextLabel;
import net.miginfocom.swing.MigLayout;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.ComponentListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class StatusBar extends JPanel {

    private static final String CLICK_TOOLTIP = "tooltip.shortCircuits";
    /** Above MigLayout's default 100: these columns shrink before the others. */
    private static final int YIELDING_PRIORITY = 200;
    /** Text that may be cut short (the full text is in its tooltip). */
    private static final String YIELDING_CONSTRAINTS = "wmin 0";
    private static final String ACTIVITY_CONSTRAINTS = "hidemode 3, wmin 0";
    private static final String INDICATOR_CONSTRAINTS = "";
    /** Between simulation indicators, and from each one's separator to the indicator, in MigLayout units. */
    private static final String SIMULATION_INDICATOR_GAP = "6";

    private final JLabel simulation = new JLabel();
    private final JLabel time = new JLabel();
    private final JLabel achievedSpeed = new JLabel();
    private final JLabel selection = new JLabel();
    private final JLabel hint = new JLabel();
    private final JLabel notice = new JLabel();
    private final JButton noticeAction = new JButton();
    /** What the keys do during the gesture under way; after the notice, before the problems. */
    private final JLabel gesture = new JLabel();
    private Runnable noticeActionRun = () -> { };
    private final JLabel shortCircuits = new ErrorTextLabel();
    private final JLabel failure = new ErrorTextLabel();
    /** «Simulación detenida en t = …: …»: why a part paused the simulation, while it stays paused. */
    private final JLabel pauseNotice = new JLabel();
    /** What stays true of the place shown while it is shown («Sin valores» in a component tab). */
    private final JLabel placeHint = new JLabel();
    /**
     * A lasting state of the document said until the user dismisses it (it cannot be saved): neither time nor a later
     * notice takes it away. Shown as an activity, so it never pushes the problems or the indicators out.
     */
    private final Map<Object, LastingNotice> lastingNotices = new LinkedHashMap<>();
    private boolean clickable;
    /** The key of «Siguiente problema» now ({@code ""} for none): the tooltip says it, whatever it is bound to. */
    private Supplier<String> clickKey = () -> "";
    private boolean running;
    /** The time of the last snapshot shown. */
    private long snapshotTime;
    /** The {@link PauseNotice#sequence()} of the last pause the simulation ran on from; it is not said again. */
    private long pauseNoticeOver;
    private boolean runStateClickable;
    /** While an important notice is shown ({@link #showImportantNotice}): the selection and the hint step aside. */
    private boolean importantNoticeShown;
    /** The notice given while an important one was shown, shown when that one ends. */
    private Optional<Runnable> waitingNotice = Optional.empty();
    private final Timer noticeTimer;
    /** What extensions show while something happens (the AI's task strip), after the problems. */
    private final List<JComponent> activities = new ArrayList<>();
    /** What extensions always show (the AI's state), in the stable zone at the right end. */
    private final List<JComponent> indicators = new ArrayList<>();
    /**
     * What extensions show of the simulation's state (history meter, step text), right after the time and the speed.
     */
    private final JPanel simulationIndicators = new JPanel(
            new MigLayout("insets 0, gap " + SIMULATION_INDICATOR_GAP, "", "[grow, center]"));
    /** The zoom control, at the very end (after the indicators); null until the window gives it. */
    private ZoomControl zoomControl;

    public StatusBar() {
        this(StatusBar::swingNoticeTimer);
    }

    /** {@code noticeTimerFactory} builds the one-shot timer that hides a notice; tests pass a fake. */
    public StatusBar(Function<Runnable, Timer> noticeTimerFactory) {
        // Columns, one per component before the push: state, time, speed, the simulation's indicators (the history
        // meter), selection, hint (yields), notice (yields), the notice's button (hidemode 2: size 0 but its cell
        // stays), the gesture phrase (yields).
        // Zones by priority (B01): when the bar is short the gesture help and the notice give way first (their whole
        // text stays in the tooltip), then an activity and the zoom slider; the state, the problems, the indicators
        // and the zoom percentage keep their width.
        super(new MigLayout("insets 2 8 2 8", "[][][][][][shrinkprio " + YIELDING_PRIORITY + "][shrinkprio "
                + YIELDING_PRIORITY + "][][shrinkprio " + YIELDING_PRIORITY + "]push[][]"));
        noticeTimer = noticeTimerFactory.apply(this::hideNotice);
        add(simulation);
        time.setToolTipText(Messages.text("status.timeTip"));
        add(time);
        achievedSpeed.setToolTipText(Messages.text("status.speedTip"));
        add(achievedSpeed);
        simulationIndicators.setOpaque(false);
        simulationIndicators.setVisible(false);
        // hidemode 2 (size 0, cell kept) as for the notice's button: the columns after it keep their priorities
        add(simulationIndicators, "hidemode 2, growy");
        add(selection);
        add(hint, YIELDING_CONSTRAINTS);
        add(notice, YIELDING_CONSTRAINTS);
        noticeAction.putClientProperty("JButton.buttonType", "borderless");
        noticeAction.addActionListener(event -> noticeActionRun.run());
        // hidemode 2 (size 0, cell kept), not 3: a hidden button must not shift the columns the priorities name
        add(noticeAction, "hidemode 2");
        add(gesture, YIELDING_CONSTRAINTS);
        add(shortCircuits);
        add(failure);
        add(pauseNotice);
        add(placeHint, YIELDING_CONSTRAINTS);
        achievedSpeed.setVisible(false);
        selection.setVisible(false);
        hint.setVisible(false);
        notice.setVisible(false);
        noticeAction.setVisible(false);
        gesture.setVisible(false);
        shortCircuits.setVisible(false);
        failure.setVisible(false);
        pauseNotice.setVisible(false);
        placeHint.setVisible(false);
    }

    /** One lasting notice: its text, its button and the strip that holds both while it is shown as an activity. */
    private final class LastingNotice {
        private final Object owner;
        private final JLabel label = new ErrorTextLabel();
        private final JButton dismiss = new JButton();
        private final JPanel strip = new JPanel(new MigLayout("insets 0", "[shrinkprio " + YIELDING_PRIORITY + "][]"));
        private Runnable dismissed = () -> { };
        private Runnable removeStrip = () -> { };

        private LastingNotice(Object owner) {
            this.owner = owner;
            strip.setOpaque(false);
            strip.add(label, YIELDING_CONSTRAINTS);
            dismiss.putClientProperty("JButton.buttonType", "borderless");
            dismiss.addActionListener(event -> {
                Runnable toRun = dismissed;
                hideLastingNotice(this.owner);
                toRun.run();
            });
            strip.add(dismiss);
        }
    }

    /** How the simulation moves, as the bar's run state says it. */
    public enum RunState {
        PAUSED("status.paused"), RUNNING("status.running"), RUNNING_BACKWARD("status.playingBackward");

        private final String textKey;

        RunState(String textKey) {
            this.textKey = textKey;
        }
    }

    /** {@link #showSnapshot(SimulationSnapshot, RunState)} of a simulation paused or running forward. */
    public void showSnapshot(SimulationSnapshot snapshot) {
        showSnapshot(snapshot, snapshot.running() ? RunState.RUNNING : RunState.PAUSED);
    }

    /** Shows the time, the failure and the run state {@code state} of the simulation at {@code snapshot}. */
    public void showSnapshot(SimulationSnapshot snapshot, RunState state) {
        running = state != RunState.PAUSED;
        snapshotTime = snapshot.time();
        simulation.setText(Messages.text(state.textKey));
        if (runStateClickable) {
            simulation.setToolTipText(runStateTip());
        }
        time.setText(Messages.format("status.time", snapshot.time()));
        if (!running) {
            achievedSpeed.setVisible(false);
        }
        failure.setText(snapshot.failure().map(reason -> Messages.format("status.failure", reason)).orElse(""));
        failure.setVisible(snapshot.failure().isPresent());
    }

    /**
     * Says why a part paused the simulation ({@code latest}, read after the snapshot shown last): while it stays
     * paused, «Simulación detenida en t = 120: «consola» recibió «=120»». Once a snapshot shows the simulation past
     * that time, running or stepped, the pause is over and is not said again, not even when the user pauses later; a
     * newer pause is.
     */
    public void showPauseNotice(Optional<PauseNotice> latest) {
        if (latest.isEmpty()) {
            pauseNotice.setVisible(false);
            return;
        }
        PauseNotice notice = latest.get();
        if (snapshotTime > notice.time()) {
            pauseNoticeOver = Math.max(pauseNoticeOver, notice.sequence());
        }
        boolean shown = !running && notice.sequence() > pauseNoticeOver;
        if (shown) {
            String reason = Messages.format(notice.messageKey(), notice.arguments().toArray());
            pauseNotice.setText(Messages.format("status.pausedByPart", notice.time(), reason));
            pauseNotice.setToolTipText(pauseNotice.getText());
        }
        pauseNotice.setVisible(shown);
    }

    /**
     * The speed the running simulation achieves, in units per real millisecond; 0, or a pause, hides it. Infinite (at
     * «Máxima», whose time jumps from event to event: SIM-2) it says «Máxima» instead of a ×.
     */
    public void showSpeed(double unitsPerMillisecond) {
        showSpeed(unitsPerMillisecond, OptionalDouble.empty());
    }

    /** As {@link #showSpeed(double)}; while «Sonido continuo» holds {@code steadyShare} it says that instead. */
    public void showSpeed(double unitsPerMillisecond, OptionalDouble steadyShare) {
        boolean shown = running && unitsPerMillisecond > 0;
        if (shown && steadyShare.isPresent()) {
            achievedSpeed.setText(Messages.format("speed.steadySound", steadyShare.getAsDouble()));
            achievedSpeed.setToolTipText(Messages.text("status.steadySoundTip"));
        } else if (shown && Double.isInfinite(unitsPerMillisecond)) {
            achievedSpeed.setText(Messages.text("status.speedMaximum"));
            achievedSpeed.setToolTipText(Messages.text("status.speedMaximumTip"));
        } else if (shown) {
            achievedSpeed.setToolTipText(Messages.text("status.speedTip"));
            Number rounded;
            if (unitsPerMillisecond >= 10) {
                rounded = Math.round(unitsPerMillisecond);
            } else {
                rounded = Math.round(unitsPerMillisecond * 10) / 10.0;
            }
            achievedSpeed.setText(Messages.format("status.speed", rounded));
        }
        achievedSpeed.setVisible(shown);
    }

    public void showShortCircuits(int count) {
        showProblems(count, 0);
    }

    /**
     * Shows "⚠ N cortocircuitos", "⚠ N anchos incompatibles" or both, hidden when there is neither. Fed by the Problems
     * controller, which ignores snapshots of an older netlist, so the counts match the Problems tab. Once clickable,
     * its tooltip is always the generic "next problem" one.
     */
    public void showProblems(int shortCircuitCount, int widthMismatchCount) {
        showProblems(shortCircuitCount, widthMismatchCount, 0);
    }

    /**
     * Like {@link #showProblems(int, int)}, then «N errores de túneles» (duplicate entradas, salidas without entrada)
     * after them, or on its own with the ⚠ when there is nothing else.
     */
    public void showProblems(int shortCircuitCount, int widthMismatchCount, int tunnelErrorCount) {
        String text = problemsText(shortCircuitCount, widthMismatchCount);
        if (tunnelErrorCount > 0) {
            text = text.isEmpty() ? Messages.format("status.tunnelErrors", tunnelErrorCount)
                    : text + " · " + Messages.format("status.moreTunnelErrors", tunnelErrorCount);
        }
        shortCircuits.setText(text);
        shortCircuits.setVisible(!text.isEmpty());
        if (clickable) {
            shortCircuits.setToolTipText(clickTooltip());
        }
    }

    private String clickTooltip() {
        String key = clickKey.get();
        String text = Messages.text(CLICK_TOOLTIP);
        return key.isEmpty() ? text : Messages.format("tooltip.withKey", text, key);
    }

    private static String problemsText(int shortCircuitCount, int widthMismatchCount) {
        String text;
        if (shortCircuitCount > 0 && widthMismatchCount > 0) {
            text = Messages.format("status.shortCircuitsAndWidthMismatches", shortCircuitCount, widthMismatchCount);
        } else if (shortCircuitCount > 0) {
            text = Messages.format("status.shortCircuits", shortCircuitCount);
        } else if (widthMismatchCount > 0) {
            text = Messages.format("status.widthMismatches", widthMismatchCount);
        } else {
            text = "";
        }
        return text;
    }

    /** Clicking the "⚠ N cortocircuitos" warning runs {@code action} (jump to the next problem). */
    public void onShortCircuitsClicked(Runnable action) {
        onShortCircuitsClicked(action, () -> "");
    }

    /**
     * As {@link #onShortCircuitsClicked(Runnable)}; the tooltip ends with {@code key} (read when the pointer enters).
     */
    public void onShortCircuitsClicked(Runnable action, Supplier<String> key) {
        clickKey = key;
        shortCircuits.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        clickable = true;
        shortCircuits.setToolTipText(clickTooltip());
        shortCircuits.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                shortCircuits.setToolTipText(clickTooltip());
            }
        });
        shortCircuits.addMouseListener(MouseClicks.onClick(action));
    }

    /**
     * Adds {@code activity} (a strip that comes and goes, like the AI's task) after the problems and before the
     * indicators. Returns what takes it back.
     */
    public Runnable addActivity(JComponent activity) {
        add(activity, ACTIVITY_CONSTRAINTS, indexAfterFailure() + activities.size());
        activities.add(activity);
        revalidate();
        return () -> removeStrip(activities, activity);
    }

    private void removeStrip(List<JComponent> strips, JComponent strip) {
        strips.remove(strip);
        remove(strip);
        revalidate();
        repaint();
    }

    /**
     * Adds {@code indicator} (always shown, like the AI's state) to the stable zone at the right end, after the
     * activities: it keeps its whole width however long a notice is. Returns what takes it back.
     */
    public Runnable addIndicator(JComponent indicator) {
        add(indicator, INDICATOR_CONSTRAINTS, indexAfterFailure() + activities.size() + indicators.size());
        indicators.add(indicator);
        revalidate();
        return () -> removeStrip(indicators, indicator);
    }

    /**
     * Adds {@code indicator} (a state of the simulation, like the history meter) to the left group, right after the
     * time and the achieved speed, behind a vertical separator that comes and goes with it: the indicator's own
     * visibility says whether both are shown. Returns what takes it back.
     */
    public Runnable addSimulationIndicator(JComponent indicator) {
        JPanel strip = new JPanel(new MigLayout("insets 0, gap " + SIMULATION_INDICATOR_GAP, "[][]", "[grow, fill]"));
        strip.setOpaque(false);
        strip.add(new JSeparator(SwingConstants.VERTICAL), "growy, wmin pref");
        strip.add(indicator, "aligny center");
        ComponentListener follower = ComponentEvents.onShownOrHidden(() -> followIndicator(strip, indicator));
        indicator.addComponentListener(follower);
        simulationIndicators.add(strip, "hidemode 3"); // as narrow as the indicator's own minimum
        followIndicator(strip, indicator);
        return () -> {
            indicator.removeComponentListener(follower);
            simulationIndicators.remove(strip);
            followIndicator(strip, indicator);
        };
    }

    /** The strip shows while its indicator does, and the group while one of its strips does. */
    private void followIndicator(JComponent strip, JComponent indicator) {
        strip.setVisible(indicator.isVisible());
        boolean anyShown = Stream.of(simulationIndicators.getComponents()).anyMatch(Component::isVisible);
        simulationIndicators.setVisible(anyShown);
        revalidate();
        repaint();
    }

    JLabel selectionLabel() {
        return selection;
    }

    private int indexAfterFailure() {
        return getComponentZOrder(pauseNotice) + 1;
    }

    JLabel shortCircuitsLabel() {
        return shortCircuits;
    }

    JLabel failureLabel() {
        return failure;
    }

    JLabel achievedSpeedLabel() {
        return achievedSpeed;
    }

    JLabel pauseNoticeLabel() {
        return pauseNotice;
    }

    JLabel noticeLabel() {
        return notice;
    }

    /**
     * Puts the window's zoom control at the very end of the bar, after the indicators (which an extension adds later
     * still go before it). Given once.
     */
    public void setZoomControl(ZoomControl control) {
        if (zoomControl != null) {
            throw new IllegalStateException("the status bar already has its zoom control");
        }
        zoomControl = Objects.requireNonNull(control, "control");
        add(control, "gapleft 8");
        revalidate();
    }

    /**
     * Clicking «▶ corriendo» runs {@code whenRunning} (pause) and «⏸ en pausa» runs {@code whenPaused} (start), as
     * the last shown snapshot says (M6.1-E); hand cursor and the tooltip «Clic: pausar» / «Clic: iniciar». Only the
     * primary button counts.
     */
    public void onRunStateClicked(Runnable whenRunning, Runnable whenPaused) {
        runStateClickable = true;
        simulation.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        simulation.setToolTipText(runStateTip());
        simulation.addMouseListener(MouseClicks.onLeftClick(() -> clickRunState(whenRunning, whenPaused)));
    }

    /** Runs what the run state asks for <em>now</em>: the state may have changed since the listener was added. */
    private void clickRunState(Runnable whenRunning, Runnable whenPaused) {
        (running ? whenRunning : whenPaused).run();
    }

    private String runStateTip() {
        return Messages.text(running ? "status.runningTip" : "status.pausedTip");
    }

    JLabel runStateLabel() {
        return simulation;
    }

    JLabel timeLabel() {
        return time;
    }

    /** Shows the active pane's zoom in the zoom control (nothing before the window gives one). */
    public void showZoom(double zoomFactor) {
        if (zoomControl != null) {
            zoomControl.showZoom(zoomFactor);
        }
    }

    public void showSelection(int count) {
        selection.setText(count == 0 ? "" : Messages.format("status.selected", count));
        selection.setVisible(count > 0 && !importantNoticeShown);
    }

    /**
     * Shows {@code phrase}, what the keys and the next click do while a gesture is under way («Moviendo: suelta para
     * dejarlas · Mayús: …»); an empty phrase hides it. It has its own label, so a hover hint never takes its place.
     */
    public void showGesture(String phrase) {
        gesture.setText(phrase);
        gesture.setToolTipText(phrase.isEmpty() ? null : phrase);
        gesture.setVisible(!phrase.isEmpty());
    }

    JLabel gestureLabel() {
        return gesture;
    }

    /**
     * Shows {@code text} while the pointer is over something that explains itself (a tunnel: «CLK: 1 entrada, 3
     * salidas»); an empty text hides it.
     */
    public void showHint(String text) {
        hint.setText(text);
        hint.setVisible(!text.isEmpty() && !importantNoticeShown);
    }

    /**
     * Shows {@code text} for as long as it holds of the place the window shows (a component tab with «Sin valores»
     * says where to choose an instance); an empty text hides it. Unlike a notice it does not go by itself.
     */
    public void showPlaceHint(String text) {
        placeHint.setText(text);
        placeHint.setToolTipText(text.isEmpty() ? null : text);
        placeHint.setVisible(!text.isEmpty());
    }

    /** How long a notice stays, in milliseconds. */
    public static final int NOTICE_MILLISECONDS = 4000;
    /** How long a notice with a button stays, so there is time to reach the button. */
    public static final int ACTION_NOTICE_MILLISECONDS = 10_000;

    private static Timer swingNoticeTimer(Runnable hide) {
        Timer timer = new Timer(NOTICE_MILLISECONDS, event -> hide.run());
        timer.setRepeats(false);
        return timer;
    }

    /** Shows {@code text} for four seconds; a new notice replaces the one on screen and restarts the time. */
    public void showNotice(String text) {
        if (waitsForTheImportantNotice(() -> showNotice(text))) {
            return;
        }
        showNotice(text, NOTICE_MILLISECONDS);
        noticeAction.setVisible(false);
        noticeActionRun = () -> { };
    }

    /**
     * Shows {@code text} like {@link #showNotice(String)}, but for its four seconds nothing takes its place: the
     * selection and the hover hint step aside (they come back after it), and a notice given meanwhile waits and shows
     * when it ends. For what the user must not miss, like a history of «volver atrás» cleared or its future discarded
     * (the click that discards it also selects the part, and the selection would push a plain notice out of a short
     * bar). A newer important notice replaces it.
     */
    public void showImportantNotice(String text) {
        importantNoticeShown = true;
        selection.setVisible(false);
        hint.setVisible(false);
        showNotice(text, NOTICE_MILLISECONDS);
        noticeAction.setVisible(false);
        noticeActionRun = () -> { };
        revalidate();
    }

    /**
     * Shows {@code text} with a button {@code actionText} after it that runs {@code action} (once clicked the
     * notice goes), for {@value #ACTION_NOTICE_MILLISECONDS} ms; a new notice replaces both.
     */
    public void showNotice(String text, String actionText, Runnable action) {
        showNotice(text, actionText, null, action);
    }

    /** {@link #showNotice(String, String, Runnable)} with {@code actionIcon} next to the button's text (or none). */
    public void showNotice(String text, String actionText, Icon actionIcon, Runnable action) {
        if (waitsForTheImportantNotice(() -> showNotice(text, actionText, actionIcon, action))) {
            return;
        }
        showNotice(text, ACTION_NOTICE_MILLISECONDS);
        noticeAction.setText(actionText);
        noticeAction.setIcon(actionIcon);
        noticeAction.setVisible(true);
        noticeActionRun = () -> {
            hideNotice();
            action.run();
        };
        revalidate();
    }

    /** Whether an important notice is on screen; {@code notice} then shows when it ends (the last one given). */
    private boolean waitsForTheImportantNotice(Runnable notice) {
        if (importantNoticeShown) {
            waitingNotice = Optional.of(notice);
        }
        return importantNoticeShown;
    }

    private void showNotice(String text, int milliseconds) {
        notice.setText(text);
        notice.setToolTipText(text); // whole, when a short bar cuts it
        notice.setVisible(true);
        noticeTimer.setInitialDelay(milliseconds);
        noticeTimer.restart();
    }

    private void hideNotice() {
        notice.setText("");
        notice.setToolTipText(null);
        notice.setVisible(false);
        noticeAction.setVisible(false);
        noticeActionRun = () -> { };
        if (importantNoticeShown) {
            endImportantNotice();
        }
    }

    /** The important notice's time is over: the selection and the hint come back, then the notice that waited. */
    private void endImportantNotice() {
        importantNoticeShown = false;
        selection.setVisible(!selection.getText().isEmpty());
        hint.setVisible(!hint.getText().isEmpty());
        Optional<Runnable> waiting = waitingNotice;
        waitingNotice = Optional.empty();
        waiting.ifPresent(Runnable::run);
        revalidate();
    }

    /**
     * Shows {@code text} as the lasting notice of {@code owner}, with a button {@code dismissText} that hides it and
     * runs {@code dismissed}, until it is clicked or {@link #hideLastingNotice(Object)} is called; showing it again
     * for the same owner replaces its text. Every owner has its own notice, side by side: one never hides or replaces
     * another's. For a state that lasts (a circuit that cannot be saved), which a notice of a few seconds would hide.
     */
    public void showLastingNotice(Object owner, String text, String dismissText, Runnable dismissed) {
        LastingNotice notice = lastingNotices.computeIfAbsent(owner, LastingNotice::new);
        notice.label.setText(text);
        notice.label.setToolTipText(text); // whole, when a short bar cuts it
        notice.dismiss.setText(dismissText);
        notice.dismissed = dismissed;
        if (notice.strip.getParent() != this) {
            notice.removeStrip = addActivity(notice.strip);
        }
    }

    /**
     * Takes the lasting notice of {@code owner} away (its state is over) without running its button; nothing when none.
     */
    public void hideLastingNotice(Object owner) {
        LastingNotice notice = lastingNotices.remove(owner);
        if (notice != null) {
            notice.dismissed = () -> { };
            notice.removeStrip.run();
            notice.removeStrip = () -> { };
        }
    }

    /** The button that dismisses the lasting notice of {@code owner} (a detached one when it has none). */
    public JButton lastingNoticeDismiss(Object owner) {
        LastingNotice notice = lastingNotices.get(owner);
        return notice == null ? new JButton() : notice.dismiss;
    }

    /** The button of a notice shown with one (hidden otherwise). */
    public JButton noticeAction() {
        return noticeAction;
    }

    /** Stops the notice timer; the bar goes away with its window. */
    public void dispose() {
        noticeTimer.stop();
    }

    /**
     * Visible texts joined with " · " (what the user reads, left to right), the zoom percentage last («125 %»); the
     * lasting notice is the only activity said.
     */
    public String text() {
        Stream<JLabel> lasting = lastingNotices.values().stream().filter(notice -> notice.strip.getParent() == this)
                .map(notice -> notice.label);
        Stream<String> labels = Stream.of(Stream.of(simulation, time, achievedSpeed, selection, hint, notice, gesture,
                        shortCircuits, failure, pauseNotice), lasting, Stream.of(placeHint))
                .flatMap(Function.identity())
                .filter(JLabel::isVisible)
                .map(JLabel::getText);
        Stream<String> zoom = zoomControl != null && zoomControl.isVisible() ? Stream.of(zoomControl.text())
                : Stream.empty();
        return Stream.concat(labels, zoom)
                .filter(text -> !text.isEmpty())
                .collect(Collectors.joining(" · "));
    }
}
