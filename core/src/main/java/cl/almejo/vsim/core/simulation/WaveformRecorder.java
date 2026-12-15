package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.machine.MachineChannels;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.ChannelTrace;
import cl.almejo.vsim.core.waveform.Trace;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * The waveform channels of one engine (spec §3.3). Each channel id has a {@link ChannelTrace} that outlives the
 * {@link RuntimeNet}s it watches: nets are rebuilt on every update, so {@link #rebind} hangs the traces on the
 * current nets again and samples every channel, which also records changes that happened without netChanged.
 * A channel left out is parked with its trace (a gap from that moment) and gets it back when a channel with its id
 * comes again, whatever left it out (a deleted part, a removed signal, then Undo); only the most recently parked are
 * kept, at most {@link #MAXIMUM_PARKED_CHANNELS} of them holding at most {@link #MAXIMUM_PARKED_EVENTS} events in all.
 * Single-threaded, like the engine.
 */
final class WaveformRecorder {

    /** How many channels left out keep their trace, waiting to come back; past it the oldest parked is dropped. */
    static final int MAXIMUM_PARKED_CHANNELS = 64;
    /**
     * How many events the parked traces may hold in all (about four full traces' worth, a few MB of bus values at
     * most); past it the oldest parked are dropped.
     */
    static final int MAXIMUM_PARKED_EVENTS = 4 * ChannelTrace.CHUNK_SIZE * ChannelTrace.MAXIMUM_CHUNKS;

    private final int maximumParkedEvents;

    WaveformRecorder() {
        this(MAXIMUM_PARKED_EVENTS);
    }

    /** {@code maximumParkedEvents}: the events bound, smaller in tests. */
    WaveformRecorder(int maximumParkedEvents) {
        this.maximumParkedEvents = maximumParkedEvents;
    }

    private Map<String, String> channels = Map.of();
    private final Map<String, ChannelTrace> traces = new HashMap<>();
    /** Traces of channels left out, oldest parked first. */
    private final Map<String, ChannelTrace> parked = new LinkedHashMap<>();
    private long version;
    /** The head of a rewound simulation: what is recorded up to it is not recorded again; {@code null}: none. */
    private Position horizon;
    /** In tests: compares what is re-simulated over the horizon with what was recorded; {@code null}: off. */
    private ReplayCheck replayCheck;

    /**
     * In tests (spec 2026-12-14-volver-atras-design §4.8): from now on every value re-simulated up to the horizon is
     * compared, once its time is over, with the value recorded then; a difference throws. Off by default.
     */
    void checkReplay(boolean check) {
        replayCheck = check ? new ReplayCheck() : null;
    }

    private void forgetReplayCheck() {
        if (replayCheck != null) {
            replayCheck.forget();
        }
    }

    /**
     * The simulation was rewound from {@code head}: re-simulating up to it (by event count, so equal times are told
     * apart) appends nothing, the values being the ones already recorded; past it recording goes on as usual.
     */
    void setHorizon(Position head) {
        horizon = head;
        forgetReplayCheck();
        version++;
    }

    /** Forgets the horizon (the future was lived through). */
    void clearHorizon() {
        endTheReplay();
    }

    /** Whether {@code eventsRun} events into the run is still inside what the horizon recorded. */
    private boolean replaying(long eventsRun) {
        return horizon != null && eventsRun <= horizon.eventsRun();
    }

    /** Same for a sample outside any event (an update, new channels), told only by time. */
    private boolean replayingAt(long now) {
        return horizon != null && now <= horizon.time();
    }

    /**
     * Discards the recorded future: every trace, the parked ones too, loses its events after {@code time}, and the
     * horizon is lifted. The future's own values at {@code time} itself (an input given at the cursor's time, after
     * the cursor) are replaced by what the {@code nets} hold now: positions are event counts, a trace knows only
     * times.
     */
    void discardAfter(long time, Collection<RuntimeNet> nets) {
        traces.values().forEach(trace -> trace.truncateAfter(time));
        parked.values().forEach(trace -> trace.truncateAfter(time));
        for (RuntimeNet net : nets) {
            net.recorders.forEach(trace -> trace.append(time, net.value));
        }
        endTheReplay();
    }

    /** The horizon is lifted (the future was discarded or lived through): what comes is recorded as usual. */
    private void endTheReplay() {
        horizon = null;
        forgetReplayCheck();
        version++;
    }

    /**
     * Channel id → net id. The others keep their trace, even under another net id; a channel left out is parked at
     * {@code now} (its trace gets a gap there and leaves the {@code nets} it hung on, so nothing records into it
     * until {@link #rebind}) and a parked channel that comes back takes its trace again.
     */
    void setChannels(Map<String, String> newChannels, Collection<RuntimeNet> nets, long now) {
        if (channels.equals(newChannels)) {
            return;
        }
        channels = Map.copyOf(newChannels);
        List<ChannelTrace> leaving = new ArrayList<>();
        Iterator<Map.Entry<String, ChannelTrace>> current = traces.entrySet().iterator();
        while (current.hasNext()) {
            Map.Entry<String, ChannelTrace> entry = current.next();
            if (!channels.containsKey(entry.getKey())) {
                current.remove();
                leaving.add(entry.getValue());
                park(entry.getKey(), entry.getValue(), now);
            }
        }
        if (!leaving.isEmpty()) {
            for (RuntimeNet net : nets) {
                if (!net.recorders.isEmpty()) {
                    List<ChannelTrace> staying = net.recorders.stream()
                            .filter(trace -> leaving.stream().noneMatch(parkedTrace -> parkedTrace == trace))
                            .toList();
                    net.recorders = staying.isEmpty() ? List.of() : new ArrayList<>(staying);
                }
            }
        }
        channels.keySet().forEach(this::takeBackParkedTrace);
        dropOldestParked();
        version++;
    }

    private void takeBackParkedTrace(String channelId) {
        ChannelTrace back = parked.remove(channelId);
        if (back != null && !traces.containsKey(channelId)) {
            traces.put(channelId, back);
        }
    }

    private void park(String channelId, ChannelTrace trace, long now) {
        if (!replayingAt(now)) {
            trace.appendGap(now);
        }
        parked.remove(channelId);
        parked.put(channelId, trace);
    }

    /** Drops the oldest parked traces until both bounds hold (after the returning channels took theirs back). */
    private void dropOldestParked() {
        long parkedEvents = parked.values().stream().mapToLong(ChannelTrace::eventCount).sum();
        Iterator<ChannelTrace> oldest = parked.values().iterator();
        while (parked.size() > MAXIMUM_PARKED_CHANNELS || parkedEvents > maximumParkedEvents) {
            parkedEvents -= oldest.next().eventCount();
            oldest.remove();
        }
    }

    /**
     * Drops every recorded event, the parked channels' too; the next {@link #rebind} starts each channel at its
     * current value.
     */
    void clear() {
        traces.clear();
        parked.clear();
        endTheReplay();
    }

    /**
     * Attaches every channel to the net {@code netWithId} finds for its net id (aliases already resolved to the
     * root) and samples it at {@code now}: a channel without a net records a gap.
     */
    void rebind(Function<String, RuntimeNet> netWithId, Collection<RuntimeNet> nets, long now) {
        for (RuntimeNet net : nets) {
            if (!net.recorders.isEmpty()) {
                net.recorders = List.of();
            }
        }
        channels.forEach((channelId, netId) -> attach(channelId, netId.isEmpty() ? null : netWithId.apply(netId), now));
    }

    /** Attaches the channel to {@code net} and samples it at {@code now}; a channel without a net records a gap. */
    private void attach(String channelId, RuntimeNet net, long now) {
        ChannelTrace trace = traces.computeIfAbsent(channelId, id -> newTrace(id, net == null ? 1 : net.width));
        boolean changed;
        boolean replay = replayingAt(now);
        if (net == null) {
            changed = !replay && trace.appendGap(now);
        } else {
            if (net.recorders.isEmpty()) {
                net.recorders = new ArrayList<>(1);
            }
            net.recorders.add(trace);
            trace.setWidth(net.width);
            changed = !replay && trace.append(now, net.value);
        }
        if (changed) {
            version++;
        }
    }

    /** A machine channel keeps a shorter history than a probe ({@link MachineChannels#HISTORY_CHUNKS}). */
    private static ChannelTrace newTrace(String channelId, int width) {
        return channelId.startsWith(MachineChannels.PREFIX)
                ? new ChannelTrace(width, MachineChannels.HISTORY_CHUNKS)
                : new ChannelTrace(width);
    }

    /**
     * {@code net} just changed value at {@code now}, while the engine ran its {@code eventsRun}-th event (called only
     * when it has recorders); nothing is appended while that is at or before the horizon.
     */
    void record(RuntimeNet net, long now, long eventsRun) {
        if (replaying(eventsRun)) {
            if (replayCheck != null) {
                replayCheck.sample(net.recorders, now, net.value);
            }
            return;
        }
        for (ChannelTrace trace : net.recorders) {
            if (trace.append(now, net.value)) {
                version++;
            }
        }
    }

    long version() {
        return version;
    }

    boolean hasChannels() {
        return !channels.isEmpty();
    }

    /**
     * The check of {@link #checkReplay}: keeps the last value each trace's net took at the time being re-simulated
     * (a time's last value is the one recorded: same-time changes collapse) and compares them when a later time comes.
     */
    private static final class ReplayCheck {

        private long time = -1;
        private final Map<ChannelTrace, Value> values = new IdentityHashMap<>();

        void sample(List<ChannelTrace> traces, long now, Value value) {
            if (now < time) {
                values.clear();
            } else if (now > time) {
                compare();
            }
            time = now;
            traces.forEach(trace -> values.put(trace, value));
        }

        private void compare() {
            values.forEach(this::compare);
            values.clear();
        }

        private void compare(ChannelTrace trace, Value value) {
            Optional<Value> recorded = trace.snapshot().valueAt(time);
            if (!recorded.equals(Optional.of(value))) {
                throw new IllegalStateException("re-simulated " + value + " at t = " + time + " where "
                        + recorded.map(Value::toString).orElse("nothing") + " was recorded");
            }
        }

        void forget() {
            values.clear();
            time = -1;
        }
    }

    WaveformSnapshot snapshot(long now) {
        Map<String, Trace> published = new HashMap<>();
        traces.forEach((channelId, trace) -> published.put(channelId, trace.snapshot()));
        long head = horizon == null ? now : Math.max(now, horizon.time());
        return new WaveformSnapshot(version, now, head, published);
    }
}
