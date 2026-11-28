package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.ai.AiServerService;
import cl.almejo.vsim.ui.app.Animations;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.WindowCommands;

import java.awt.image.BufferedImage;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * «Primeros pasos»: Ayuda ▸ «Primeros pasos» in every editor view and, to a new user, the window in the first window
 * of a run (it asks the same {@link StartupNotices} as the bubbles and the tip, and wins over them). At most one
 * tutorial per editor window ({@link WindowTutorial}), shared by its tabs. One instance per application, installed after {@link TipOfTheDayExtension} and the sheet of shortcuts, so its Ayuda item lands right
 * after «Atajos de teclado», before «Qué hay de nuevo».
 */
public final class TutorialExtension implements EditorExtension {

    /**
     * What the tutorial touches outside the view, replaceable in tests.
     *
     * @param readiness when a view's window is shown and settled
     * @param ai        whether the AI works now
     * @param displays  makes the tutorial's window of one editor window ({@link TutorialWindow} in the application)
     * @param pictures  the pictures of a page, from the look and language installed when it is asked
     * @param scenes    reads the circuit «Pruébalo» opens ({@link TutorialCircuits})
     * @param tickers   the ticker of the ring's blinks (one per editor window)
     * @param clock     what the blinks read, in milliseconds
     * @param animations whether the ring blinks (Preferencias ▸ «Animaciones»)
     */
    record Seams(WhatsNewExtension.WindowReadiness readiness, WhatsNewExtension.AiActivity ai,
                 Supplier<TutorialDisplay> displays,
                 Supplier<Function<Integer, Optional<BufferedImage>>> pictures, TutorialCircuits.Reader scenes,
                 Supplier<FrameTicker> tickers, LongSupplier clock, Predicate<AppPreferences> animations) {

        Seams {
            Objects.requireNonNull(readiness, "readiness");
            Objects.requireNonNull(ai, "ai");
            Objects.requireNonNull(displays, "displays");
            Objects.requireNonNull(pictures, "pictures");
            Objects.requireNonNull(scenes, "scenes");
            Objects.requireNonNull(tickers, "tickers");
            Objects.requireNonNull(clock, "clock");
            Objects.requireNonNull(animations, "animations");
        }
    }

    private static final int FRAME_MILLISECONDS = 16;

    private final WhatsNewExtension whatsNew;
    private final Seams seams;
    /** The tutorial of each window, by the window's commands (one object per window, shared by its tabs). */
    private final Map<WindowCommands, WindowTutorial> tutorials = new IdentityHashMap<>();

    /** The real thing: the window settling after it shows, the application's AI server, the tutorial's own window. */
    public TutorialExtension(WhatsNewExtension whatsNew, AiServerService aiServer) {
        this(whatsNew, new Seams(new SettledWindow(), WhatsNewExtension.AiActivity.of(aiServer), TutorialWindow::new,
                TutorialPictures::ofInstalledLook, TutorialCircuits::read, () -> FrameTicker.swing(FRAME_MILLISECONDS),
                System::currentTimeMillis, Animations::enabled));
    }

    TutorialExtension(WhatsNewExtension whatsNew, Seams seams) {
        this.whatsNew = Objects.requireNonNull(whatsNew, "whatsNew");
        this.seams = Objects.requireNonNull(seams, "seams");
    }

    @Override
    public Runnable install(EditorView view) {
        WindowCommands window = view.windowCommands();
        WindowTutorial tutorial = tutorials.computeIfAbsent(window,
                key -> new WindowTutorial(seams, () -> tutorials.remove(key)));
        TutorialFeatures features = new TutorialFeatures(view, seams,
                whatsNew.noticesFor(view.services().preferences()), tutorial);
        return features::dispose;
    }
}
