package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.Accessibles;
import cl.almejo.vsim.ui.panels.CardLook;
import cl.almejo.vsim.ui.panels.MouseClicks;
import cl.almejo.vsim.ui.panels.VerticalScrollPanel;
import cl.almejo.vsim.ui.window.EditorView;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.accessibility.AccessibleContext;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * The page of «Primeros pasos» in the right panel: the step bar, the page's picture (a click shows it large), the
 * title and text (its {@code {…}} keys as the user's real keys), «◎ Muéstrame dónde» and «▸ Pruébalo con este
 * circuito», then «Saltar» and «‹ Anterior» / «Siguiente ›» («Empezar» on the last page). Everything takes the
 * panel's width and wraps in it (the picture keeps its aspect), and a short window scrolls it up and down. ← and →
 * change page while the focus is inside the page; Enter presses the focused button; Esc does nothing here (in a panel
 * it would end the tutorial by accident). It only calls its {@link Handlers}; pages pass as numbers from 1. Everything
 * scales with the interface size. The right panel's header says the step ({@link #headerTitle()}).
 */
final class TutorialPanel extends VerticalScrollPanel {

    /**
     * What the buttons do: end the tutorial, point at the page's target, open the page's circuit, show the page's
     * picture large; and who hears that a page shows (also the first) and that the look or the interface size changed.
     */
    record Handlers(Runnable close, IntConsumer showWhere, IntConsumer tryIt, IntConsumer enlarge,
                    Runnable pageShown, Runnable lookChanged) {

        Handlers {
            Objects.requireNonNull(close, "close");
            Objects.requireNonNull(showWhere, "showWhere");
            Objects.requireNonNull(tryIt, "tryIt");
            Objects.requireNonNull(enlarge, "enlarge");
            Objects.requireNonNull(pageShown, "pageShown");
            Objects.requireNonNull(lookChanged, "lookChanged");
        }
    }

    /** The width the right panel takes while the tutorial lasts, before scaling (wider when the user had it wider). */
    private static final int PANEL_WIDTH = 340;
    private static final int GAP = 8;
    private static final int SIDE_PADDING = 10;
    private static final float TITLE_GROWTH = 2f;
    /** The default button's colours, read from the theme by FlatLaf. */
    private static final String PRIMARY_STYLE = "background: $Button.default.background;"
            + " foreground: $Button.default.foreground; borderColor: $Button.default.borderColor;"
            + " hoverBackground: $Button.default.hoverBackground; pressedBackground: $Button.default.pressedBackground;"
            + " focusedBorderColor: $Button.default.focusedBorderColor";
    /** The names of the page's key actions (not bundle keys). */
    private static final String PRESS = "press";
    private static final String NEXT_PAGE = "nextPage";
    private static final String PREVIOUS_PAGE = "previousPage";

    private final Supplier<EditorView> view;
    private final Handlers handlers;
    private final PicturePane picture;
    private final StepBar steps;
    private final FlowTextView title = new FlowTextView(TutorialPanel::titleFont, this::columnWidth,
            this::revalidate);
    private final FlowTextView text = new FlowTextView(CardLook::textFont, this::columnWidth, this::revalidate);
    private final JButton showWhereButton = new JButton(Messages.text("tutorial.showWhere"));
    private final JButton tryButton = new JButton(Messages.text("tutorial.tryIt"));
    private final JButton skipButton = new JButton(Messages.text("tutorial.skip"));
    private final JButton backButton = new JButton(Messages.text("tutorial.back"));
    private final JButton primaryButton = new JButton();
    private final TutorialPager pager = new TutorialPager(TutorialPages.ALL.size());
    /** The column width the titles' and texts' heights were last measured in (-1: measure at the next layout). */
    private int measuredWidth = -1;

    /**
     * @param view     the tab the window shows now, whose keys the texts show
     * @param pictures the picture of a page (from 1), if there is one; read at every paint
     */
    TutorialPanel(Supplier<EditorView> view, Handlers handlers, IntFunction<Optional<BufferedImage>> pictures) {
        super(new MigLayout(), false);
        this.view = Objects.requireNonNull(view, "view");
        this.handlers = Objects.requireNonNull(handlers, "handlers");
        this.picture = new PicturePane(Objects.requireNonNull(pictures, "pictures"), this::columnWidth,
                this::enlarge);
        this.steps = new StepBar(TutorialPages.ALL.size(), this::showPage);
        skipButton.putClientProperty("JButton.buttonType", "borderless");
        // «Siguiente ›» and «Empezar» look like a dialog's default button: the editor's window has none to give them
        // that look; FlatLaf resolves the colours again whenever the theme changes
        primaryButton.putClientProperty("FlatLaf.style", PRIMARY_STYLE);
        showWhereButton.addActionListener(event -> handlers.showWhere().accept(pager.page()));
        tryButton.addActionListener(event -> handlers.tryIt().accept(pager.page()));
        skipButton.addActionListener(event -> handlers.close().run());
        backButton.addActionListener(event -> previousPage());
        primaryButton.addActionListener(event -> primary());
        add(steps, "growx, wmin 0");
        add(picture, "growx, wmin 0");
        add(title, "growx, wmin 0");
        add(text, "growx, wmin 0");
        add(showWhereButton, "wmin 0");
        add(tryButton, "wmin 0");
        add(skipButton);
        add(backButton, "pushx, align right, wmin 0");
        add(primaryButton, "wmin 0");
        applyTheInterfaceSize();
        bindKeys();
        render();
    }

    /** How wide the right panel is made while the tutorial lasts, in pixels now. */
    static int preferredPanelWidth() {
        return UIScale.scale(PANEL_WIDTH);
    }

    /** The gaps, which follow the interface size; the heights are measured again at the next layout. */
    private void applyTheInterfaceSize() {
        int gap = UIScale.scale(GAP);
        MigLayout layout = (MigLayout) getLayout();
        layout.setLayoutConstraints("wrap 1, insets 0, gap 0 " + gap);
        layout.setColumnConstraints("[grow, fill]");
        layout.setComponentConstraints(skipButton, "split 3, wmin 0, gaptop " + gap);
        measuredWidth = -1;
    }

    /** Room around the page, scaled: the right panel header's on the sides. */
    @Override
    public Insets getInsets() {
        int gap = UIScale.scale(GAP);
        int side = UIScale.scale(SIDE_PADDING);
        return new Insets(gap, side, gap, side);
    }

    /** The width everything takes: the panel's, less its padding; before the panel is laid out, the panel's own. */
    int columnWidth() {
        Insets insets = getInsets();
        int width = getWidth() > 0 ? getWidth() : preferredPanelWidth();
        return Math.max(1, width - insets.left - insets.right);
    }

    /**
     * In a new width (or a new interface size) the title and the text are made as tall as the longest page's, so the
     * buttons stay in place from page to page.
     */
    @Override
    public void doLayout() {
        int width = columnWidth();
        if (width != measuredWidth) {
            measuredWidth = width;
            title.setMinimumHeight(tallest(TutorialPage::titleKey, title));
            text.setMinimumHeight(tallest(TutorialPage::textKey, text));
        }
        super.doLayout();
    }

    /** The title's font: a card title's. Read at every use. */
    private static Font titleFont() {
        return CardLook.titleFont(TITLE_GROWTH);
    }

    /** The look or the interface size changed: once every component has its new fonts, the gaps follow. */
    @Override
    public void updateUI() {
        super.updateUI();
        if (title != null) { // JPanel's constructor calls this before the fields exist
            handlers.lookChanged().run();
            SwingUtilities.invokeLater(() -> {
                applyTheInterfaceSize();
                revalidate();
            });
        }
    }

    /** The height in {@code shown} of the longest of the pages' texts that {@code key} names. */
    private int tallest(Function<TutorialPage, String> key, FlowTextView shown) {
        int tallest = 0;
        for (TutorialPage each : TutorialPages.ALL) {
            tallest = Math.max(tallest, shown.heightOf(textOf(key.apply(each))));
        }
        return tallest;
    }

    private FlowText textOf(String key) {
        return new FlowText(TipKeys.items(Messages.text(key), view.get()));
    }

    /**
     * → and ← while the focus is anywhere inside the page; Enter on each button presses it (FlatLaf's buttons only
     * take the space bar, and the editor's window has no default button).
     */
    private void bindKeys() {
        bind(KeyEvent.VK_RIGHT, NEXT_PAGE, this::nextPage);
        bind(KeyEvent.VK_LEFT, PREVIOUS_PAGE, this::previousPage);
        for (AbstractButton button : List.of(showWhereButton, tryButton, skipButton, backButton, primaryButton)) {
            button.getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), PRESS);
            button.getActionMap().put(PRESS, Actions.unnamed(() -> button.doClick(0)));
        }
    }

    private void bind(int keyCode, String name, Runnable action) {
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(keyCode, 0), name);
        getActionMap().put(name, Actions.unnamed(action));
    }

    /** «Siguiente ›»: the next page; «Empezar» on the last one ends the tutorial. */
    private void primary() {
        if (pager.primaryCloses()) {
            handlers.close().run();
        } else {
            nextPage();
        }
    }

    private void nextPage() {
        if (pager.next()) {
            render();
        }
    }

    private void previousPage() {
        if (pager.previous()) {
            render();
        }
    }

    /** What a click on the picture does: shows the page's picture large. */
    void enlarge() {
        handlers.enlarge().accept(pager.page());
    }

    /** The page now shown, from 1. */
    int page() {
        return pager.page();
    }

    /** The right panel's header: «Primeros pasos · n de N». */
    String headerTitle() {
        return Messages.format("tutorial.windowTitle", pager.page(), TutorialPages.ALL.size());
    }

    /** Shows {@code requested} (from 1); a page that does not exist changes nothing. */
    void showPage(int requested) {
        if (pager.show(requested)) {
            render();
        }
    }

    /** Shows the page the pager is on, with the keys read again. */
    private void render() {
        int page = pager.page();
        TutorialPage shown = TutorialPages.of(page);
        title.show(textOf(shown.titleKey()));
        text.show(textOf(shown.textKey()));
        steps.setCurrent(page);
        backButton.setEnabled(pager.canGoBack());
        primaryButton.setText(Messages.text(pager.primaryCloses() ? "tutorial.start" : "tutorial.next"));
        picture.show(page);
        handlers.pageShown().run();
        revalidate();
        repaint();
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

    /** «Siguiente ›» / «Empezar»: what the page gives the focus to when it is shown. */
    JButton primaryButton() {
        return primaryButton;
    }

    // --- what tests read ---

    String titleText() {
        return Messages.text(TutorialPages.of(pager.page()).titleKey());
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
     * The page's picture, the column's width and the pictures' aspect, drawn scaled with a good interpolation; an
     * empty box when there is none. A click, or Enter or the space bar while it has the focus (a focus ring shows
     * it), shows it large; a screen reader reads it as a button named «Imagen de la página n».
     */
    private static final class PicturePane extends JLabel {

        private final IntFunction<Optional<BufferedImage>> pictures;
        private final IntSupplier width;
        private final ScaledPicture scaled = new ScaledPicture();
        private final Runnable clicked;
        private int shownPage = 1;

        PicturePane(IntFunction<Optional<BufferedImage>> pictures, IntSupplier width, Runnable clicked) {
            this.pictures = pictures;
            this.width = width;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            this.clicked = clicked;
            setToolTipText(Messages.text("tutorial.enlarge"));
            addMouseListener(MouseClicks.onLeftClick(clicked));
            Accessibles.pressWithKeys(this, clicked);
        }

        @Override
        public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = Accessibles.pushButton(this, clicked);
            }
            return accessibleContext;
        }

        void show(int page) {
            shownPage = page;
            getAccessibleContext().setAccessibleName(Messages.format("tutorial.picture", page));
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            int boxWidth = width.getAsInt();
            return new Dimension(boxWidth,
                    Math.round(boxWidth * (float) TutorialPictures.HEIGHT / TutorialPictures.WIDTH));
        }

        @Override
        public Dimension getMinimumSize() {
            return new Dimension(0, getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                Optional<BufferedImage> image = pictures.apply(shownPage);
                if (image.isPresent()) {
                    scaled.paint(painter, image.get(), getWidth(), getHeight());
                }
                painter.setColor(TipPicture.borderColour());
                painter.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
                Accessibles.paintFocusRing(painter, this);
            } finally {
                painter.dispose();
            }
        }
    }
}
