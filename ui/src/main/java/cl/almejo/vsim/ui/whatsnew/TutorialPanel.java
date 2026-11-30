package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.CardLook;
import cl.almejo.vsim.ui.window.EditorView;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * The content of the «Primeros pasos» window (on the welcome, a compact message with no picture): the page's picture,
 * the step bar, the title and text (its {@code {…}} keys as the user's real keys), «◎ Muéstrame dónde» and «▸ Pruébalo con este circuito», then «Saltar» and
 * «‹ Anterior» / «Siguiente ›» («Empezar» on the last page). → and ← change page, Enter is the primary button and Esc
 * is «Saltar», while a button of the panel has the focus. It only calls its {@link Handlers}; pages pass as numbers
 * from 1. Everything scales with the interface size. A panel of its own so it can be tested without a window.
 */
final class TutorialPanel extends JPanel {

    /**
     * What the buttons do: close the tutorial, point at the page's target, open the page's circuit, and tell that the
     * user has seen the tutorial (on «Empezar» and «No volver a mostrar» of the welcome).
     */
    record Handlers(Runnable close, IntConsumer showWhere, IntConsumer tryIt, Runnable seen) {

        Handlers {
            Objects.requireNonNull(close, "close");
            Objects.requireNonNull(showWhere, "showWhere");
            Objects.requireNonNull(tryIt, "tryIt");
            Objects.requireNonNull(seen, "seen");
        }

        /** Handlers of a tutorial with no welcome: there is nothing to tell about it. */
        Handlers(Runnable close, IntConsumer showWhere, IntConsumer tryIt) {
            this(close, showWhere, tryIt, () -> { });
        }
    }

    /** The picture's width, scaled; its height keeps the aspect of the generated pictures. */
    private static final int PICTURE_WIDTH = 560;
    private static final int GAP = 8;
    private static final float TITLE_GROWTH = 2f;
    /** The welcome is a compact message: a narrower column, a heading 1.6 times the label font, a text 1.1 times. */
    private static final int WELCOME_WIDTH = 420;
    private static final float WELCOME_HEADING = 1.6f;
    private static final float WELCOME_BODY = 1.1f;
    private static final String WELCOME_TEXT = "tutorial.welcome.text";

    private final Supplier<EditorView> view;
    private final Handlers handlers;
    private final PicturePane picture;
    private final StepBar steps;
    private final JLabel title = new JLabel() {
        @Override
        public Font getFont() {
            return headingFont(); // read now: the interface size changes live
        }
    };
    private final FlowTextView text = new FlowTextView(this::bodyFont,
            () -> UIScale.scale(columnWidth()), this::textHeightChanged);
    private final JButton showWhereButton = new JButton(Messages.text("tutorial.showWhere"));
    private final JButton tryButton = new JButton(Messages.text("tutorial.tryIt"));
    private final JButton skipButton = new JButton(Messages.text("tutorial.skip"));
    private final JButton backButton = new JButton(Messages.text("tutorial.back"));
    private final JButton primaryButton = new JButton();
    private final TutorialPager pager;
    private IntConsumer pageShown = shownPage -> { };
    /** Whether the layout was last made for the welcome (null before the first time). */
    private Boolean laidOutForWelcome;
    private Runnable sizeChanged = () -> { };

    /**
     * @param view     the tab the window shows now, whose keys the texts show
     * @param pictures the picture of a page (from 1), if there is one; read at every paint
     * @param welcome  whether it starts on the welcome (the tutorial that comes by itself) instead of on page 1
     */
    TutorialPanel(Supplier<EditorView> view, Handlers handlers, IntFunction<Optional<BufferedImage>> pictures,
                  boolean welcome) {
        this.pager = welcome ? TutorialPager.withWelcome(TutorialPages.ALL.size())
                : new TutorialPager(TutorialPages.ALL.size());
        this.view = Objects.requireNonNull(view, "view");
        this.handlers = Objects.requireNonNull(handlers, "handlers");
        this.picture = new PicturePane(Objects.requireNonNull(pictures, "pictures"));
        this.steps = new StepBar(TutorialPages.ALL.size(), this::showPage);
        setLayout(new MigLayout());
        skipButton.putClientProperty("JButton.buttonType", "borderless");
        showWhereButton.addActionListener(event -> handlers.showWhere().accept(pager.page()));
        tryButton.addActionListener(event -> handlers.tryIt().accept(pager.page()));
        skipButton.addActionListener(event -> skipOrNeverAgain());
        backButton.addActionListener(event -> backOrLater());
        primaryButton.addActionListener(event -> primary());
        add(picture);
        add(steps, "growx");
        add(title);
        add(text);
        add(showWhereButton, "split 2");
        add(tryButton);
        add(skipButton);
        add(backButton, "pushx, align right");
        add(primaryButton);
        applyTheInterfaceSize();
        bindKeys();
        render();
    }

    /**
     * The sizes that follow the interface size: the picture's and the text's width, the gaps, and the text's height
     * (the longest page's), measured again in the fonts of now.
     */
    private void applyTheInterfaceSize() {
        boolean welcome = pager.onWelcome();
        laidOutForWelcome = welcome;
        int width = UIScale.scale(columnWidth());
        int gap = UIScale.scale(GAP);
        MigLayout layout = (MigLayout) getLayout();
        // hidemode 3: what is hidden (the picture and step bar of the welcome) takes no room
        layout.setLayoutConstraints("wrap 1, hidemode 3, insets " + (welcome ? 4 : 2) * gap + ", gap 0 "
                + (welcome ? 2 : 1) * gap);
        layout.setColumnConstraints(welcome ? "[" + width + "::]" : "[" + width + "!]");
        layout.setComponentConstraints(picture, "w " + width + "!, h " + picture.getPreferredSize().height + "!");
        layout.setComponentConstraints(text, welcome ? "growx" : "w " + width + "!");
        layout.setComponentConstraints(skipButton, "split 3, gaptop " + (welcome ? 2 : 1) * gap);
        text.setMinimumHeight(welcome ? text.heightOf(textOf(WELCOME_TEXT)) : tallestText());
    }

    /** Whether the welcome is shown (a label asks for its font while the panel is still being built: no, then). */
    private boolean welcomeShown() {
        return pager != null && pager.onWelcome();
    }

    /** The column's width before scaling: the picture's on a step page, the compact message's on the welcome. */
    private int columnWidth() {
        return welcomeShown() ? WELCOME_WIDTH : PICTURE_WIDTH;
    }

    /** The heading font: the label font bold, 1.6 times on the welcome, else a card title's. Read at every use. */
    Font headingFont() {
        if (welcomeShown()) {
            Font label = CardLook.textFont();
            return label.deriveFont(Font.BOLD, label.getSize2D() * WELCOME_HEADING);
        }
        return CardLook.titleFont(TITLE_GROWTH);
    }

    /** The text's font: the label font, 1.1 times on the welcome. Read at every use. */
    Font bodyFont() {
        Font label = CardLook.textFont();
        return welcomeShown() ? label.deriveFont(label.getSize2D() * WELCOME_BODY) : label;
    }

    /**
     * The look or the interface size changed (FlatLaf updates every window): once every component has its new fonts,
     * the sizes are measured again and the window is asked to fit them.
     */
    @Override
    public void updateUI() {
        super.updateUI();
        if (pager != null) { // JPanel's constructor calls this before the fields exist
            SwingUtilities.invokeLater(() -> {
                applyTheInterfaceSize();
                textHeightChanged();
            });
        }
    }

    /** The text took another height than measured (a scaled screen wraps a word otherwise): the window fits it. */
    private void textHeightChanged() {
        revalidate();
        sizeChanged.run();
    }

    /** {@code listener} hears when the panel needs another size (its window packs it again). */
    void whenSizeChanges(Runnable listener) {
        this.sizeChanged = Objects.requireNonNull(listener, "listener");
    }

    /** The height of the longest page text, so the window keeps its size from page to page. */
    private int tallestText() {
        int tallest = 0;
        for (TutorialPage each : TutorialPages.ALL) {
            tallest = Math.max(tallest, text.heightOf(textOf(each.textKey())));
        }
        return tallest;
    }

    private FlowText textOf(String key) {
        return new FlowText(TipKeys.items(Messages.text(key), view.get()));
    }

    private void bindKeys() {
        bind(KeyEvent.VK_RIGHT, "tutorial.next", () -> showPage(pager.page() + 1));
        bind(KeyEvent.VK_LEFT, "tutorial.previous", () -> showPage(pager.page() - 1));
        bind(KeyEvent.VK_ENTER, "tutorial.primary", this::primary);
        bind(KeyEvent.VK_ESCAPE, "tutorial.skip", () -> handlers.close().run());
    }

    private void bind(int keyCode, String name, Runnable action) {
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(keyCode, 0), name);
        getActionMap().put(name, Actions.unnamed(action));
    }

    /** «Saltar» closes; «No volver a mostrar» on the welcome also says the tutorial was seen, then closes. */
    private void skipOrNeverAgain() {
        if (pager.onWelcome()) {
            handlers.seen().run();
        }
        handlers.close().run();
    }

    /** «‹ Anterior» goes back a page; «Más tarde» on the welcome closes, the tutorial not seen. */
    private void backOrLater() {
        if (pager.onWelcome()) {
            handlers.close().run();
        } else {
            showPage(pager.page() - 1);
        }
    }

    /** «Siguiente ›»: the next page; «Empezar» on the last one closes; «Empezar ›» on the welcome starts. */
    private void primary() {
        if (pager.onWelcome()) {
            pager.start();
            handlers.seen().run();
            render();
        } else if (pager.primaryCloses()) {
            handlers.close().run();
        } else {
            showPage(pager.page() + 1);
        }
    }

    /** The page now shown, from 1 ({@link TutorialPager#WELCOME} on the welcome). */
    int page() {
        return pager.page();
    }

    /** Whether the welcome is shown. */
    boolean onWelcome() {
        return pager.onWelcome();
    }

    /** The window's title: «Bienvenido a VSim» on the welcome, else «Primeros pasos · n de N». */
    String windowTitle() {
        if (pager.onWelcome()) {
            return Messages.text("tutorial.welcome.title");
        }
        return Messages.format("tutorial.windowTitle", pager.page(), TutorialPages.ALL.size());
    }

    /** Shows {@code requested} (from 1); a page that does not exist, or any while the welcome shows, changes nothing. */
    void showPage(int requested) {
        if (pager.show(requested)) {
            render();
        }
    }

    /** Shows what the pager is on: the welcome or a page, with the keys read again. */
    private void render() {
        boolean welcome = pager.onWelcome();
        int page = pager.page();
        if (welcome) {
            title.setText(Messages.text("tutorial.welcome.title"));
            text.show(textOf(WELCOME_TEXT));
        } else {
            TutorialPage shown = TutorialPages.of(page);
            title.setText(Messages.text(shown.titleKey()));
            text.show(textOf(shown.textKey()));
            steps.setCurrent(page);
        }
        boolean layoutChanged = laidOutForWelcome == null || laidOutForWelcome != welcome;
        if (layoutChanged) {
            applyTheInterfaceSize(); // the welcome and the pages are not the same layout
        }
        picture.setVisible(!welcome);
        steps.setVisible(!welcome);
        showWhereButton.setVisible(!welcome);
        tryButton.setVisible(!welcome);
        skipButton.setText(Messages.text(welcome ? "tutorial.welcome.never" : "tutorial.skip"));
        backButton.setText(Messages.text(welcome ? "tutorial.welcome.later" : "tutorial.back"));
        backButton.setEnabled(welcome || pager.canGoBack());
        primaryButton.setText(Messages.text(primaryKey(welcome)));
        if (!welcome) {
            picture.show(page);
        }
        pageShown.accept(page);
        revalidate();
        repaint();
        if (layoutChanged) {
            sizeChanged.run(); // the window fits the new layout, once what it shows is visible again
        }
    }

    private String primaryKey(boolean welcome) {
        if (welcome) {
            return "tutorial.welcome.start";
        }
        return pager.primaryCloses() ? "tutorial.start" : "tutorial.next";
    }

    /** {@code listener} hears every page shown from now on (the window refreshes what depends on the page). */
    void whenPageShown(IntConsumer listener) {
        this.pageShown = Objects.requireNonNull(listener, "listener");
    }

    /** Enables or disables «Muéstrame dónde»; {@code reason} (may be null) is its tooltip, why it is off. */
    void setShowWhereState(boolean enabled, String reason) {
        showWhereButton.setEnabled(enabled);
        showWhereButton.setToolTipText(reason);
    }

    /** Enables or disables «Pruébalo»; {@code reason} (may be null) is its tooltip, why it is off. */
    void setTryState(boolean enabled, String reason) {
        tryButton.setEnabled(enabled);
        tryButton.setToolTipText(reason);
    }

    /** What the window does when its close box is pressed: the same as «Saltar». */
    void skip() {
        handlers.close().run();
    }

    /** The tab the window shows now: the window that owns the tutorial's window is its own. */
    EditorView view() {
        return view.get();
    }

    /** The button Enter presses: the window makes it its default button. */
    JButton primaryButton() {
        return primaryButton;
    }

    // --- what tests read ---

    String titleText() {
        return title.getText();
    }

    List<FlowText.Item> textItems() {
        return text.flow().items();
    }

    StepBar steps() {
        return steps;
    }

    JComponent pictureBox() {
        return picture;
    }

    AbstractButton backButton() {
        return backButton;
    }

    AbstractButton skipButton() {
        return skipButton;
    }

    AbstractButton showWhereButton() {
        return showWhereButton;
    }

    AbstractButton tryButton() {
        return tryButton;
    }

    /**
     * The page's picture, drawn scaled to the box with a good interpolation; an empty box when there is none. A label
     * (with neither text nor icon) so screen readers read its name, «Imagen de la página n».
     */
    private static final class PicturePane extends JLabel {

        private final IntFunction<Optional<BufferedImage>> pictures;
        private int shownPage = 1;
        /** The picture shrunk to the box, kept while the picture and the box stay the same. */
        private BufferedImage scaled;
        private BufferedImage scaledFrom;

        PicturePane(IntFunction<Optional<BufferedImage>> pictures) {
            this.pictures = pictures;
        }

        void show(int page) {
            shownPage = page;
            getAccessibleContext().setAccessibleName(Messages.format("tutorial.picture", page));
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            int width = UIScale.scale(PICTURE_WIDTH);
            return new Dimension(width, Math.round(width * (float) TutorialPictures.HEIGHT / TutorialPictures.WIDTH));
        }

        /** {@code image} shrunk to the box in the screen's pixels (twice the box on a screen scaled 200 %). */
        private BufferedImage scaledFor(BufferedImage image, Graphics2D painter) {
            AffineTransform screen = painter.getTransform();
            int width = (int) Math.round(getWidth() * screen.getScaleX());
            int height = (int) Math.round(getHeight() * screen.getScaleY());
            if (scaled == null || scaledFrom != image || scaled.getWidth() != width || scaled.getHeight() != height) {
                scaled = TutorialPictures.scaled(image, Math.max(1, width), Math.max(1, height));
                scaledFrom = image;
            }
            return scaled;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                Optional<BufferedImage> image = pictures.apply(shownPage);
                if (image.isPresent()) {
                    painter.drawImage(scaledFor(image.get(), painter), 0, 0, getWidth(), getHeight(), null);
                }
                painter.setColor(TipPicture.borderColour());
                painter.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
            } finally {
                painter.dispose();
            }
        }
    }
}
