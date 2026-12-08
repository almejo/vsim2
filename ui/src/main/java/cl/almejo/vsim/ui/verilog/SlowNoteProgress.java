package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.ui.importreport.Delayer;
import cl.almejo.vsim.ui.importreport.ImportJob;

/**
 * A progress dialog that, when it has been up for {@code delayMilliseconds}, adds a line under its text (the first run
 * of a Yosys installation takes a couple of minutes and the user should know it is not stuck); hiding the dialog
 * cancels the line.
 */
final class SlowNoteProgress implements ImportJob.Progress {

    private final ImportJob.Progress dialog;
    private final Delayer delayer;
    private final long delayMilliseconds;
    private final String note;
    private Runnable stopTimer = () -> { };

    SlowNoteProgress(ImportJob.Progress dialog, Delayer delayer, long delayMilliseconds, String note) {
        this.dialog = dialog;
        this.delayer = delayer;
        this.delayMilliseconds = delayMilliseconds;
        this.note = note;
    }

    @Override
    public void show(Runnable cancel) {
        dialog.show(cancel);
        stopTimer = delayer.after(delayMilliseconds, () -> dialog.note(note));
    }

    @Override
    public void hide() {
        stopTimer.run();
        dialog.hide();
    }
}
