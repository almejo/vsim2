package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.ai.AiServerService;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * «Primeros pasos»: Ayuda ▸ «Primeros pasos» in every editor view and, to a new user, the window in the first window
 * of a run (it asks the same {@link StartupNotices} as the bubbles and the tip, and wins over them). One instance per
 * application, installed after {@link TipOfTheDayExtension} and the sheet of shortcuts, so its Ayuda item lands right
 * after «Atajos de teclado», before «Qué hay de nuevo».
 */
public final class TutorialExtension implements EditorExtension {

    /**
     * What the tutorial touches outside the view, replaceable in tests.
     *
     * @param readiness when a view's window is shown and settled
     * @param ai        whether the AI works now
     * @param displays  makes the window of one view ({@link TutorialWindow} in the application)
     * @param pictures  the pictures of a page, from the look and language installed when it is asked
     */
    record Seams(WhatsNewExtension.WindowReadiness readiness, WhatsNewExtension.AiActivity ai,
                 Supplier<TutorialDisplay> displays,
                 Supplier<Function<Integer, Optional<BufferedImage>>> pictures) {

        Seams {
            Objects.requireNonNull(readiness, "readiness");
            Objects.requireNonNull(ai, "ai");
            Objects.requireNonNull(displays, "displays");
            Objects.requireNonNull(pictures, "pictures");
        }
    }

    private final WhatsNewExtension whatsNew;
    private final Seams seams;

    /** The real thing: the window settling after it shows, the application's AI server, the tutorial's own window. */
    public TutorialExtension(WhatsNewExtension whatsNew, AiServerService aiServer) {
        this(whatsNew, new Seams(new SettledWindow(), WhatsNewExtension.AiActivity.of(aiServer), TutorialWindow::new,
                TutorialPictures::ofInstalledLook));
    }

    TutorialExtension(WhatsNewExtension whatsNew, Seams seams) {
        this.whatsNew = Objects.requireNonNull(whatsNew, "whatsNew");
        this.seams = Objects.requireNonNull(seams, "seams");
    }

    @Override
    public Runnable install(EditorView view) {
        TutorialFeatures features = new TutorialFeatures(view, seams,
                whatsNew.noticesFor(view.services().preferences()));
        return features::dispose;
    }
}
