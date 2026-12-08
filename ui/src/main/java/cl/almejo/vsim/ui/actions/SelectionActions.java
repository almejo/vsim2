package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.component.ElementBounds;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.io.FragmentFormat;
import cl.almejo.vsim.core.io.MachineFragmentFormat;
import cl.almejo.vsim.core.machine.NoteTransfer;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.clipboard.FragmentClipboard;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;
import cl.almejo.vsim.ui.tools.FloatingSelectionTool;
import cl.almejo.vsim.ui.waveform.ProbeNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.Action;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Cut, copy, paste, duplicate and select all for one window (its selection; a paste floats in the active pane).
 * The clipboard carries {@link FragmentFormat} JSON;
 * pasting and duplicating float the fragment with {@link FloatingSelectionTool} until it is fixed or cancelled.
 */
public final class SelectionActions {

    /** How far a duplicate, or a paste without the mouse over the canvas next to an original in view, lands from it. */
    public static final int PASTE_OFFSET = 2;

    private static final Logger LOGGER = LoggerFactory.getLogger(SelectionActions.class);

    private final OpenDocument openDocument;
    /** The active pane, resolved whenever an action runs. */
    private final Supplier<CircuitCanvas> activePane;
    private final Selection selection;
    private final EditorActions editorActions;
    private final FragmentClipboard clipboard;
    private final FragmentFormat format;
    private final Action cut;
    private final Action copy;
    private final Action paste;
    private final Action duplicate;
    private final Action selectAll;
    /** What the actions act on instead of the circuit's selection, while a view shows it (a machine's diagram). */
    private Optional<ContentClipboard> content = Optional.empty();
    /** Where a refused paste says why: the window's status line. */
    private Consumer<String> notices = text -> { };

    /**
     * The actions of a window: {@code selection} is its one selection, {@code activePane} (where a paste or a
     * duplicate floats) is resolved each time an action runs.
     */
    public SelectionActions(OpenDocument openDocument, Supplier<CircuitCanvas> activePane, Selection selection,
                            EditorActions editorActions, FragmentClipboard clipboard) {
        this.openDocument = openDocument;
        this.activePane = activePane;
        this.selection = selection;
        this.editorActions = editorActions;
        this.clipboard = clipboard;
        this.format = new FragmentFormat(openDocument.registry());
        int menuMask = ShortcutCatalog.menuMask();
        cut = Actions.of(Messages.text("action.cut"), KeyStroke.getKeyStroke(KeyEvent.VK_X, menuMask),
                () -> content.ifPresentOrElse(this::cutContent, this::cutSelection));
        copy = Actions.of(Messages.text("action.copy"), KeyStroke.getKeyStroke(KeyEvent.VK_C, menuMask),
                () -> content.ifPresentOrElse(this::copyContent, this::copySelection));
        paste = Actions.of(Messages.text("action.paste"), KeyStroke.getKeyStroke(KeyEvent.VK_V, menuMask),
                () -> content.ifPresentOrElse(ContentClipboard::paste,
                        () -> pasteAt(activePane.get().mouseGridPoint())));
        duplicate = Actions.of(Messages.text("action.duplicate"), KeyStroke.getKeyStroke(KeyEvent.VK_D, menuMask),
                () -> content.ifPresentOrElse(ContentClipboard::duplicate, this::duplicateSelection));
        selectAll = Actions.of(Messages.text("action.selectAll"), KeyStroke.getKeyStroke(KeyEvent.VK_A, menuMask),
                () -> content.ifPresentOrElse(ContentClipboard::selectAll,
                        () -> selection.selectAll(openDocument.document())));
        for (Action onSelection : List.of(cut, copy, duplicate)) {
            Actions.disabledBecause(onSelection, () -> Messages.text(drawsBetweenClicks() ? "reason.finishTheWire"
                    : "reason.needsSelection"));
        }
        Actions.disabledBecause(paste, () -> drawsBetweenClicks() ? Messages.text("reason.finishTheWire")
                : cannotPasteReason());
        selection.addListener(this::refresh);
        refresh();
        refreshPaste();
    }

    public Action cut() { return cut; }
    public Action copy() { return copy; }
    public Action paste() { return paste; }
    public Action duplicate() { return duplicate; }
    public Action selectAll() { return selectAll; }

    /** A refused paste says why through {@code sayer} (the window's status line). */
    public void showNoticesWith(Consumer<String> sayer) {
        notices = Objects.requireNonNull(sayer, "sayer");
    }

    /**
     * Cortar, Copiar, Pegar, Duplicar and Seleccionar todo act on {@code clipboardContent} instead of the circuit's
     * selection, enabled as it says at each {@link #refresh()}, until the returned runnable runs (a machine's diagram).
     */
    public Runnable clipboardContentInstead(ContentClipboard clipboardContent) {
        Optional<ContentClipboard> acting = Optional.of(Objects.requireNonNull(clipboardContent, "clipboardContent"));
        content = acting;
        refresh();
        refreshPaste();
        return () -> stopActingOnClipboardContent(acting);
    }

    private void stopActingOnClipboardContent(Optional<ContentClipboard> acting) {
        if (content.equals(acting)) {
            content = Optional.empty();
            refresh();
            refreshPaste();
        }
    }

    private void copyContent(ContentClipboard clipboardContent) {
        clipboardContent.copy();
        refreshPaste();
    }

    private void cutContent(ContentClipboard clipboardContent) {
        clipboardContent.cut();
        refreshPaste();
    }

    /**
     * «Pegar» is on only while the clipboard holds a circuit fragment, or a machine's copy with notes or free texts in
     * it (I14); in a machine's diagram, as its content says ({@link ContentClipboard#canPaste()}). The clipboard
     * changes behind VSim's back (another application, another window), so this is asked again after a copy or a cut,
     * when Editar or the context menu opens and when a pane (or the diagram) gets the focus back.
     */
    public void refreshPaste() {
        // a continuous wire's keys and clicks are the path's, so nothing pastes meanwhile (in a machine's diagram too)
        paste.setEnabled(!drawsBetweenClicks() && content.map(ContentClipboard::canPaste).orElseGet(
                () -> clipboardJson().filter(json -> fragmentOf(json).isPresent()
                        || machineNotesOf(json).isPresent()).isPresent()));
    }

    /** Why Pegar is off: nothing copied, or (in a circuit) a machine's states without notes or texts. */
    private String cannotPasteReason() {
        return content.map(ContentClipboard::cannotPasteReason).orElseGet(
                () -> Messages.text(clipboardJson().filter(MachineFragmentFormat::isMachineFragment).isPresent()
                        ? "machine.paste.notInACircuit" : "reason.nothingCopied"));
    }

    /** The clipboard's text when it may be a fragment: JSON; any other text is not parsed (this runs on every focus). */
    private Optional<String> clipboardJson() {
        return clipboard.read().filter(text -> text.stripLeading().startsWith("{"));
    }

    /**
     * Floats the clipboard's fragment at {@code mousePoint}; without one, next to where it was copied from when it was
     * copied from this circuit (any of its views) and that spot is in view, otherwise at the center of the view.
     * Anything that is not a fragment is ignored.
     */
    public void pasteAt(Optional<GridPoint> mousePoint) {
        Optional<String> json = clipboard.read();
        if (json.isEmpty()) {
            return;
        }
        Optional<CircuitFragment> fragment = fragmentOf(json.get());
        if (fragment.isEmpty()) {
            if (MachineFragmentFormat.isMachineFragment(json.get())) {
                pasteMachineNotes(json.get(), mousePoint);
            }
            return;
        }
        activePane.get().announceIncomingFragment(fragment.get());
        startFloating(fragment.get(), mousePoint.orElseGet(() -> positionWithoutMouse(json.get())));
    }

    /** The non-empty circuit fragment {@code json} holds; empty for anything else. */
    private Optional<CircuitFragment> fragmentOf(String json) {
        try {
            CircuitFragment fragment = format.read(json);
            return fragment.isEmpty() ? Optional.empty() : Optional.of(fragment);
        } catch (CircuitFormatException | RuntimeException exception) {
            // Like a drop: valid JSON can still make the reader throw (bounds overflowing an int, for one).
            LOGGER.debug("Clipboard does not hold a usable circuit fragment: {}", exception.getMessage());
            return Optional.empty();
        }
    }

    /**
     * A machine's copied selection: only its notes and free texts float here, as circuit notes and texts; the rest is
     * said to be left out. They float at {@code mousePoint} when there is one, like a circuit's fragment.
     */
    private void pasteMachineNotes(String json, Optional<GridPoint> mousePoint) {
        Optional<StateMachine> piece = machineNotesOf(json);
        if (piece.isEmpty()) {
            notices.accept(Messages.text("machine.paste.notInACircuit"));
            return;
        }
        CircuitFragment notes = new CircuitFragment(List.of(), List.of(), NoteTransfer.toTextLabels(piece.get().texts()),
                List.of(), List.of(), NoteTransfer.toStickyNotes(piece.get().notes()));
        if (!piece.get().states().isEmpty()) {
            notices.accept(Messages.text("machine.paste.onlyNotesInCircuit"));
        }
        startFloating(notes, mousePoint.orElseGet(() -> positionWithoutMouse(json)));
    }

    /** A machine's copy that has notes or free texts, the part of it a circuit takes; empty for anything else. */
    private static Optional<StateMachine> machineNotesOf(String json) {
        return MachineFragmentFormat.read(json).filter(found -> !found.notes().isEmpty() || !found.texts().isEmpty());
    }

    /** Next to the original when it was copied from this circuit and that spot is in view; else the view's center. */
    private GridPoint positionWithoutMouse(String json) {
        return clipboard.originOf(json, openDocument.document())
                .map(origin -> origin.translate(PASTE_OFFSET, PASTE_OFFSET))
                .filter(this::inView)
                .orElseGet(() -> {
                    CircuitCanvas canvas = activePane.get();
                    return canvas.viewport().snap(canvas.getWidth() / 2.0, canvas.getHeight() / 2.0);
                });
    }

    private boolean inView(GridPoint point) {
        CircuitCanvas canvas = activePane.get();
        Point2D screen = canvas.viewport().gridToScreen(point.x(), point.y());
        return screen.getX() >= 0 && screen.getY() >= 0 && screen.getX() <= canvas.getWidth()
                && screen.getY() <= canvas.getHeight();
    }

    /** Clipboard entries of the canvas context menu (see the class tests for what each target gets). */
    public ContextMenuContributor contributor() {
        return this::contributeClipboardEntries;
    }

    private void contributeClipboardEntries(JPopupMenu menu, Optional<DocumentElement> target, Selection selection,
                                            Point2D gridPosition) {
        if (target.isEmpty()) {
            Optional<GridPoint> openedAt = Optional.of(new GridPoint(
                    (int) Math.round(gridPosition.getX()), (int) Math.round(gridPosition.getY())));
            Action pasteHere = Actions.of(Messages.text("action.paste"), null, () -> pasteAt(openedAt));
            Actions.disabledBecause(pasteHere, this::cannotPasteReason);
            refreshPaste();
            pasteHere.setEnabled(paste.isEnabled());
            menu.add(ContextMenuEntry.PASTE.tag(new JMenuItem(pasteHere)));
            addOnce(menu, selectAll, ContextMenuEntry.SELECT_ALL);
            return;
        }
        boolean multiple = selection.ids().size() > 1;
        if (!multiple && target.get() instanceof Wire) {
            return;
        }
        addOnce(menu, cut, ContextMenuEntry.CUT);
        addOnce(menu, copy, ContextMenuEntry.COPY);
        addOnce(menu, duplicate, ContextMenuEntry.DUPLICATE);
        if (multiple) {
            addOnce(menu, editorActions.delete(), ContextMenuEntry.DELETE);
            if (!hasEntry(menu, ContextMenuEntry.TRANSFORM)) {
                menu.add(TransformMenu.create(editorActions));
            }
        }
    }

    private static boolean hasEntry(JPopupMenu menu, ContextMenuEntry entry) {
        return Arrays.stream(menu.getComponents()).anyMatch(child -> ContextMenuEntry.of(child)
                .filter(entry::equals).isPresent());
    }

    private static void addOnce(JPopupMenu menu, Action action, ContextMenuEntry entry) {
        for (java.awt.Component child : menu.getComponents()) {
            if (child instanceof JMenuItem item && item.getAction() == action) {
                return;
            }
        }
        menu.add(entry.tag(new JMenuItem(action)));
    }

    /** True while a continuous wire is drawn: its keys and clicks are the path's, so nothing here acts. */
    private boolean drawsBetweenClicks() {
        CircuitCanvas pane = activePane.get();
        return pane != null && pane.drawsBetweenClicks();
    }

    /**
     * Enables Cortar, Copiar and Duplicar when there is something to copy (the content's, or the circuit's); they are
     * off while a continuous wire is drawn (the window asks again when the wire starts or ends).
     */
    public void refresh() {
        boolean anySelected = !drawsBetweenClicks() && content.map(ContentClipboard::canCopy)
                .orElse(!selection.isEmpty());
        cut.setEnabled(anySelected);
        copy.setEnabled(anySelected);
        duplicate.setEnabled(anySelected);
    }

    /** @return false when nothing is selected (the clipboard is left alone) */
    private boolean copySelection() {
        Set<ElementId> ids = selection.effectiveIds();
        Optional<Bounds> bounds = boundsOf(ids);
        if (bounds.isEmpty()) {
            return false;
        }
        CircuitFragment fragment = CircuitFragment.of(openDocument.document(), ids, openDocument.registry());
        clipboard.put(format.write(fragment), new GridPoint(bounds.get().x(), bounds.get().y()),
                openDocument.document());
        refreshPaste();
        return true;
    }

    private void cutSelection() {
        Set<ElementId> ids = selection.effectiveIds();
        if (copySelection()) {
            openDocument.execute(new RemoveElementsCommand(ids, openDocument.registry(), ProbeNames::defaultName));
        }
    }

    private void duplicateSelection() {
        Set<ElementId> ids = selection.effectiveIds();
        Optional<Bounds> bounds = boundsOf(ids);
        if (bounds.isEmpty()) {
            return;
        }
        startFloating(CircuitFragment.of(openDocument.document(), ids, openDocument.registry()),
                new GridPoint(bounds.get().x() + PASTE_OFFSET, bounds.get().y() + PASTE_OFFSET));
    }

    /** Bounds of the listed ids that still exist in the document; empty when none does. */
    private Optional<Bounds> boundsOf(Set<ElementId> ids) {
        List<DocumentElement> elements = ids.stream().map(openDocument.document()::element)
                .flatMap(Optional::stream).toList();
        return ElementBounds.union(elements, openDocument.registry());
    }

    private void startFloating(CircuitFragment fragment, GridPoint position) {
        CircuitCanvas canvas = activePane.get();
        canvas.setTool(new FloatingSelectionTool(fragment, position));
        canvas.requestFocusInWindow();
    }
}
