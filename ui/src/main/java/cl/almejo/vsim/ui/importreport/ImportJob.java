package cl.almejo.vsim.ui.importreport;

import cl.almejo.vsim.core.io.CircuitFormatException;

import java.nio.file.Path;
import java.util.concurrent.Executor;

/**
 * One import of a file, whose loaded result is a {@code T} (an {@code ImportResult}, or what a later step needs):
 * the reading and converting run on {@code worker} (never the event thread), and the progress dialog shows only
 * when that takes more than {@link #PROGRESS_DELAY_MILLISECONDS}. Everything but the loading itself runs on the
 * event thread ({@code eventThread} is where the worker's answer is brought back to), so the state here needs no
 * locks.
 */
public final class ImportJob<T> {

    /** A quick import must not flash a dialog: it shows after this long. */
    public static final long PROGRESS_DELAY_MILLISECONDS = 2000;

    /** Reads and converts {@code file}; runs on the worker. */
    @FunctionalInterface
    public interface Loader<T> {
        T load(Path file) throws CircuitFormatException;
    }

    /** The progress dialog; {@code show} gets what the dialog's «Cancelar» runs. Both run on the event thread. */
    public interface Progress {
        void show(Runnable cancel);

        void hide();
    }

    /** What the import ends in, on the event thread; nothing is told once the user cancelled. */
    public interface Outcome<T> {
        void imported(Path file, T result);

        /** {@code problem} is a {@link CircuitFormatException} for a file that is not what it should be. */
        void failed(Path file, Exception problem);
    }

    private final Executor worker;
    private final Executor eventThread;
    private final Delayer delayer;
    private final Loader<T> loader;
    private final Progress progress;
    private final Outcome<T> outcome;
    private boolean finished;
    private boolean progressShown;
    private Runnable stopTimer = () -> { };

    public ImportJob(Executor worker, Executor eventThread, Delayer delayer, Loader<T> loader,
                     Progress progress, Outcome<T> outcome) {
        this.worker = worker;
        this.eventThread = eventThread;
        this.delayer = delayer;
        this.loader = loader;
        this.progress = progress;
        this.outcome = outcome;
    }

    /** Starts the import of {@code file}; called on the event thread. */
    public void start(Path file) {
        stopTimer = delayer.after(PROGRESS_DELAY_MILLISECONDS, this::showProgressUnlessFinished);
        worker.execute(() -> loadInTheBackground(file));
    }

    private void showProgressUnlessFinished() {
        if (!finished) {
            progressShown = true;
            progress.show(this::cancel);
        }
    }

    /** Runs on the worker; every outcome goes back to the event thread. */
    private void loadInTheBackground(Path file) {
        try {
            T result = loader.load(file);
            eventThread.execute(() -> end(() -> outcome.imported(file, result)));
        } catch (CircuitFormatException | RuntimeException problem) {
            eventThread.execute(() -> end(() -> outcome.failed(file, problem)));
        } catch (Error error) {
            // A stack overflow or an out-of-memory in a huge file must not leave the progress dialog up.
            IllegalStateException problem = new IllegalStateException(error.toString(), error);
            eventThread.execute(() -> end(() -> outcome.failed(file, problem)));
        }
    }

    private void cancel() {
        finished = true;
        hideProgress();
    }

    private void end(Runnable report) {
        if (finished) { // the user cancelled: the result is dropped
            return;
        }
        finished = true;
        hideProgress();
        report.run();
    }

    private void hideProgress() {
        stopTimer.run();
        if (progressShown) {
            progressShown = false;
            progress.hide();
        }
    }
}
