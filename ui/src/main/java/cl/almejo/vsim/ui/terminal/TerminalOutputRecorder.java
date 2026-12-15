package cl.almejo.vsim.ui.terminal;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.TerminalTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentListener;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.memory.MemoryLinkPaths;
import cl.almejo.vsim.core.terminal.ByteLog;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * «Guardar salida: En un archivo .txt» (spec §8.9): the raw bytes every top-level Terminal of the circuit receives are
 * appended to its file, written by the services' writer (off the EDT, in order). An undefined byte is saved as the
 * {@code ?} the screen shows. A relative path is next to the circuit. EDT only, except the writing.
 *
 * <p>A file is touched only when the user wants it in this session: a recording is <em>armed</em> once its file was
 * chosen with «Elegir archivo…» ({@link #approve}) or, for a file a saved circuit names, once the user confirmed it
 * (asked once per file in each run of the app, the answer kept in memory; «no» leaves it unarmed). Opening a circuit never creates or
 * truncates anything. Arming starts the file over (truncated) with every byte the log still keeps, and so does
 * «Reiniciar» of an armed recording. A «volver atrás» puts the file back to what the Terminal held at that instant
 * (the discarded future leaves it; earlier output the byte log no longer holds stays). Two Terminals, of this circuit or of another open one, never record to the same
 * file: the second one is told and stays unarmed. A file that cannot be written is told once per file, and bytes the
 * byte log dropped before they could be saved once per recording, through {@code problems} (called on the writer's
 * thread or on the EDT).
 */
public final class TerminalOutputRecorder {

    private static final Logger LOGGER = LoggerFactory.getLogger(TerminalOutputRecorder.class);
    private static final byte UNDEFINED_BYTE = '?';
    /** {@code keep} of a write that only adds to the end of the file. */
    private static final long APPEND = -1;

    /**
     * What the recorder takes from the outside: the {@code writer} of the files (off the EDT, in order), how a question
     * is left for later on the EDT ({@code later}: never from inside a document change), the question about a saved
     * circuit's file, the files every open circuit records to (and the answers already given in this run) and the
     * window that owns the question (read when it is asked; null when there is none).
     */
    public record Services(Executor writer, Executor later, TerminalOutputConfirmation confirmation,
                           TerminalOutputClaims claims, Supplier<java.awt.Component> ownerWindow) {

        public Services {
            Objects.requireNonNull(writer, "writer");
            Objects.requireNonNull(later, "later");
            Objects.requireNonNull(confirmation, "confirmation");
            Objects.requireNonNull(claims, "claims");
            Objects.requireNonNull(ownerWindow, "ownerWindow");
        }
    }

    /** One Terminal being recorded: its file and its frames. */
    private record Recording(Path file, TerminalFeeds.Subscription subscription) {
    }

    /** Who holds a file in the claims: one Terminal of one recorder (the recorder compared by identity). */
    private record Holder(TerminalOutputRecorder recorder, String componentId) {
    }

    private final OpenDocument document;
    private final TerminalFeeds feeds;
    private final Services services;
    private final Consumer<String> problems;
    private final Map<String, Recording> recordings = new HashMap<>();
    /** The files the user chose or confirmed while this circuit is open ({@link TerminalOutputClaims#canonical}). */
    private final Set<Path> approved = new HashSet<>();
    /** The files already asked about while this circuit is open, whatever the answer. */
    private final Set<Path> asked = new HashSet<>();
    /** The file each Terminal was told it cannot record to (another one records there), so it is told once. */
    private final Map<String, Path> toldBusy = new HashMap<>();
    /** The Terminals whose recording was told it lost bytes (once per recording: a fast program loses many). */
    private final Set<String> toldLoss = new HashSet<>();
    /** The Terminals whose recording already wrote its first frame: a later new byte log is a restart or a rewind. */
    private final Set<String> started = new HashSet<>();
    /** Files already told as unwritable; touched on the writer's thread only. */
    private final Set<Path> told = ConcurrentHashMap.newKeySet();
    private final DocumentListener documentListener = (changed, change) -> refresh();
    private final List<Runnable> armingListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private boolean disposed;

    public TerminalOutputRecorder(OpenDocument document, TerminalFeeds feeds, Services services,
                                  Consumer<String> problems) {
        this.document = Objects.requireNonNull(document, "document");
        this.feeds = Objects.requireNonNull(feeds, "feeds");
        this.services = Objects.requireNonNull(services, "services");
        this.problems = Objects.requireNonNull(problems, "problems");
        document.document().addListener(documentListener);
        refresh();
    }

    /**
     * The user chose {@code file} in this session («Elegir archivo…», which already confirmed replacing it): a Terminal
     * that saves its output there is armed, now or as soon as it names it.
     */
    public void approve(Path file) {
        Path approvedFile = normalized(file);
        approved.add(approvedFile);
        services.claims().remember(approvedFile, true);
        refresh();
    }

    /** Whether the output of the Terminal {@code componentId} is being written to its file. */
    public boolean isRecording(String componentId) {
        return recordings.containsKey(componentId);
    }

    /** Calls {@code listener} whenever a Terminal starts or stops recording; the returned runnable removes it. */
    public Runnable addArmingListener(Runnable listener) {
        armingListeners.add(Objects.requireNonNull(listener, "listener"));
        return () -> armingListeners.remove(listener);
    }

    /** Stops every recording (the document closes). */
    public void dispose() {
        disposed = true;
        document.document().removeListener(documentListener);
        List.copyOf(recordings.keySet()).forEach(this::stop);
    }

    /** Arms, moves or stops the recordings so they match the parameters of the Terminals on the circuit. */
    private void refresh() {
        if (disposed) {
            return;
        }
        Map<String, Path> wanted = wantedFiles();
        for (String componentId : List.copyOf(recordings.keySet())) {
            if (!recordings.get(componentId).file().equals(wanted.get(componentId))) {
                stop(componentId);
            }
        }
        toldBusy.keySet().retainAll(wanted.keySet());
        wanted.forEach(this::armOrAsk);
    }

    /** The file each top-level Terminal saving its output names, in document order. */
    private Map<String, Path> wantedFiles() {
        Map<String, Path> wanted = new LinkedHashMap<>();
        for (Component component : List.copyOf(document.document().components())) {
            if (component.typeId().equals(StandardComponentTypes.TERMINAL)) {
                outputFile(component).ifPresent(file -> wanted.put(component.id().value(), normalized(file)));
            }
        }
        return wanted;
    }

    private void armOrAsk(String componentId, Path file) {
        if (recordings.containsKey(componentId)) {
            return;
        }
        if (!approved.contains(file)) {
            Optional<Boolean> answered = services.claims().answerFor(file);
            if (answered.isEmpty()) {
                askOnce(file);
                return;
            }
            if (!answered.get()) {
                return;
            }
            approved.add(file);
        }
        if (!services.claims().claim(file, new Holder(this, componentId))) {
            tellBusy(componentId, file);
            return;
        }
        toldBusy.remove(componentId);
        String name = nameOf(componentId);
        recordings.put(componentId, new Recording(file, feeds.subscribe(componentId, 0,
                update -> record(componentId, name, file, update))));
        armingListeners.forEach(Runnable::run);
    }

    private void stop(String componentId) {
        toldLoss.remove(componentId);
        started.remove(componentId);
        Recording recording = recordings.remove(componentId);
        recording.subscription().cancel();
        services.claims().release(recording.file(), new Holder(this, componentId));
        if (!disposed) {
            armingListeners.forEach(Runnable::run);
        }
    }

    /** A saved circuit's file: the user is asked once (later, out of the document change) whether to record there. */
    private void askOnce(Path file) {
        if (asked.add(file)) {
            services.later().execute(() -> ask(file));
        }
    }

    private void ask(Path file) {
        if (disposed || approved.contains(file) || services.claims().answerFor(file).isPresent()) {
            return;
        }
        Optional<String> terminal = wantedFiles().entrySet().stream()
                .filter(entry -> entry.getValue().equals(file))
                .map(Map.Entry::getKey)
                .findFirst();
        if (terminal.isEmpty()) {
            return;
        }
        boolean record = services.confirmation().recordThere(services.ownerWindow().get(), nameOf(terminal.get()),
                file.toString());
        services.claims().remember(file, record);
        if (record) {
            approve(file);
        }
    }

    private void tellBusy(String componentId, Path file) {
        if (!file.equals(toldBusy.put(componentId, file))) {
            problems.accept(Messages.format("terminal.output.busy", nameOf(componentId), file.getFileName()));
        }
    }

    private static Path normalized(Path file) {
        return TerminalOutputClaims.canonical(file);
    }

    private Optional<Path> outputFile(Component terminal) {
        Map<String, Object> resolved = document.registry().typeOf(terminal).resolveParameters(terminal.parameters());
        String stored = String.valueOf(resolved.getOrDefault(TerminalTypes.OUTPUT_FILE, ""));
        if (!TerminalTypes.SAVE_OUTPUT_TO_FILE.equals(resolved.get(TerminalTypes.SAVE_OUTPUT)) || stored.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(MemoryLinkPaths.resolve(stored, document.path()));
        } catch (InvalidPathException exception) {
            LOGGER.warn("The output file {} is not a path", stored, exception);
            return Optional.empty();
        }
    }

    private String nameOf(String componentId) {
        return document.document().component(new ElementId(componentId))
                .map(component -> component.label().isBlank() ? Messages.componentName(component.typeId())
                        : component.label()).orElse(componentId);
    }

    private void record(String componentId, String name, Path file, TerminalUpdate update) {
        if (update.lostBytes() > 0 && toldLoss.add(componentId)) {
            problems.accept(Messages.format("terminal.output.lost", name, update.lostBytes(), file.getFileName()));
        }
        if (update.newBytes().isEmpty() && !update.startedOver()) {
            return;
        }
        byte[] bytes = new byte[update.newBytes().size()];
        int index = 0;
        for (ByteLog.Entry entry : update.newBytes()) {
            bytes[index++] = entry.undefined() ? UNDEFINED_BYTE : (byte) entry.value();
        }
        long keep = update.startedOver() ? bytesToKeep(componentId, update) : APPEND;
        services.writer().execute(() -> write(name, file, bytes, keep));
    }

    /**
     * The bytes of the file that stay when a new byte log arrives: none for the first frame (arming starts the file
     * over) and for a «Reiniciar» (its log numbers from 1 again); after a «volver atrás» the log goes back to an
     * earlier number, so the file keeps the bytes before the first one the log still holds (the ring dropped them
     * but the instant had them) and only what came after is replaced by the log's entries.
     */
    private long bytesToKeep(String componentId, TerminalUpdate update) {
        if (!started.add(componentId)) {
            return Math.max(0, update.frame().lastByteSequence() - update.newBytes().size());
        }
        return 0;
    }

    private void write(String name, Path file, byte[] bytes, long keep) {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            if (keep == APPEND) {
                channel.position(channel.size());
            } else {
                channel.truncate(keep);
                channel.position(Math.min(keep, channel.size()));
            }
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
            told.remove(file);
        } catch (IOException exception) {
            LOGGER.warn("Could not save the output of {} to {}", name, file, exception);
            if (told.add(file)) {
                problems.accept(Messages.format("terminal.output.failed", name, file.getFileName()));
            }
        }
    }
}
