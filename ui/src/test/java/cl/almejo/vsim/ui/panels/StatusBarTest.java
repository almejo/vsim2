package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.simulation.DriverRef;
import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.simulation.ShortCircuit;
import cl.almejo.vsim.core.simulation.SimulationLimitException;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import cl.almejo.vsim.ui.theme.ReadableColors;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JLabel;
import javax.swing.JSeparator;
import javax.swing.LookAndFeel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Cursor;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class StatusBarTest {

    private final StatusBar statusBar = new StatusBar();

    private static SimulationSnapshot snapshot(boolean running, int shorts, Optional<String> failure) {
        List<ShortCircuit> problems = java.util.stream.IntStream.range(0, shorts)
                .mapToObj(index -> new ShortCircuit("n" + index, List.of(new DriverRef("c1", 0, Value.ONE)), 0))
                .toList();
        return new SimulationSnapshot(1, 1, 1234, running, Map.of(), Map.of(), List.copyOf(problems), failure);
    }

    private static ZoomControl installZoomControl(StatusBar bar) {
        Action nothing = new AbstractAction("—") {
            @Override
            public void actionPerformed(ActionEvent event) {
            }
        };
        ZoomControl control = new ZoomControl(new ZoomControl.Target() {
            @Override public double zoom() { return 1.0; }
            @Override public void zoomAroundCenter(double zoom) { }
            @Override public void zoomTo(double zoom) { }
            @Override public void returnFocus() { }
        }, new ZoomControl.Actions(nothing, nothing, nothing, nothing, nothing));
        bar.setZoomControl(control);
        return control;
    }

    @Test
    void showsStateTimeAndZoom() {
        installZoomControl(statusBar);
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.showZoom(1.25);
        assertThat(statusBar.text()).isEqualTo("▶ corriendo · t = 1.234 · 125 %");
        statusBar.showSnapshot(snapshot(false, 0, Optional.empty()));
        assertThat(statusBar.text()).startsWith("⏸ en pausa");
    }

    @Test
    void showsTheAchievedSpeedOnlyWhileRunning() {
        statusBar.showZoom(1);
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.showSpeed(1250.4);
        assertThat(statusBar.text()).contains("t = 1.234 · ×1.250");
        statusBar.showSpeed(0.46);
        assertThat(statusBar.text()).contains("×0,5");
        statusBar.showSpeed(0);
        assertThat(statusBar.text()).doesNotContain("×");
        statusBar.showSpeed(7);
        statusBar.showSnapshot(snapshot(false, 0, Optional.empty()));
        assertThat(statusBar.text()).doesNotContain("×");
    }

    @Test
    void atMaximumTheSpeedSaysMaximumWithoutATimesSign() {
        statusBar.showZoom(1);
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));

        statusBar.showSpeed(Double.POSITIVE_INFINITY);

        assertThat(statusBar.text()).contains("t = 1.234 · Máxima").doesNotContain("×");
        assertThat(statusBar.achievedSpeedLabel().getToolTipText()).startsWith("Velocidad máxima: el tiempo salta");
        statusBar.showSpeed(7);
        assertThat(statusBar.text()).contains("×7").doesNotContain("Máxima");
        assertThat(statusBar.achievedSpeedLabel().getToolTipText()).isEqualTo(Messages.text("status.speedTip"));
    }

    @Test
    void anEngineLimitIsSaidInTheUsersWords() {
        statusBar.showSnapshot(at(5, false));
        statusBar.showPauseNotice(Optional.of(new PauseNotice("", SimulationLimitException.TOO_MANY_EVENTS,
                List.of(), 5, 1)));

        assertThat(statusBar.text()).contains("Simulación detenida en t = 5: Demasiados eventos en el mismo instante")
                .doesNotContain("IllegalStateException");
    }

    @Test
    void showsShortCircuitsOnlyWhenThereAreSome() {
        statusBar.showZoom(1);
        statusBar.showSnapshot(snapshot(true, 2, Optional.empty()));
        assertThat(statusBar.text()).doesNotContain("⚠"); // the Problems controller feeds the count
        statusBar.showShortCircuits(2);
        assertThat(statusBar.text()).contains("⚠ 2 cortocircuitos");
        statusBar.showShortCircuits(0);
        assertThat(statusBar.text()).doesNotContain("⚠");
    }

    @Test
    void showsTheSimulationFailure() {
        statusBar.showZoom(1);
        statusBar.showSnapshot(snapshot(false, 0, Optional.of("IllegalStateException: boom")));
        assertThat(statusBar.text()).contains("Simulación detenida: IllegalStateException: boom");
    }

    @Test
    void showsHowManyElementsAreSelectedOnlyWhenThereAreSome() {
        statusBar.showZoom(1);
        statusBar.showSelection(0);
        assertThat(statusBar.text()).doesNotContain("seleccionado");
        statusBar.showSelection(1);
        assertThat(statusBar.text()).isEqualTo("1 seleccionado");
        statusBar.showSelection(3);
        assertThat(statusBar.text()).endsWith("3 seleccionados");
        statusBar.showSelection(0);
        assertThat(statusBar.text()).doesNotContain("seleccionado");
    }

    @Test
    void clickingTheShortCircuitWarningRunsTheCallback() {
        AtomicInteger clicks = new AtomicInteger();
        String[] key = {"F8"};
        statusBar.onShortCircuitsClicked(clicks::incrementAndGet, () -> key[0]);
        statusBar.showShortCircuits(1);
        JLabel warning = statusBar.shortCircuitsLabel();
        MouseEvent click = new MouseEvent(warning, MouseEvent.MOUSE_CLICKED, 0, 0, 2, 2, 1, false, MouseEvent.BUTTON1);
        for (MouseListener listener : warning.getMouseListeners()) {
            listener.mouseClicked(click);
        }
        assertThat(clicks).hasValue(1);
        assertThat(warning.getCursor().getType()).isEqualTo(Cursor.HAND_CURSOR);
        assertThat(warning.getToolTipText()).isEqualTo("Clic para ir al siguiente problema (F8)");
        key[0] = "Ctrl+J"; // the key was reassigned: the tooltip says the new one when the pointer enters
        MouseEvent enter = new MouseEvent(warning, MouseEvent.MOUSE_ENTERED, 0, 0, 2, 2, 0, false);
        for (MouseListener listener : warning.getMouseListeners()) {
            listener.mouseEntered(enter);
        }
        assertThat(warning.getToolTipText()).isEqualTo("Clic para ir al siguiente problema (Ctrl+J)");
    }

    @Test
    void showsWidthMismatchesWithOrWithoutShortCircuits() {
        statusBar.showZoom(1);
        statusBar.showProblems(0, 1);
        assertThat(statusBar.text()).contains("⚠ 1 ancho incompatible");
        statusBar.showProblems(2, 3);
        assertThat(statusBar.text()).contains("⚠ 2 cortocircuitos · 3 anchos incompatibles");
        statusBar.showProblems(1, 0);
        assertThat(statusBar.text()).contains("⚠ 1 cortocircuito").doesNotContain("ancho");
        statusBar.showProblems(0, 0);
        assertThat(statusBar.text()).doesNotContain("⚠");
    }

    @Test
    void countsTunnelErrorsAfterTheOtherProblems() {
        statusBar.showProblems(0, 0, 2);
        assertThat(statusBar.text()).contains("⚠ 2 errores de túneles");
        statusBar.showProblems(1, 0, 1);
        assertThat(statusBar.text()).contains("⚠ 1 cortocircuito · 1 error de túnel");
        statusBar.showProblems(0, 0, 0);
        assertThat(statusBar.text()).doesNotContain("⚠");
    }

    @Test
    void theWarningTooltipStaysTheGenericOneWhenOnlyMismatchesAreCounted() {
        statusBar.onShortCircuitsClicked(() -> { });
        JLabel warning = statusBar.shortCircuitsLabel();
        statusBar.showProblems(1, 0);
        assertThat(warning.getToolTipText()).isEqualTo("Clic para ir al siguiente problema");
        statusBar.showProblems(0, 1);
        assertThat(warning.getToolTipText()).isEqualTo("Clic para ir al siguiente problema");
        statusBar.showProblems(2, 1);
        assertThat(warning.getToolTipText()).isEqualTo("Clic para ir al siguiente problema");
        statusBar.showProblems(1, 0);
        assertThat(warning.getToolTipText()).isEqualTo("Clic para ir al siguiente problema");
    }

    @Test
    void theZoomControlSitsAtTheRightEndAfterTheIndicatorsAndReportsThePercentage() {
        ZoomControl control = installZoomControl(statusBar);
        JLabel indicator = new JLabel("IA: apagada");
        JLabel activity = new JLabel("IA trabajando");
        statusBar.addIndicator(indicator);
        statusBar.addActivity(activity);
        statusBar.showZoom(1.25);

        assertThat(statusBar.getComponentZOrder(control)).isEqualTo(statusBar.getComponentCount() - 1);
        assertThat(statusBar.getComponentZOrder(indicator)).isLessThan(statusBar.getComponentZOrder(control));
        assertThat(statusBar.text()).isEqualTo("125 %");
        for (java.awt.Component child : statusBar.getComponents()) {
            if (child instanceof JLabel label) {
                assertThat(label.getText()).as("the old «zoom N %» label is gone").doesNotStartWith("zoom");
            }
        }
    }

    @Test
    void aNarrowBarShrinksTheSliderFirstAndKeepsThePercentageAndTheIndicator() {
        ZoomControl control = installZoomControl(statusBar);
        JLabel indicator = new JLabel("IA: escuchando");
        statusBar.addIndicator(indicator);
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.showShortCircuits(2);
        statusBar.showZoom(1.5);
        int roomy = statusBar.getPreferredSize().width;
        statusBar.showNotice("Guardado en /home/alumno/circuitos/" + "muy-largo/".repeat(40) + "sumador.vsim");
        statusBar.setSize(roomy - 40, 28);

        statusBar.doLayout();
        control.doLayout();

        int sliderWidth = control.slider().getWidth();
        assertThat(sliderWidth).as("the slider gave way").isLessThan(control.slider().getPreferredSize().width)
                .isGreaterThanOrEqualTo(ZoomControl.SLIDER_MINIMUM_WIDTH);
        assertThat(control.field().getWidth()).as("the percentage keeps its width")
                .isEqualTo(control.field().getPreferredSize().width);
        assertThat(control.getX() + control.getWidth()).isLessThanOrEqualTo(statusBar.getWidth());
        assertThat(indicator.getWidth()).isEqualTo(indicator.getPreferredSize().width);
        assertThat(indicator.getX() + indicator.getWidth()).isLessThanOrEqualTo(control.getX());
        assertThat(statusBar.shortCircuitsLabel().getWidth())
                .isEqualTo(statusBar.shortCircuitsLabel().getPreferredSize().width);
    }

    @Test
    void theTimeSaysWhatItCounts() {
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        assertThat(statusBar.timeLabel().getToolTipText()).isEqualTo("Tiempo de simulación (unidades)");
    }

    @Test
    void clickingTheRunStatePausesWhileRunningAndStartsWhilePaused() {
        List<String> clicks = new java.util.ArrayList<>();
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.onRunStateClicked(() -> clicks.add("pause"), () -> clicks.add("start"));
        JLabel runState = statusBar.runStateLabel();
        assertThat(runState.getCursor().getType()).isEqualTo(Cursor.HAND_CURSOR);
        assertThat(runState.getToolTipText()).isEqualTo("Clic: pausar");
        MouseEvent click = new MouseEvent(runState, MouseEvent.MOUSE_CLICKED, 0, 0, 2, 2, 1, false, MouseEvent.BUTTON1);
        MouseEvent rightClick = new MouseEvent(runState, MouseEvent.MOUSE_CLICKED, 0, 0, 2, 2, 1, false,
                MouseEvent.BUTTON3);
        for (MouseListener listener : runState.getMouseListeners()) {
            listener.mouseClicked(click);
            listener.mouseClicked(rightClick);
        }
        statusBar.showSnapshot(snapshot(false, 0, Optional.empty()));
        assertThat(runState.getToolTipText()).isEqualTo("Clic: iniciar");
        for (MouseListener listener : runState.getMouseListeners()) {
            listener.mouseClicked(click);
        }
        assertThat(clicks).containsExactly("pause", "start");
        assertThat(statusBar.text()).startsWith("⏸ en pausa");
    }

    @Test
    void aNoticeIsShownReplacedAndHiddenWhenItsTimerFires() {
        List<Runnable> expirations = new java.util.ArrayList<>();
        StatusBar bar = new StatusBar(expire -> {
            expirations.add(expire);
            return new javax.swing.Timer(Integer.MAX_VALUE, event -> expire.run());
        });
        bar.showNotice("uno");
        assertThat(bar.text()).isEqualTo("uno");
        bar.showNotice("dos");
        assertThat(bar.text()).isEqualTo("dos");
        expirations.get(0).run();
        assertThat(bar.text()).isEmpty();
        bar.dispose();
    }

    @Test
    void aNoticeWithAButtonRunsItsActionOnceClickedAndAPlainNoticeHidesTheButton() {
        List<javax.swing.Timer> timers = new java.util.ArrayList<>();
        StatusBar bar = new StatusBar(expire -> {
            javax.swing.Timer timer = new javax.swing.Timer(Integer.MAX_VALUE, event -> expire.run());
            timers.add(timer);
            return timer;
        });
        List<String> clicked = new java.util.ArrayList<>();

        bar.showNotice("Guardado", "Abrir carpeta", () -> clicked.add("open"));

        assertThat(bar.text()).isEqualTo("Guardado");
        assertThat(bar.noticeAction().isVisible()).isTrue();
        assertThat(bar.noticeAction().getText()).isEqualTo("Abrir carpeta");
        assertThat(timers.getFirst().getInitialDelay()).isEqualTo(StatusBar.ACTION_NOTICE_MILLISECONDS);
        bar.noticeAction().doClick();
        assertThat(clicked).containsExactly("open");
        assertThat(bar.noticeAction().isVisible()).isFalse();
        assertThat(bar.text()).isEmpty();

        bar.showNotice("Otro", "Abrir carpeta", () -> clicked.add("again"));
        bar.showNotice("Simple");
        assertThat(bar.noticeAction().isVisible()).isFalse();
        assertThat(timers.getFirst().getInitialDelay()).isEqualTo(StatusBar.NOTICE_MILLISECONDS);
        bar.dispose();
    }

    @Test
    void anImportantNoticeKeepsItsPlaceOverTheSelectionTheHintAndLaterNoticesForItsSeconds() {
        List<Runnable> expirations = new java.util.ArrayList<>();
        StatusBar bar = new StatusBar(expire -> {
            expirations.add(expire);
            return new javax.swing.Timer(Integer.MAX_VALUE, event -> expire.run());
        });

        bar.showImportantNotice("Cambiaste una entrada: se descartó la historia posterior");
        bar.showSelection(1);
        bar.showHint("CLK: 1 entrada, 3 salidas");
        bar.showNotice("Guardado");

        assertThat(bar.text()).isEqualTo("Cambiaste una entrada: se descartó la historia posterior");
        expirations.getFirst().run();
        assertThat(bar.text()).as("then what waited shows").isEqualTo(
                "1 seleccionado · CLK: 1 entrada, 3 salidas · Guardado");
        expirations.getFirst().run();
        assertThat(bar.text()).isEqualTo("1 seleccionado · CLK: 1 entrada, 3 salidas");
        bar.dispose();
    }

    @Test
    void aLastingNoticeOutlivesOtherNoticesAndTheirTimerAndGoesWhenItsButtonIsClicked() {
        List<Runnable> expirations = new java.util.ArrayList<>();
        StatusBar bar = new StatusBar(expire -> {
            expirations.add(expire);
            return new javax.swing.Timer(Integer.MAX_VALUE, event -> expire.run());
        });
        AtomicInteger dismissed = new AtomicInteger();

        bar.showLastingNotice("owner", "Sin copia", "Entendido", dismissed::incrementAndGet);
        bar.showNotice("Guardado");
        expirations.forEach(Runnable::run);

        assertThat(bar.text()).isEqualTo("Sin copia");
        assertThat(bar.lastingNoticeDismiss("owner").getText()).isEqualTo("Entendido");
        bar.lastingNoticeDismiss("owner").doClick();
        assertThat(dismissed).hasValue(1);
        assertThat(bar.text()).isEmpty();
        bar.dispose();
    }

    @Test
    void lastingNoticesOfDifferentOwnersLiveSideBySideAndEachOneGoesAlone() {
        AtomicInteger dismissed = new AtomicInteger();
        statusBar.showLastingNotice("one", "Sin copia", "Entendido", dismissed::incrementAndGet);
        statusBar.showLastingNotice("two", "Disco lleno", "Entendido", dismissed::incrementAndGet);
        assertThat(statusBar.text()).contains("Sin copia").contains("Disco lleno");

        statusBar.hideLastingNotice("two");
        assertThat(statusBar.text()).isEqualTo("Sin copia");
        statusBar.hideLastingNotice("two");
        statusBar.lastingNoticeDismiss("one").doClick();

        assertThat(statusBar.text()).isEmpty();
        assertThat(dismissed).hasValue(1);
    }

    @Test
    void hidingTheLastingNoticeTakesItAwayWithoutRunningItsButton() {
        AtomicInteger dismissed = new AtomicInteger();
        statusBar.showLastingNotice("owner", "Sin copia", "Entendido", dismissed::incrementAndGet);
        statusBar.showLastingNotice("owner", "Sin copia de «b»", "Entendido", dismissed::incrementAndGet);
        assertThat(statusBar.text()).as("shown again, not twice").isEqualTo("Sin copia de «b»");

        statusBar.hideLastingNotice("owner");

        assertThat(statusBar.text()).isEmpty();
        assertThat(dismissed).hasValue(0);
    }

    @Test
    void aLongNoticeNeverPushesTheProblemsOrAnIndicatorOutOfTheBar() {
        JLabel indicator = new JLabel("IA: escuchando");
        statusBar.addIndicator(indicator);
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.showZoom(1);
        statusBar.showShortCircuits(2);
        String longNotice = "Guardado en /home/alumno/circuitos/" + "muy-largo/".repeat(40) + "sumador.vsim";
        statusBar.showNotice(longNotice);
        statusBar.setSize(640, 24);

        statusBar.doLayout();

        assertThat(indicator.getWidth()).as("its whole text").isEqualTo(indicator.getPreferredSize().width);
        assertThat(indicator.getX() + indicator.getWidth()).isLessThanOrEqualTo(statusBar.getWidth());
        JLabel problems = statusBar.shortCircuitsLabel();
        assertThat(problems.getWidth()).isEqualTo(problems.getPreferredSize().width);
        assertThat(problems.getX() + problems.getWidth()).isLessThanOrEqualTo(indicator.getX());
        assertThat(statusBar.runStateLabel().getWidth())
                .isEqualTo(statusBar.runStateLabel().getPreferredSize().width);
        assertThat(statusBar.noticeLabel().getToolTipText()).as("the whole notice stays readable")
                .isEqualTo(longNotice);
    }

    @Test
    void theGesturePhraseComesAfterTheNoticeAndBeforeTheProblemsAndIsEmptyWithoutGesture() {
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.showShortCircuits(1);
        statusBar.showNotice("Guardado");
        statusBar.showGesture("Moviendo: suelta para dejarlas");
        statusBar.setSize(1200, 24);
        statusBar.doLayout();

        assertThat(statusBar.text()).contains("Guardado · Moviendo: suelta para dejarlas · ");
        JLabel gesture = statusBar.gestureLabel();
        assertThat(gesture.getX()).isGreaterThan(statusBar.noticeLabel().getX());
        assertThat(gesture.getX() + gesture.getWidth()).isLessThanOrEqualTo(statusBar.shortCircuitsLabel().getX());

        statusBar.showGesture("");
        assertThat(gesture.isVisible()).isFalse();
        assertThat(statusBar.text()).doesNotContain("Moviendo");
    }

    @Test
    void aLongGesturePhraseGivesWayBeforeTheProblemsAndKeepsItsWholeTextInTheTooltip() {
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.showZoom(1);
        statusBar.showShortCircuits(2);
        String longPhrase = "Dibujando un cable: " + "clic: esquina · ".repeat(30);
        statusBar.showGesture(longPhrase);
        statusBar.setSize(640, 24);

        statusBar.doLayout();

        JLabel problems = statusBar.shortCircuitsLabel();
        assertThat(problems.getWidth()).isEqualTo(problems.getPreferredSize().width);
        assertThat(problems.getX() + problems.getWidth()).isLessThanOrEqualTo(statusBar.getWidth());
        assertThat(statusBar.gestureLabel().getToolTipText()).isEqualTo(longPhrase);
    }

    @Test
    void indicatorsStayAtTheRightEndAfterTheActivitiesAndGoWhenRemoved() {
        JLabel indicator = new JLabel("IA: apagada");
        JLabel activity = new JLabel("IA trabajando: Flip-flop D…");
        int before = statusBar.getComponentCount();

        Runnable removeIndicator = statusBar.addIndicator(indicator);
        Runnable removeActivity = statusBar.addActivity(activity);

        assertThat(statusBar.getComponentCount()).isEqualTo(before + 2);
        assertThat(statusBar.getComponentZOrder(activity)).isLessThan(statusBar.getComponentZOrder(indicator));
        assertThat(statusBar.getComponentZOrder(statusBar.failureLabel()))
                .isLessThan(statusBar.getComponentZOrder(activity));

        removeActivity.run();
        removeIndicator.run();

        assertThat(statusBar.getComponentCount()).isEqualTo(before);
    }

    @Test
    void aSimulationIndicatorSitsRightAfterTheTimeAndSpeedBehindASeparatorThatGoesWithIt() throws Exception {
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.showSpeed(12);
        statusBar.showSelection(2);
        JLabel indicator = new JLabel("Historia 12 / 64 MB");
        int before = statusBar.getComponentCount();

        Runnable remove = statusBar.addSimulationIndicator(indicator);
        statusBar.setSize(1200, 24);
        statusBar.doLayout();
        indicator.getParent().doLayout();

        Rectangle shown = SwingUtilities.convertRectangle(indicator.getParent(),
                indicator.getBounds(), statusBar);
        JLabel speed = statusBar.achievedSpeedLabel();
        assertThat(shown.x).isGreaterThan(speed.getX() + speed.getWidth());
        assertThat(shown.x + shown.width).isLessThanOrEqualTo(statusBar.selectionLabel().getX());
        JSeparator separator = separatorBefore(indicator);
        assertThat(separator.isVisible()).isTrue();
        assertThat(separator.getOrientation()).isEqualTo(SwingConstants.VERTICAL);

        indicator.setVisible(false);
        SwingUtilities.invokeAndWait(() -> { }); // the hidden event is posted, as in the window

        assertThat(indicator.getParent().isVisible()).as("the separator goes with the indicator").isFalse();

        remove.run();
        assertThat(statusBar.getComponentCount()).isEqualTo(before);
    }

    @Test
    void aSimulationIndicatorIsCentredOnTheLineOfTheTimeInATallerBar() {
        statusBar.showSnapshot(snapshot(false, 0, Optional.empty()));
        installZoomControl(statusBar);
        JLabel indicator = new JLabel("Historia");
        statusBar.addSimulationIndicator(indicator);
        statusBar.setSize(1200, 60);
        statusBar.doLayout();
        indicator.getParent().getParent().doLayout();
        indicator.getParent().doLayout();

        JLabel time = statusBar.timeLabel();
        int middle = SwingUtilities.convertPoint(indicator, 0, indicator.getHeight() / 2, statusBar).y;
        assertThat(middle).isCloseTo(time.getY() + time.getHeight() / 2, within(1));
    }

    @Test
    void inAShortBarASimulationIndicatorThatCanShrinkGivesWayAndTheOthersKeepTheirWidth() {
        statusBar.showSnapshot(snapshot(false, 0, Optional.empty()));
        JLabel meter = new JLabel("Historia 12 / 64 MB");
        JLabel step = new JLabel("(+20) · flanco de bajada · próximo: 1 200");
        step.setMinimumSize(new Dimension(0, step.getPreferredSize().height));
        statusBar.addSimulationIndicator(meter);
        statusBar.addSimulationIndicator(step);

        statusBar.setSize(statusBar.getPreferredSize().width - 100, 24);
        layOutWithItsChildren(statusBar);

        assertThat(meter.getWidth()).isEqualTo(meter.getPreferredSize().width);
        assertThat(step.getWidth()).isPositive().isLessThan(step.getPreferredSize().width);
        JSeparator separator = separatorBefore(step);
        assertThat(separator.getWidth()).as("the separator stays").isEqualTo(separator.getPreferredSize().width);
        assertThat(step.getParent().getX()).as("air between the two")
                .isGreaterThan(meter.getParent().getX() + meter.getParent().getWidth());
    }

    private static void layOutWithItsChildren(Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                layOutWithItsChildren(inner);
            }
        }
    }

    private static JSeparator separatorBefore(JLabel indicator) {
        Container strip = indicator.getParent();
        int index = Arrays.asList(strip.getComponents()).indexOf(indicator);
        return (JSeparator) strip.getComponent(index - 1);
    }

    private static SimulationSnapshot at(long time, boolean running) {
        return new SimulationSnapshot(1, 1, time, running, Map.of(), Map.of(), List.of(), Optional.empty());
    }

    private static PauseNotice terminalNotice(long time, long sequence) {
        return new PauseNotice("t1", "action.pauseOnShortCircuit", List.of("consola", "=120"), time, sequence);
    }

    @Test
    void aPartsPauseIsSaidWhilePausedAndGoesAwayOnceTheSimulationRunsOn() {
        statusBar.showSnapshot(at(120, false));
        statusBar.showPauseNotice(Optional.of(new PauseNotice("t1", "action.pauseOnShortCircuit", List.of(), 120,
                1)));

        assertThat(statusBar.pauseNoticeLabel().isVisible()).isTrue();
        assertThat(statusBar.text()).contains("Simulación detenida en t = 120: Pausar al detectar cortocircuito");

        statusBar.showSnapshot(at(130, true));
        statusBar.showPauseNotice(Optional.of(new PauseNotice("t1", "action.pauseOnShortCircuit", List.of(), 120,
                1)));
        assertThat(statusBar.pauseNoticeLabel().isVisible()).isFalse();

        statusBar.showSnapshot(at(140, false));
        statusBar.showPauseNotice(Optional.of(new PauseNotice("t1", "action.pauseOnShortCircuit", List.of(), 120,
                1)));
        assertThat(statusBar.pauseNoticeLabel().isVisible()).as("a later pause by hand says nothing").isFalse();
    }

    @Test
    void steppingPastAPartsPauseClearsItsNoticeWithoutWaitingForTheRun() {
        statusBar.showSnapshot(at(120, false));
        statusBar.showPauseNotice(Optional.of(terminalNotice(120, 1)));
        assertThat(statusBar.pauseNoticeLabel().isVisible()).isTrue();

        statusBar.showSnapshot(at(121, false));
        statusBar.showPauseNotice(Optional.of(terminalNotice(120, 1)));

        assertThat(statusBar.pauseNoticeLabel().isVisible()).as("a step moved past the pause").isFalse();

        statusBar.showSnapshot(at(150, false));
        statusBar.showPauseNotice(Optional.of(terminalNotice(150, 2)));
        assertThat(statusBar.pauseNoticeLabel().isVisible()).as("a newer pause is said").isTrue();
    }

    @Test
    void aRunningSnapshotFromBeforeThePauseDoesNotHideIt() {
        statusBar.showSnapshot(at(100, true));
        statusBar.showPauseNotice(Optional.of(terminalNotice(120, 1)));
        statusBar.showSnapshot(at(120, false));
        statusBar.showPauseNotice(Optional.of(terminalNotice(120, 1)));

        assertThat(statusBar.pauseNoticeLabel().isVisible()).isTrue();
    }

    @Test
    void aNewerPauseIsSaidAgainAndNoNoticeSaysNothing() {
        statusBar.showSnapshot(at(120, false));
        statusBar.showPauseNotice(Optional.of(terminalNotice(120, 1)));
        statusBar.showSnapshot(at(130, true));
        statusBar.showPauseNotice(Optional.of(terminalNotice(120, 1)));

        statusBar.showSnapshot(at(150, false));
        statusBar.showPauseNotice(Optional.of(terminalNotice(150, 2)));
        assertThat(statusBar.pauseNoticeLabel().isVisible()).isTrue();

        statusBar.showPauseNotice(Optional.empty());
        assertThat(statusBar.pauseNoticeLabel().isVisible()).isFalse();
    }

    @Test
    void theRealNoticeTimerLastsFourSeconds() {
        assertThat(StatusBar.NOTICE_MILLISECONDS).isEqualTo(4000);
    }

    @Test
    void theWarningsAreInTheReadableErrorRedOfTheThemeShownNow() throws Exception {
        LookAndFeel previous = UIManager.getLookAndFeel();
        try {
            UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", true));
            statusBar.showShortCircuits(2);
            assertThat(statusBar.shortCircuitsLabel().getForeground()).isEqualTo(ReadableColors.errorText());
            assertThat(statusBar.failureLabel().getForeground()).isEqualTo(ReadableColors.errorText());
        } finally {
            UIManager.setLookAndFeel(previous);
        }
    }

    @Test
    void theGesturePhraseStaysLeftOfThePushWhateverTheNoticeShows() {
        statusBar.showSnapshot(snapshot(true, 0, Optional.empty()));
        statusBar.showShortCircuits(1);
        statusBar.showNotice("Cable borrado", "Deshacer", () -> { });
        statusBar.showGesture("Moviendo: suelta para dejarlas");
        statusBar.setSize(1200, 24);
        statusBar.doLayout();

        JLabel gesture = statusBar.gestureLabel();
        JLabel problems = statusBar.shortCircuitsLabel();
        assertThat(gesture.getX()).isGreaterThan(statusBar.noticeLabel().getX());
        assertThat(problems.getX()).as("the problems sit at the right end, after the push")
                .isGreaterThan(gesture.getX() + gesture.getWidth() + 100);
    }
}
