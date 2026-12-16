package cl.almejo.vsim.ui.inline;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.clipboard.FragmentRefusingTransferHandler;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.paint.TextFonts;
import cl.almejo.vsim.ui.panels.MouseClicks;
import cl.almejo.vsim.ui.panels.TextChanges;
import cl.almejo.vsim.ui.shortcuts.StandardKeys;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.JTextComponent;
import javax.swing.text.View;
import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Edits a text right where the canvas draws it (M6.5): a one-line field over the text, scaled with the zoom, with ✓
 * and ✗ buttons after it and the validator's problem below it. Enter, ✓ or a mouse press anywhere else in the same
 * window confirm; Esc or ✗ cancel. With a problem, Enter and ✓ do nothing and a press outside cancels, so an invalid
 * text never sticks and the editor never traps the user. Losing the focus to another application changes nothing.
 * <p>
 * While the field has the focus it keeps every key to itself (only Alt combinations go on, for the menu mnemonics):
 * Supr, Ctrl+Z or the arrows edit the text and never reach the canvas bindings or the menu accelerators.
 * <p>
 * A request with suggestions shows the ones that fit what is typed in a list under the field (all of them until the
 * user types): a click on one, or Down/Up to pick one and Enter, puts it in the field and confirms.
 * <p>
 * A request for several lines (a note, IA.3) is edited in a text area instead: Shift+Enter adds a line break, Enter
 * still confirms, and the area keeps its top-left corner while it grows down and right with the text.
 * <p>
 * The editor grows with the text up to the canvas's edge (never narrower than {@link #CRAMPED_MAXIMUM_WIDTH}); a
 * longer text scrolls inside it so the caret stays in sight.
 * <p>
 * One editor per canvas, reused: opening a new request confirms (or, when invalid, cancels) the current one. EDT only.
 */
public final class InlineTextEditor {

    /** The field's font never gets smaller than this, however far the view is zoomed out. */
    public static final float MINIMUM_FONT_SIZE = 11f;
    /**
     * The widest the field may get even when the canvas has less room than this beside the text, in canvas pixels;
     * with more room it grows up to the canvas's edge. Longer texts scroll inside it.
     */
    public static final int CRAMPED_MAXIMUM_WIDTH = 480;
    /** The narrowest text room, so an empty text (a new one) still gives somewhere to type. */
    static final int MINIMUM_TEXT_WIDTH = 48;
    private static final int CARET_ROOM = 2;
    private static final int GAP = 2;
    private static final String CONFIRM = "inline-confirm";
    private static final String CANCEL = "inline-cancel";
    private static final String NEXT_SUGGESTION = "inline-next-suggestion";
    private static final String PREVIOUS_SUGGESTION = "inline-previous-suggestion";
    private static final String NOTHING = "inline-nothing";
    /** The suggestion list shows at most this many rows; the user narrows longer lists by typing. */
    private static final int MAXIMUM_SUGGESTIONS = 6;
    private static final String OUTLINE = "JComponent.outline";
    private static final String OUTLINE_ERROR = "error";

    /** Where a new edit opens: the window's active pane. */
    private final Supplier<InlineHost> paneForNewEdits;
    /** The pane the open (or the last) edit is shown in. */
    private InlineHost canvas;
    private final JPanel panel = new JPanel(null);
    private final Field field = new Field();
    private final Area area = new Area();
    /** Holds the {@link #area} without scroll bars, so it scrolls to the caret when its text is wider than it. */
    private final JScrollPane areaScroller = new JScrollPane(area, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    private final JButton confirmButton;
    private final JButton cancelButton;
    private final JLabel problemText = new ProblemBadge();
    /** How the text is written (an arrow's «condición / salidas»), under the field while there is no problem. */
    private final JLabel hintText = new HintBadge();
    private Optional<String> hint = Optional.empty();
    private final DefaultListModel<String> suggestionModel = new DefaultListModel<>();
    private final JList<String> suggestionList = new JList<>(suggestionModel);
    private final AWTEventListener pressListener = this::anywhereInTheApplication;
    private final Teardown whileOpen = new Teardown();
    private InlineEditRequest request;
    private BooleanSupplier stillValid = () -> true;
    /** False until the user changes the text: the suggestions are not filtered by the initial text. */
    private boolean edited;

    /**
     * An editor for a window with several panes: each edit opens over the pane {@code paneForNewEdits} gives when it
     * opens (the active one) and stays there until it closes.
     */
    public InlineTextEditor(Supplier<CircuitCanvas> paneForNewEdits) {
        this(new Hosts(() -> InlineHost.of(paneForNewEdits.get())));
    }

    /** An editor for one surface that is not a circuit canvas (the shape editor's). */
    public static InlineTextEditor forHost(InlineHost host) {
        return new InlineTextEditor(new Hosts(() -> host));
    }

    private record Hosts(Supplier<InlineHost> supplier) { }

    private InlineTextEditor(Hosts hosts) {
        this.paneForNewEdits = hosts.supplier();
        this.canvas = paneForNewEdits.get();
        configureFieldAndArea();
        confirmButton = iconButton(InlineIcons.CONFIRM, "inline.confirm", this::confirm);
        cancelButton = iconButton(InlineIcons.CANCEL, "inline.cancel", this::cancel);
        configureSuggestionsAndProblem();
        panel.add(field);
        panel.add(areaScroller);
        panel.add(confirmButton);
        panel.add(cancelButton);
        panel.add(suggestionList);
        panel.add(problemText);
        panel.add(hintText);
        installFieldKeys();
        installAreaKeys();
        TextChanges.onChange(field, this::textChanged);
        TextChanges.onChange(area, this::textChanged);
        // copied parts or states also travel as plain text: Ctrl+V of them must not type their JSON here
        FragmentRefusingTransferHandler.install(field);
        FragmentRefusingTransferHandler.install(area);
    }

    private void configureFieldAndArea() {
        panel.setOpaque(false);
        // a press on the empty parts of the editor stops here instead of reaching the canvas tool, and the
        // canvas tool's cursor (a resize arrow on a frame's edge) never shows through
        panel.addMouseListener(MouseClicks.swallowing());
        panel.setCursor(Cursor.getPredefinedCursor(Cursor.DEFAULT_CURSOR));
        problemText.setCursor(Cursor.getPredefinedCursor(Cursor.DEFAULT_CURSOR));
        field.setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
        field.setFocusTraversalKeysEnabled(false); // Tab does nothing: the focus stays in the field
        area.setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
        area.setFocusTraversalKeysEnabled(false);
        area.setVisible(false);
        areaScroller.setVisible(false);
    }

    private void configureSuggestionsAndProblem() {
        problemText.setVisible(false);
        hintText.setVisible(false);
        suggestionList.setVisible(false);
        suggestionList.setFocusable(false); // the field keeps the focus, and its keys
        suggestionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        suggestionList.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        suggestionList.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                int index = suggestionList.locationToIndex(event.getPoint());
                if (index >= 0) {
                    chooseSuggestion(suggestionModel.getElementAt(index));
                }
            }
        });
    }

    private void installFieldKeys() {
        field.getInputMap(JComponent.WHEN_FOCUSED).put(StandardKeys.ENTER, CONFIRM);
        field.getInputMap(JComponent.WHEN_FOCUSED).put(StandardKeys.ESCAPE, CANCEL);
        field.getInputMap(JComponent.WHEN_FOCUSED).put(StandardKeys.DOWN, NEXT_SUGGESTION);
        field.getInputMap(JComponent.WHEN_FOCUSED).put(StandardKeys.UP,
                PREVIOUS_SUGGESTION);
        field.getActionMap().put(CONFIRM, Actions.unnamed(this::confirmOrTakeSuggestion));
        field.getActionMap().put(CANCEL, Actions.unnamed(this::cancel));
        field.getActionMap().put(NEXT_SUGGESTION, Actions.unnamed(() -> moveSuggestion(1)));
        field.getActionMap().put(PREVIOUS_SUGGESTION, Actions.unnamed(() -> moveSuggestion(-1)));
    }

    private void installAreaKeys() {
        area.getInputMap(JComponent.WHEN_FOCUSED).put(StandardKeys.ENTER, CONFIRM);
        area.getInputMap(JComponent.WHEN_FOCUSED).put(
                StandardKeys.SHIFT_ENTER, DefaultEditorKit.insertBreakAction);
        area.getInputMap(JComponent.WHEN_FOCUSED).put(StandardKeys.ESCAPE, CANCEL);
        area.getInputMap(JComponent.WHEN_FOCUSED).put(StandardKeys.TAB, NOTHING);
        area.getActionMap().put(CONFIRM, Actions.unnamed(this::confirm));
        area.getActionMap().put(CANCEL, Actions.unnamed(this::cancel));
        area.getActionMap().put(NOTHING, Actions.unnamed(() -> { }));
    }

    /** Opens {@code newRequest}; the editor stays open whatever happens to the document. */
    public void open(InlineEditRequest newRequest) {
        open(newRequest, () -> true);
    }

    /**
     * Opens {@code newRequest}, first confirming (or, when its text is invalid, cancelling) an open one. After every
     * document change the editor asks {@code newStillValid} and closes without applying when it says false: the
     * element being edited was removed (an undo, another view) or the document went away.
     */
    public void open(InlineEditRequest newRequest, BooleanSupplier newStillValid) {
        if (isOpen()) {
            confirmOrCancel();
        }
        canvas = paneForNewEdits.get();
        request = newRequest;
        stillValid = newStillValid;
        // the components live detached while closed, so a theme change did not reach them
        SwingUtilities.updateComponentTreeUI(panel);
        field.setHorizontalAlignment(switch (newRequest.anchor()) {
            case LEFT -> SwingConstants.LEADING;
            case CENTER -> SwingConstants.CENTER;
            case RIGHT -> SwingConstants.RIGHT;
        });
        // a text area has no field border: lend its scroller the field's (it stays put while the text scrolls) and
        // the area the field's margin, so both look alike
        areaScroller.setBorder(UIManager.getBorder("TextField.border"));
        area.setBorder(null);
        area.setMargin(UIManager.getInsets("TextField.margin"));
        field.setVisible(!newRequest.multiLine());
        area.setVisible(newRequest.multiLine());
        areaScroller.setVisible(newRequest.multiLine());
        area.setLineWrap(newRequest.wraps());
        area.setWrapStyleWord(newRequest.wraps());
        JTextComponent text = textComponent();
        text.setText(newRequest.initialText());
        text.selectAll();
        edited = false;
        whileOpen.add(canvas.addFloatingComponent(panel));
        whileOpen.add(canvas.addViewportListener(this::layOut));
        whileOpen.add(canvas.addChangeListener(this::documentChanged));
        Toolkit.getDefaultToolkit().addAWTEventListener(pressListener, AWTEvent.MOUSE_EVENT_MASK);
        whileOpen.add(() -> Toolkit.getDefaultToolkit().removeAWTEventListener(pressListener));
        // the request carries the font and area it was opened with: a font change (Preferencias) ends the edit
        Runnable fontChanged = this::confirmOrCancel;
        TextFonts.addListener(fontChanged);
        whileOpen.add(() -> TextFonts.removeListener(fontChanged));
        check();
        text.requestFocusInWindow();
    }

    public boolean isOpen() {
        return request != null;
    }

    /** The pane the open edit is shown in; empty while closed. */
    public Optional<CircuitCanvas> openIn() {
        return isOpen() && canvas instanceof InlineHost.CanvasHost host ? Optional.of(host.canvas()) : Optional.empty();
    }

    /** Closes without applying when the open edit is shown in {@code pane} (the pane is going away). */
    public void cancelIfOpenIn(CircuitCanvas pane) {
        if (isOpen() && canvas instanceof InlineHost.CanvasHost host && host.canvas() == pane) {
            cancel();
        }
    }

    /** Hands the text to the request and closes; does nothing while the text has a problem. */
    public void confirm() {
        if (!isOpen()) {
            return;
        }
        String text = textComponent().getText();
        if (request.validator().apply(text).isPresent()) {
            return;
        }
        Consumer<String> onConfirm = request.onConfirm();
        close();
        onConfirm.accept(text);
    }

    /** Closes without applying anything. */
    public void cancel() {
        if (isOpen()) {
            close();
        }
    }

    /** Closes without applying (the view or the document goes away); the editor can still be opened again. */
    public void dispose() {
        cancel();
    }

    /** The one-line field (component labels, names, values). */
    public JTextField field() {
        return field;
    }

    /** The text area of a request of several lines (a note). */
    public JTextArea area() {
        return area;
    }

    /** What the open (or the last) request is typed in: {@link #area} for several lines, else {@link #field}. */
    public JTextComponent textComponent() {
        return request != null && request.multiLine() ? area : field;
    }

    public JButton confirmButton() {
        return confirmButton;
    }

    public JButton cancelButton() {
        return cancelButton;
    }

    public JLabel problemText() {
        return problemText;
    }

    /** How the open text is written, under the field while it has no problem; hidden without one. */
    public JLabel hintText() {
        return hintText;
    }

    /**
     * Shows {@code text} under the field of the open edit while its text has no problem (a problem takes its place):
     * how the text is written, such as an arrow's «condición / salidas». It goes away when the edit closes.
     */
    public void showHint(String text) {
        if (!isOpen()) {
            return;
        }
        hint = Optional.of(Objects.requireNonNull(text, "text"));
        check();
    }

    /** The suggestions that fit the text now; hidden when there are none. */
    public JList<String> suggestionList() {
        return suggestionList;
    }

    /** Puts {@code suggestion} in the field and confirms it, as a click on it in the list does. */
    public void chooseSuggestion(String suggestion) {
        if (!isOpen()) {
            return;
        }
        field.setText(suggestion);
        confirm();
    }

    /** Enter: the suggestion picked with Down/Up when there is one, else the text as typed. */
    private void confirmOrTakeSuggestion() {
        String picked = suggestionList.isVisible() ? suggestionList.getSelectedValue() : null;
        if (picked != null) {
            chooseSuggestion(picked);
        } else {
            confirm();
        }
    }

    /** Down/Up: picks the next or previous suggestion, wrapping around; nothing without suggestions. */
    private void moveSuggestion(int step) {
        int size = suggestionModel.getSize();
        if (!suggestionList.isVisible() || size == 0) {
            return;
        }
        int selected = suggestionList.getSelectedIndex();
        int next = selected < 0 ? (step > 0 ? 0 : size - 1) : Math.floorMod(selected + step, size);
        suggestionList.setSelectedIndex(next);
    }

    /**
     * Confirms the open edit when its text is valid and cancels it otherwise; nothing when closed. The window calls it
     * before it closes (M6.8), so «¿Guardar cambios?» sees a half-typed edit instead of losing it.
     */
    public void confirmOrCancel() {
        if (!isOpen()) {
            return;
        }
        if (request.validator().apply(textComponent().getText()).isPresent()) {
            cancel();
        } else {
            confirm();
        }
    }

    private void close() {
        boolean hadFocus = field.isFocusOwner() || area.isFocusOwner();
        request = null;
        stillValid = () -> true;
        hint = Optional.empty();
        hintText.setVisible(false);
        whileOpen.run();
        if (hadFocus) {
            canvas.component().requestFocusInWindow();
        }
    }

    private void textChanged() {
        if (isOpen()) {
            edited = true;
            check();
        }
    }

    /**
     * The suggestions that fit {@code text}: before the user types, every one but the text itself; after, those that
     * start with it, ignoring case (and not the text itself).
     */
    private void showSuggestions(String text) {
        String typed = text.toLowerCase(Locale.ROOT);
        List<String> fitting = request.suggestions().stream()
                .filter(suggestion -> !suggestion.equals(text))
                .filter(suggestion -> !edited || suggestion.toLowerCase(Locale.ROOT).startsWith(typed))
                .limit(MAXIMUM_SUGGESTIONS)
                .toList();
        if (!fitting.equals(currentSuggestions())) {
            suggestionModel.clear();
            suggestionModel.addAll(fitting);
        }
        suggestionList.setVisible(!fitting.isEmpty());
    }

    private List<String> currentSuggestions() {
        List<String> shown = new ArrayList<>();
        for (int index = 0; index < suggestionModel.getSize(); index++) {
            shown.add(suggestionModel.getElementAt(index));
        }
        return shown;
    }

    /** Runs the validator on the current text and shows what it says. */
    private void check() {
        JTextComponent text = textComponent();
        Optional<String> problem = request.validator().apply(text.getText());
        text.putClientProperty(OUTLINE, problem.isPresent() ? OUTLINE_ERROR : null);
        areaScroller.putClientProperty(OUTLINE, problem.isPresent() ? OUTLINE_ERROR : null);
        problemText.setText(problem.orElse(""));
        problemText.setVisible(problem.isPresent());
        hintText.setText(hint.orElse(""));
        hintText.setVisible(problem.isEmpty() && hint.isPresent());
        confirmButton.setEnabled(problem.isEmpty());
        showSuggestions(text.getText());
        layOut();
    }

    private void documentChanged() {
        if (!isOpen()) {
            return;
        }
        if (stillValid.getAsBoolean()) {
            check(); // what the document says may have changed the validator's answer (a Constante's width)
        } else {
            cancel();
        }
    }

    /**
     * Any mouse press in the application: one in the canvas's window (or a window it owns, like a popup) outside the
     * editor confirms, or cancels when the text has a problem. Presses in other windows change nothing.
     */
    private void anywhereInTheApplication(AWTEvent event) {
        if (!isOpen() || event.getID() != MouseEvent.MOUSE_PRESSED || !(event instanceof MouseEvent press)
                || !(press.getSource() instanceof Component source)) {
            return;
        }
        if (!sameWindow(source) || insideTheEditor(source, press.getPoint())) {
            return;
        }
        confirmOrCancel();
    }

    private boolean sameWindow(Component source) {
        Component canvasRoot = rootOf(canvas.component());
        for (Component root = rootOf(source); root != null;
             root = root instanceof Window window ? window.getOwner() : null) {
            if (root == canvasRoot) {
                return true;
            }
        }
        return false;
    }

    /** The topmost ancestor: the window, or the outermost component when there is none (headless). */
    private static Component rootOf(Component component) {
        Component root = component;
        while (!(root instanceof Window) && root.getParent() != null) {
            root = root.getParent();
        }
        return root;
    }

    private boolean insideTheEditor(Component source, Point point) {
        if (source == panel || SwingUtilities.isDescendingFrom(source, panel)) {
            return true;
        }
        if (!SwingUtilities.isDescendingFrom(panel, source)) {
            return false;
        }
        Point inPanel = SwingUtilities.convertPoint(source, point, panel);
        return panel.contains(inPanel);
    }

    /** Places the field over the text as the viewport shows it now, the buttons after it and the problem below. */
    private void layOut() {
        if (!isOpen()) {
            return;
        }
        Font font = scaledFont();
        Placement placement = placement(font);
        Rectangle all = placement.all();
        panel.setBounds(all);
        editingComponent().setBounds(relative(placement.field(), all));
        confirmButton.setBounds(relative(placement.confirm(), all));
        cancelButton.setBounds(relative(placement.cancel(), all));
        suggestionList.setBounds(relative(placement.suggestions(), all));
        problemText.setBounds(relative(placement.problem(), all));
        hintText.setBounds(relative(placement.hint(), all));
        panel.revalidate();
        panel.repaint();
        if (request.multiLine()) {
            keepTheCaretInSight();
        }
    }

    /** Where every part of the editor goes, in the canvas' pixels; {@code all} is the rectangle around them. */
    private record Placement(Rectangle field, Rectangle confirm, Rectangle cancel, Rectangle suggestions,
                             Rectangle problem, Rectangle hint, Rectangle all) {
    }

    /** The text's font at the viewport's zoom, given to the field when it changed. */
    private Font scaledFont() {
        float size = (float) Math.max(MINIMUM_FONT_SIZE, request.font().getSize2D() * canvas.zoom());
        Font font = request.font().deriveFont(size);
        JTextComponent text = textComponent();
        if (!font.equals(text.getFont())) {
            text.setFont(font);
        }
        return font;
    }

    private Placement placement(Font font) {
        Rectangle2D area = canvas.documentTransform().createTransformedShape(request.documentArea()).getBounds2D();
        JTextComponent text = textComponent();
        FontMetrics metrics = text.getFontMetrics(font);
        Dimension buttonSize = confirmButton.getPreferredSize();
        int side = Math.max(buttonSize.width, buttonSize.height);
        Rectangle fieldBounds = fieldBoundsOver(area, text, 2 * side + GAP);
        int fieldWidth = fieldBounds.width;
        int fieldHeight = fieldBounds.height;
        Insets textInsets = framingInsets();
        int verticalInsets = textInsets.top + textInsets.bottom;

        // beside the first line of a note, beside the middle of a field
        int besideHeight = request.multiLine() ? metrics.getHeight() + verticalInsets : fieldHeight;
        int buttonY = fieldBounds.y + (besideHeight - side) / 2;
        Rectangle confirmBounds = new Rectangle(fieldBounds.x + fieldWidth + GAP, buttonY, side, side);
        Rectangle cancelBounds = new Rectangle(confirmBounds.x + side, buttonY, side, side);
        Rectangle all = fieldBounds.union(confirmBounds).union(cancelBounds);
        Rectangle suggestionBounds = new Rectangle(fieldBounds.x, all.y + all.height + GAP, 0, 0);
        if (suggestionList.isVisible()) {
            suggestionList.setFont(font);
            Dimension listSize = suggestionList.getPreferredSize();
            suggestionBounds.setSize(Math.max(fieldWidth, listSize.width), listSize.height);
            all = all.union(suggestionBounds);
        }
        Rectangle problemBounds = new Rectangle(fieldBounds.x, all.y + all.height + GAP, 0, 0);
        if (problemText.isVisible()) {
            problemBounds.setSize(problemText.getPreferredSize());
            all = all.union(problemBounds);
        }
        Rectangle hintBounds = new Rectangle(fieldBounds.x, problemBounds.y, 0, 0);
        if (hintText.isVisible()) {
            hintBounds.setSize(hintText.getPreferredSize());
            all = all.union(hintBounds);
        }
        return new Placement(fieldBounds, confirmBounds, cancelBounds, suggestionBounds, problemBounds, hintBounds,
                all);
    }

    /** What is laid out over the text: the field, or the scroller around the area. */
    private JComponent editingComponent() {
        return request.multiLine() ? areaScroller : field;
    }

    /** Between the edge of {@link #editingComponent} and the text: the field's insets, or the scroller's and area's. */
    private Insets framingInsets() {
        if (!request.multiLine()) {
            return field.getInsets();
        }
        Insets outer = areaScroller.getInsets();
        Insets inner = area.getInsets();
        return new Insets(outer.top + inner.top, outer.left + inner.left, outer.bottom + inner.bottom,
                outer.right + inner.right);
    }

    /** Lays the area out in its new size and scrolls it so the caret shows, as a field does by itself. */
    private void keepTheCaretInSight() {
        // directly, not with validate(): that waits for a native peer, and the editor must also lay out headless
        areaScroller.doLayout();
        areaScroller.getViewport().doLayout();
        try {
            Rectangle2D caret = area.modelToView2D(area.getCaretPosition());
            if (caret != null) {
                area.scrollRectToVisible(caret.getBounds());
            }
        } catch (BadLocationException exception) {
            // the caret is always inside the text: nothing to scroll to otherwise
        }
    }

    /**
     * The field's bounds over the painted text in {@code area}, wide enough for what is typed while the canvas has
     * room for it and for the {@code buttonsWidth} after it.
     */
    private Rectangle fieldBoundsOver(Rectangle2D area, JTextComponent text, int buttonsWidth) {
        Insets insets = framingInsets();
        int horizontalInsets = insets.left + insets.right;
        int verticalInsets = insets.top + insets.bottom;
        int areaX = (int) Math.round(area.getX());
        int areaY = (int) Math.round(area.getY());
        int areaWidth = (int) Math.round(area.getWidth());
        int areaHeight = (int) Math.round(area.getHeight());
        // the width the text is laid out at, as the text component paints it (its longest line for a note)
        int textWidth = (int) Math.ceil(text.getUI().getRootView(text).getPreferredSpan(View.X_AXIS)) + CARET_ROOM;
        // a wrapping text keeps the width it is painted at (a sticky note's paper); the others grow with the text
        int fieldWidth = request.wraps() ? Math.max(areaWidth, MINIMUM_TEXT_WIDTH) + horizontalInsets
                : Math.min(widestFieldFor(area, insets, buttonsWidth),
                Math.max(Math.max(areaWidth, MINIMUM_TEXT_WIDTH), textWidth) + horizontalInsets);
        int fittedHeight = areaHeight + verticalInsets;
        int fieldHeight = Math.max(fittedHeight, editingComponent().getPreferredSize().height);
        int fieldX = switch (request.anchor()) {
            case LEFT -> areaX - insets.left;
            case CENTER -> (int) Math.round(area.getCenterX() - fieldWidth / 2.0);
            case RIGHT -> areaX + areaWidth + insets.right - fieldWidth;
        };
        // a note keeps its top as it grows down with every line; a one-line field is centred on the painted text
        int fieldY = request.multiLine() ? areaY - insets.top
                : areaY - insets.top - (fieldHeight - fittedHeight) / 2;
        return new Rectangle(fieldX, fieldY, fieldWidth, fieldHeight);
    }

    /**
     * The widest the field may get without leaving the canvas (its buttons included), keeping the edge its anchor
     * keeps; never narrower than {@link #CRAMPED_MAXIMUM_WIDTH}, so a text near the edge still has room.
     */
    private int widestFieldFor(Rectangle2D area, Insets insets, int buttonsWidth) {
        int canvasWidth = canvas.component().getWidth();
        int room = switch (request.anchor()) {
            case LEFT -> canvasWidth - (int) Math.round(area.getX() - insets.left) - buttonsWidth;
            case CENTER -> 2 * (int) Math.min(area.getCenterX(), canvasWidth - buttonsWidth - area.getCenterX());
            case RIGHT -> (int) Math.round(area.getMaxX() + insets.right);
        };
        return Math.max(CRAMPED_MAXIMUM_WIDTH, room);
    }

    private static Rectangle relative(Rectangle bounds, Rectangle origin) {
        return new Rectangle(bounds.x - origin.x, bounds.y - origin.y, bounds.width, bounds.height);
    }

    private static JButton iconButton(String icon, String toolTipKey, Runnable whenPressed) {
        JButton button = new JButton(Icons.get(icon, Icons.MENU_SIZE));
        button.setToolTipText(Messages.text(toolTipKey));
        button.setFocusable(false); // the field keeps the focus, and its keys
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.putClientProperty("JButton.buttonType", "toolBarButton");
        button.setMargin(new Insets(2, 2, 2, 2));
        button.addActionListener(event -> whenPressed.run());
        return button;
    }

    /** White on the solid red badge of {@link #problemBackground()}. */
    static Color problemForeground() {
        return ProblemBadge.foreground();
    }

    /** The problem's badge: see {@link ProblemBadge#background()}. */
    static Color problemBackground() {
        return ProblemBadge.background();
    }

    /**
     * The text field. A key it has no binding for stops here instead of going on to the canvas, the window's
     * ancestors and the menu accelerators; only Alt combinations (menu mnemonics) go on.
     */
    static final class Field extends JTextField {

        /**
         * For tests: handles {@code event} as Swing does once the focus manager hands it to the focused field (a
         * headless field never owns the focus, so {@code dispatchEvent} would drop it).
         */
        void deliver(KeyEvent event) {
            processKeyEvent(event);
        }

        @Override
        protected boolean processKeyBinding(KeyStroke stroke, KeyEvent event, int condition, boolean pressed) {
            return super.processKeyBinding(stroke, event, condition, pressed) || swallows(stroke, event, condition);
        }

    }

    /**
     * Whether the focused editor swallows a key none of its bindings took. Swing first tries the stroke of the
     * extended key code, then the plain one: swallow on the last try.
     */
    private static boolean swallows(KeyStroke stroke, KeyEvent event, int condition) {
        return condition == JComponent.WHEN_FOCUSED && stroke.getKeyCode() == event.getKeyCode()
                && keepsToItself(event);
    }

    /** A key the editor keeps from the canvas, the window and the menu accelerators: all but Alt combinations. */
    private static boolean keepsToItself(KeyEvent event) {
        int modifiers = event.getModifiersEx();
        boolean alt = (modifiers & InputEvent.ALT_DOWN_MASK) != 0;
        boolean controlOrMeta = (modifiers & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK)) != 0;
        return !alt || controlOrMeta;
    }

    /** The text area of a note (IA.3): like {@link Field}, it keeps every key but Alt combinations to itself. */
    static final class Area extends JTextArea {

        /** For tests: see {@link Field#deliver}. */
        void deliver(KeyEvent event) {
            processKeyEvent(event);
        }

        @Override
        protected boolean processKeyBinding(KeyStroke stroke, KeyEvent event, int condition, boolean pressed) {
            return super.processKeyBinding(stroke, event, condition, pressed) || swallows(stroke, event, condition);
        }
    }
}
