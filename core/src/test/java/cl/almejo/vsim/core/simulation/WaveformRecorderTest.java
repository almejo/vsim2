package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.ChannelTrace;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The parking of channels left out, bounded by the events their traces hold (not only by how many there are). */
class WaveformRecorderTest {

    private final RuntimeNet net = new RuntimeNet("n1", 1, false);
    private long now;

    /** Watches {@code channelId} alone (leaving out the one before) and records {@code toggles} changes on it. */
    private void recordAlone(WaveformRecorder recorder, String channelId, int toggles) {
        recorder.setChannels(Map.of(channelId, net.id), List.of(net), now);
        recorder.rebind(netId -> net, List.of(net), now);
        for (int toggle = 0; toggle < toggles; toggle++) {
            now++;
            net.value = toggle % 2 == 0 ? Value.ONE : Value.ZERO;
            recorder.record(net, now, now);
        }
        now++;
    }

    private long firstTime(WaveformRecorder recorder, String channelId) {
        return recorder.snapshot(now).trace(channelId).orElseThrow().firstTime().orElseThrow();
    }

    @Test
    void theDefaultBoundIsAFewFullTracesWorthOfEvents() {
        assertThat(WaveformRecorder.MAXIMUM_PARKED_EVENTS)
                .isEqualTo(4 * ChannelTrace.CHUNK_SIZE * ChannelTrace.MAXIMUM_CHUNKS);
    }

    @Test
    void pastTheEventBoundTheOldestParkedTracesAreDroppedFirst() {
        WaveformRecorder recorder = new WaveformRecorder(20);
        recordAlone(recorder, "first", 8);    // 1 initial + 8 changes, + 1 gap when parked = 10 events
        long secondStart = now;
        recordAlone(recorder, "second", 8);   // parks «first»: 10 parked
        long thirdStart = now;
        recordAlone(recorder, "third", 8);    // parks «second»: 20 parked, still within the bound
        recordAlone(recorder, "fourth", 0);   // parks «third»: 30 parked, so «first» goes

        recorder.setChannels(Map.of("first", net.id, "second", net.id, "third", net.id), List.of(net), now);
        recorder.rebind(netId -> net, List.of(net), now);

        assertThat(firstTime(recorder, "first")).as("the oldest parked was forgotten").isEqualTo(now);
        assertThat(firstTime(recorder, "second")).isEqualTo(secondStart);
        assertThat(firstTime(recorder, "third")).isEqualTo(thirdStart);
    }

    private WaveformRecorder recorderWithRecordedChanges() {
        WaveformRecorder recorder = new WaveformRecorder();
        recorder.setChannels(Map.of("probe", net.id), List.of(net), 0);
        recorder.rebind(netId -> net, List.of(net), 0);
        net.value = Value.ONE;
        recorder.record(net, 10, 1);
        net.value = Value.ZERO;
        recorder.record(net, 20, 2);
        return recorder;
    }

    @Test
    void replayingAtOrBeforeTheHorizonAppendsNothingAndDoesNotThrow() {
        WaveformRecorder recorder = recorderWithRecordedChanges();
        recorder.setHorizon(new Position(2, 20));
        long version = recorder.version();

        net.value = Value.ONE;
        recorder.record(net, 10, 1);   // time before the last recorded event: would throw without the horizon
        net.value = Value.ZERO;
        recorder.record(net, 20, 2);   // the head's own event
        recorder.rebind(netId -> net, List.of(net), 15);

        assertThat(recorder.version()).isEqualTo(version);
        assertThat(recorder.snapshot(15).trace("probe").orElseThrow().eventCount()).isEqualTo(3);
    }

    @Test
    void equalTimesPastTheHorizonAreToldApartByTheEventCount() {
        WaveformRecorder recorder = recorderWithRecordedChanges();
        recorder.setHorizon(new Position(2, 20));

        net.value = Value.ONE;
        recorder.record(net, 20, 3);   // a later event of the same time: recorded (collapses into the last)

        assertThat(recorder.snapshot(20).trace("probe").orElseThrow().valueAt(20)).contains(Value.ONE);
    }

    @Test
    void pastTheHorizonItRecordsAgainAndTheSnapshotCarriesTheHeadTime() {
        WaveformRecorder recorder = recorderWithRecordedChanges();
        recorder.setHorizon(new Position(2, 20));
        assertThat(recorder.snapshot(5).headTime()).as("rewound to 5, head at 20").isEqualTo(20);
        assertThat(recorder.snapshot(5).time()).isEqualTo(5);

        net.value = Value.ONE;
        recorder.record(net, 30, 3);

        assertThat(recorder.snapshot(30).trace("probe").orElseThrow().lastTime()).hasValue(30);
        assertThat(recorder.snapshot(30).headTime()).isEqualTo(30);
    }

    @Test
    void withoutAHorizonTheHeadIsNow() {
        assertThat(recorderWithRecordedChanges().snapshot(20).headTime()).isEqualTo(20);
    }

    @Test
    void discardingTheFutureTruncatesEveryTraceAndLiftsTheHorizon() {
        WaveformRecorder recorder = recorderWithRecordedChanges();
        recorder.setHorizon(new Position(2, 20));

        recorder.discardAfter(10, List.of());

        assertThat(recorder.snapshot(10).trace("probe").orElseThrow().lastTime()).hasValue(10);
        assertThat(recorder.snapshot(10).headTime()).isEqualTo(10);
        net.value = Value.ZERO;
        recorder.record(net, 12, 3);
        assertThat(recorder.snapshot(12).trace("probe").orElseThrow().lastTime()).hasValue(12);
    }
}
