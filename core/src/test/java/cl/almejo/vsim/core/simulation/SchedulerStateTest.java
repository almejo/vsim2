package cl.almejo.vsim.core.simulation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The scheduler's restorable state («volver atrás», spec §4.3) and {@link Scheduler#runEvents(long)}. */
class SchedulerStateTest {

    private final Scheduler scheduler = new Scheduler();
    private final List<String> log = new ArrayList<>();

    private void scheduleLogged(long delay, String name) {
        scheduler.schedule(delay, () -> log.add(name + "@" + scheduler.now()));
    }

    @Test
    void aRestoredQueueRunsTheSameEventsAgainInTheSameOrder() {
        scheduleLogged(1, "first");
        scheduleLogged(1, "second");
        scheduleLogged(3, "late");
        SchedulerState saved = scheduler.save();
        scheduler.runUntil(5);
        List<String> firstRun = List.copyOf(log);
        log.clear();

        scheduler.restore(saved);

        assertThat(scheduler.now()).isZero();
        assertThat(scheduler.eventsRun()).isZero();
        assertThat(scheduler.pendingEvents()).isEqualTo(3);
        scheduler.runUntil(5);
        assertThat(log).isEqualTo(firstRun).containsExactly("first@1", "second@1", "late@3");
    }

    @Test
    void eventsScheduledAfterTheSaveAreGoneAfterTheRestore() {
        scheduleLogged(2, "kept");
        SchedulerState saved = scheduler.save();
        scheduleLogged(1, "later");
        scheduleLogged(2, "alsoLater");

        scheduler.restore(saved);
        scheduler.runUntil(5);

        assertThat(log).containsExactly("kept@2");
    }

    @Test
    void aQueueSavedInTheMiddleOfATimeKeepsItsRemainingEventsAndCount() {
        scheduleLogged(2, "a");
        scheduleLogged(2, "b");
        scheduleLogged(2, "c");
        scheduler.runEvents(1);
        SchedulerState saved = scheduler.save();
        scheduler.runUntil(10);
        log.clear();

        scheduler.restore(saved);

        assertThat(scheduler.now()).isEqualTo(2);
        assertThat(scheduler.eventsRun()).isEqualTo(1);
        scheduler.runUntil(10);
        assertThat(log).containsExactly("b@2", "c@2");
    }

    @Test
    void aSavedHaltAndEventLimitComeBack() {
        scheduleLogged(1, "one");
        scheduleLogged(2, "two");
        scheduler.requestHalt();
        scheduler.limitEvents(5);
        SchedulerState saved = scheduler.save();
        scheduler.clearHalt();
        scheduler.unlimitEvents();

        scheduler.restore(saved);

        assertThat(scheduler.eventLimit()).isEqualTo(5);
        assertThat(scheduler.runUntilHalted(10)).isFalse();
        assertThat(log).isEmpty();
    }

    @Test
    void aStateEqualsAnotherSavedOfTheSameQueue() {
        scheduleLogged(1, "one");
        SchedulerState saved = scheduler.save();
        scheduler.runUntil(4);
        scheduler.restore(saved);

        assertThat(scheduler.save()).isEqualTo(saved).hasSameHashCodeAs(saved);
        assertThat(saved.estimatedBytes()).isPositive();
    }

    @Test
    void runEventsStopsInTheMiddleOfATimeAndCountsWhatItRan() {
        scheduleLogged(2, "a");
        scheduleLogged(2, "b");
        scheduleLogged(2, "c");

        assertThat(scheduler.runEvents(2)).isEqualTo(2);

        assertThat(log).containsExactly("a@2", "b@2");
        assertThat(scheduler.eventsRun()).isEqualTo(2);
        assertThat(scheduler.now()).isEqualTo(2);
        assertThat(scheduler.pendingEvents()).isEqualTo(1);
    }

    @Test
    void runEventsStopsWhenTheQueueEmpties() {
        scheduleLogged(1, "only");

        assertThat(scheduler.runEvents(10)).isEqualTo(1);

        assertThat(scheduler.now()).isEqualTo(1);
        assertThat(scheduler.pendingEvents()).isZero();
    }

    @Test
    void runEventsRunsZeroDelayEventsScheduledMeanwhile() {
        scheduler.schedule(1, () -> scheduleLogged(0, "chained"));

        assertThat(scheduler.runEvents(2)).isEqualTo(2);

        assertThat(log).containsExactly("chained@1");
    }
}
