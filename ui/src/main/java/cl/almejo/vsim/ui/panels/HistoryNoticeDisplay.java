package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.ui.canvas.FrameTicker;

import javax.swing.JComponent;
import java.time.Duration;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Says a notice of «volver atrás» (the history cleared and why, its future discarded) where it cannot be missed: as
 * an important notice of the status bar, which the selection and the hover hint do not push out for its seconds, and
 * as a banner at the top centre of the circuit area ({@link CanvasNotice}: it fades in and out, takes no focus and
 * reads its colours from the theme when it paints) for the same four seconds. A circuit not on screen (another tab)
 * says it in its status bar only. One per view (its {@code historyNotices()}), shared by everything that says something
 * about the history (the rewinds, the drag of the waveforms), so a newer notice takes the place of the one still shown.
 * EDT only.
 */
public final class HistoryNoticeDisplay {

    private static final Duration BANNER_DURATION = Duration.ofMillis(StatusBar.NOTICE_MILLISECONDS);
    private static final int FRAME_MILLISECONDS = 16;
    private static final Runnable NOTHING_TO_HIDE = () -> { };

    private final StatusBar statusBar;
    private final Supplier<JComponent> area;
    private final BooleanSupplier areaShown;
    private final Supplier<FrameTicker> tickers;
    private final LongSupplier clock;
    private final BooleanSupplier fade;
    private Runnable hideBanner = NOTHING_TO_HIDE;

    /** One whose banners move with Swing timers and the system clock, over {@code area} while it is on screen. */
    public HistoryNoticeDisplay(StatusBar statusBar, Supplier<JComponent> area, BooleanSupplier fade) {
        this(statusBar, area, () -> area.get().isShowing(), () -> FrameTicker.swing(FRAME_MILLISECONDS),
                System::currentTimeMillis, fade);
    }

    /**
     * @param area      the circuit area the banner sits over, asked for each one (a machine's diagram shows there too)
     * @param areaShown whether the area is on screen now
     * @param tickers   a fresh ticker for each banner
     * @param clock     what the banner's frames read, in milliseconds
     * @param fade      asked at every frame: whether the banner fades (animations on)
     */
    HistoryNoticeDisplay(StatusBar statusBar, Supplier<JComponent> area, BooleanSupplier areaShown,
                         Supplier<FrameTicker> tickers, LongSupplier clock, BooleanSupplier fade) {
        this.statusBar = Objects.requireNonNull(statusBar, "statusBar");
        this.area = Objects.requireNonNull(area, "area");
        this.areaShown = Objects.requireNonNull(areaShown, "areaShown");
        this.tickers = Objects.requireNonNull(tickers, "tickers");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.fade = Objects.requireNonNull(fade, "fade");
    }

    /** Says {@code text} in the status bar and, while the circuit is on screen, as a banner over it. */
    public void show(String text) {
        statusBar.showImportantNotice(text);
        hideBanner.run();
        hideBanner = areaShown.getAsBoolean()
                ? CanvasNotice.show(area.get(), text, CanvasNotice.Position.TOP, BANNER_DURATION, tickers.get(),
                        clock, fade)
                : NOTHING_TO_HIDE;
    }

    /** Takes a banner still shown away: each feature that uses it does so when the view goes; twice is once. */
    public void dispose() {
        hideBanner.run();
        hideBanner = NOTHING_TO_HIDE;
    }
}
