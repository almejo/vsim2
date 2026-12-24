package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.background.ShownOnScreen;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.sound.PcmSink;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

import javax.swing.SwingUtilities;

/**
 * Gives every editor view the «Sonido Game Boy»'s rows in «Propiedades» (scopes, listening controls, registers) and
 * makes the circuit play its sound while a canvas of any of its views is on screen ({@link GameBoySoundSharing}),
 * which is what «only the active tab's circuit plays» means.
 */
public final class GameBoySoundExtension implements EditorExtension {

    private final GameBoySoundSharing sharing;

    public GameBoySoundExtension(PcmSink sink) {
        this.sharing = new GameBoySoundSharing(sink, SwingUtilities::invokeLater);
    }

    @Override
    public Runnable install(EditorView view) {
        GameBoySoundSharing.Seat seat = sharing.join(view.openDocument());
        Teardown teardown = new Teardown();
        teardown.add(seat::leave);
        teardown.add(view.forEachPane(canvas -> watch(canvas, seat)));
        teardown.add(view.labelFeatures().properties().addComponentRows(new GameBoySoundRows(view.openDocument(),
                () -> view.services().appearance().scheme(), OpenDocument::latestSnapshot)));
        return teardown::run;
    }

    private static Runnable watch(CircuitCanvas canvas, GameBoySoundSharing.Seat seat) {
        return ShownOnScreen.watch(canvas, shown -> seat.shown(canvas, shown));
    }
}
