package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;

import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import java.awt.Rectangle;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * «Muéstrame dónde»: finds the page's target in the tab shown now by the editor window that owns the tutorial, says
 * why it cannot be shown when it is not on screen, and blinks an orange ring around it three times ({@value #BLINKS}
 * blinks of {@value #BLINK_MILLISECONDS} ms). Nothing moves and nothing is checked. With «Animaciones» off the ring does not
 * blink: it stays still for the same time, then goes (what carries information stays on screen, still). EDT only.
 */
final class TutorialTargets {

    static final int BLINKS = 3;
    static final int BLINK_MILLISECONDS = 700;
    /** Each blink is lit for this long and dark for the rest. */
    private static final int LIT_MILLISECONDS = 400;
    /** Above the bubbles' layer, so a ring is never hidden behind one. */
    static final Integer LAYER = JLayeredPane.PALETTE_LAYER + 60;

    private final Supplier<EditorView> view;
    private final FrameTicker ticker;
    private final LongSupplier clock;
    private final BooleanSupplier animations;
    private TutorialRing ring;
    private EditorView blinkingIn;
    private JLayeredPane layers;
    private List<JComponent> blinking = List.of();
    private long startedAt;

    /**
     * @param view       the tab the window shows now: the targets are looked for there
     * @param ticker     the frames of the blink (a Swing timer; a hand-driven one in tests)
     * @param clock      what the frames read, in milliseconds
     * @param animations whether «Animaciones» is on now
     */
    TutorialTargets(Supplier<EditorView> view, FrameTicker ticker, LongSupplier clock, BooleanSupplier animations) {
        this.view = Objects.requireNonNull(view, "view");
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.animations = Objects.requireNonNull(animations, "animations");
    }

    private static List<JComponent> shown(EditorView tab, TutorialPage page) {
        return NewsTargets.findAll(tab, page.targetId()).stream()
                .filter(target -> NewsTargets.isShown(tab, target)).toList();
    }

    /** Why the page's target cannot be shown now (the text for the button's tooltip); empty when it can. */
    Optional<String> reasonWhyNot(TutorialPage page) {
        if (!shown(view.get(), page).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(Messages.text(switch (page.targetId()) {
            case NewsTargets.PALETTE -> "tutorial.where.palette";
            case NewsTargets.TOOLBAR_SIMULATION -> "tutorial.where.toolbar";
            default -> "tutorial.where.missing";
        }));
    }

    /** Blinks the ring around the page's target; nothing when it is not on screen. Pressed again, it starts over. */
    void blink(TutorialPage page) {
        EditorView tab = view.get();
        List<JComponent> targets = shown(tab, page);
        JRootPane root = SwingUtilities.getRootPane(tab);
        stop();
        if (targets.isEmpty() || root == null) {
            return;
        }
        blinkingIn = tab;
        blinking = targets;
        layers = root.getLayeredPane();
        ring = new TutorialRing();
        layers.add(ring, LAYER);
        startedAt = clock.getAsLong();
        ticker.start(this::frame);
        frame();
    }

    private void frame() {
        long elapsed = clock.getAsLong() - startedAt;
        if (elapsed >= (long) BLINKS * BLINK_MILLISECONDS) {
            stop();
            return;
        }
        ring.setBounds(0, 0, layers.getWidth(), layers.getHeight());
        ring.show(blinking.stream().filter(target -> NewsTargets.isShown(blinkingIn, target)).map(this::boundsInLayers)
                .toList(), !animations.getAsBoolean() || elapsed % BLINK_MILLISECONDS < LIT_MILLISECONDS);
    }

    private Rectangle boundsInLayers(JComponent target) {
        return SwingUtilities.convertRectangle(target, target.getVisibleRect(), layers);
    }

    boolean isBlinking() {
        return ring != null;
    }

    private void stop() {
        ticker.stop();
        if (ring != null) {
            layers.remove(ring);
            layers.repaint();
            ring = null;
        }
        blinking = List.of();
        blinkingIn = null;
    }

    /** The window closes or the tutorial does: the ring goes. */
    void dispose() {
        stop();
    }
}
