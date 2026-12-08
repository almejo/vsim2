package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.CardLook;
import cl.almejo.vsim.ui.window.EditorView;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Font;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The welcome of «Primeros pasos», the question before it starts: a compact message with no picture (a heading 1.6
 * times the label font, a text 1.1 times) and «No volver a mostrar», «Más tarde» and «Empezar ›». It only calls its
 * {@link Handlers}; its dialog ({@link WelcomeWindow}) makes «Empezar ›» the default button and its close box and Esc
 * «Más tarde». Everything scales with the interface size. A panel of its own so it can be tested without a window.
 */
final class TutorialWelcome extends JPanel {

    /** What the answers do: start the tutorial in the right panel, ask again at the next start, never ask again. */
    record Handlers(Runnable start, Runnable later, Runnable never) {

        Handlers {
            Objects.requireNonNull(start, "start");
            Objects.requireNonNull(later, "later");
            Objects.requireNonNull(never, "never");
        }
    }

    private static final int WIDTH = 420;
    private static final int GAP = 8;
    private static final float HEADING_GROWTH = 1.6f;
    private static final float BODY_GROWTH = 1.1f;
    private static final String TEXT_KEY = "tutorial.welcome.text";

    private final Supplier<EditorView> view;
    private final Handlers handlers;
    private final JLabel heading = new JLabel(Messages.text("tutorial.welcome.title")) {
        @Override
        public Font getFont() {
            return headingFont(); // read now: the interface size changes live
        }
    };
    private final FlowTextView text = new FlowTextView(this::bodyFont, () -> UIScale.scale(WIDTH), this::sizeChanged);
    private final JButton neverButton = new JButton(Messages.text("tutorial.welcome.never"));
    private final JButton laterButton = new JButton(Messages.text("tutorial.welcome.later"));
    private final JButton startButton = new JButton(Messages.text("tutorial.welcome.start"));
    private Runnable sizeChanged = () -> { };

    /** @param view the tab the window shows now, whose keys the text shows */
    TutorialWelcome(Supplier<EditorView> view, Handlers handlers) {
        this.view = Objects.requireNonNull(view, "view");
        this.handlers = Objects.requireNonNull(handlers, "handlers");
        setLayout(new MigLayout());
        neverButton.putClientProperty("JButton.buttonType", "borderless");
        neverButton.addActionListener(event -> handlers.never().run());
        laterButton.addActionListener(event -> handlers.later().run());
        startButton.addActionListener(event -> handlers.start().run());
        add(heading);
        add(text, "growx");
        add(neverButton);
        add(laterButton, "pushx, align right");
        add(startButton);
        applyTheInterfaceSize();
        text.show(bodyText());
    }

    /** The welcome's line, with the keys of the tab shown now. */
    private FlowText bodyText() {
        return new FlowText(TipKeys.items(Messages.text(TEXT_KEY), view.get()));
    }

    /** The column's width, the gaps and the text's height, measured again in the fonts of now. */
    private void applyTheInterfaceSize() {
        int gap = UIScale.scale(GAP);
        MigLayout layout = (MigLayout) getLayout();
        layout.setLayoutConstraints("wrap 1, insets " + 4 * gap + ", gap 0 " + 2 * gap);
        layout.setColumnConstraints("[" + UIScale.scale(WIDTH) + "::]");
        layout.setComponentConstraints(neverButton, "split 3, gaptop " + 2 * gap);
        text.setMinimumHeight(text.heightOf(bodyText()));
    }

    /** The look or the interface size changed: once every component has its new fonts, measure again. */
    @Override
    public void updateUI() {
        super.updateUI();
        if (text != null) { // JPanel's constructor calls this before the fields exist
            SwingUtilities.invokeLater(() -> {
                applyTheInterfaceSize();
                sizeChanged();
            });
        }
    }

    /** The interface size changed, or the text took another height than measured: the dialog fits it again. */
    private void sizeChanged() {
        revalidate();
        sizeChanged.run();
    }

    /** {@code listener} hears when the welcome needs another size (its dialog packs it again). */
    void whenSizeChanges(Runnable listener) {
        this.sizeChanged = Objects.requireNonNull(listener, "listener");
    }

    /** The heading's font: the label font bold, 1.6 times. Read at every use. */
    Font headingFont() {
        Font label = CardLook.textFont();
        return label.deriveFont(Font.BOLD, label.getSize2D() * HEADING_GROWTH);
    }

    /** The text's font: the label font, 1.1 times. Read at every use. */
    Font bodyFont() {
        Font label = CardLook.textFont();
        return label.deriveFont(label.getSize2D() * BODY_GROWTH);
    }

    /** «Más tarde», also what the dialog's close box and Esc do. */
    void later() {
        handlers.later().run();
    }

    /** The dialog's title. */
    String title() {
        return heading.getText();
    }

    /** «Empezar ›»: the dialog makes it its default button. */
    JButton startButton() {
        return startButton;
    }

    // --- what tests read ---

    String headingText() {
        return heading.getText();
    }

    List<FlowText.Item> textItems() {
        return text.flow().items();
    }

    AbstractButton laterButton() {
        return laterButton;
    }

    AbstractButton neverButton() {
        return neverButton;
    }
}
