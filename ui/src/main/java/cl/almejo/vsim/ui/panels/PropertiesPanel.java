package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.command.ChangeFrameCommand;
import cl.almejo.vsim.core.command.ChangeParametersWithWiresCommand;
import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.CompositeCommand;
import cl.almejo.vsim.core.command.RenameCircuitCommand;
import cl.almejo.vsim.core.command.SetLabelCommand;
import cl.almejo.vsim.core.command.SetNoteStyleCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.ConstantFormatChange;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentChange;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.DocumentListener;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameContents;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.NoteColor;
import cl.almejo.vsim.core.document.NoteStyle;
import cl.almejo.vsim.core.document.StickyChecklist;
import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.tunnel.TunnelKind;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.clipboard.FragmentRefusingTransferHandler;
import cl.almejo.vsim.ui.i18n.Descriptions;
import cl.almejo.vsim.ui.i18n.FrameTintNames;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.i18n.NoteColorNames;
import cl.almejo.vsim.ui.i18n.StickyColorNames;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.sticky.StickyNoteEdits;
import cl.almejo.vsim.ui.sticky.StickyNoteLock;
import cl.almejo.vsim.ui.theme.WrappedErrorText;
import cl.almejo.vsim.ui.tunnel.TunnelColorSwatches;
import cl.almejo.vsim.ui.tunnel.TunnelNames;
import cl.almejo.vsim.ui.wiring.SelectionMoves;
import net.miginfocom.swing.MigLayout;

import javax.swing.ButtonGroup;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import java.awt.Color;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseWheelEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * The "Propiedades" tab: what is selected, with editors that apply on Enter or focus loss. Each applied edit
 * is one undo step; invalid values only show an inline error. A single part ends with its «Descripción»
 * ({@link DescriptionBox}), which follows its parameters.
 */
public final class PropertiesPanel extends VerticalScrollPanel {

    private static final String WHEEL_HANDED_UP = "vsim.wheelHandedUp";
    private static final String ERROR_CONSTRAINTS = "span 2, growx, wmin 0";

    private final OpenDocument openDocument;
    private final Selection selection;
    private final SelectionMoves selectionMoves;
    private final DocumentListener documentListener = this::documentChanged;
    /** Undo and redo of «Nombre del circuito» touch no element: the history says when to show the name again. */
    private final Runnable historyListener = this::historyChanged;
    /** The card at the top: the circuit with nothing selected, otherwise the selected element. */
    private PropertyCard card = PropertyCard.forElement("", "select");
    private int problemErrors;
    private int problemWarnings;
    /** The inline error, wrapped within the panel: a long sentence never widens the sidebar over the canvas. */
    private final WrappedErrorText error = new WrappedErrorText(" ");
    private Set<ElementId> shown = Set.of();
    private JTextField textField;
    /** «Nombre del circuito», shown with nothing selected; null otherwise. */
    private JTextField circuitNameField;
    /** Where «Historia para volver atrás» takes the preferences' values from; none until the editor gives them. */
    private AppPreferences historyPreferences;
    /** «Historia para volver atrás», shown with nothing selected once there are preferences; null otherwise. */
    private HistorySettingsRows historyRows;
    private NoteTextArea noteArea;
    private ParameterForm parameterForm;
    private final Supplier<ColorScheme> scheme;
    private final PainterRegistry painters;
    private DescriptionBox descriptionBox;
    private ColorSwatches<FrameTint> frameColor;
    private JSpinner[] frameSpinners;
    private ColorSwatches<StickyColor> stickyColor;
    private JRadioButton[] stickyKind;
    private Map<NoteStyle.Role, ColorSwatches<NoteColor>> noteStyleRows = Map.of();
    private Runnable pendingEdits = () -> { };
    private final List<ComponentRows> componentRows = new ArrayList<>();
    /** What the {@link ComponentRows} added for the component shown, so the panel's own edit can ask them again. */
    private final List<java.awt.Component> extensionRowParts = new ArrayList<>();
    /** What the {@link ComponentRows} shown now apply when the panel commits ({@link Rows#onCommit}). */
    private final List<Runnable> extensionCommits = new ArrayList<>();
    /**
     * What the rows placed before «Etiqueta» apply when the panel commits: they are read once, so the panel's own edit
     * (which asks the other rows again) keeps them.
     */
    private final List<Runnable> keptExtensionCommits = new ArrayList<>();
    private int generation;
    private boolean applying;
    private Consumer<String> noticeSink = text -> { };
    /** What to tell about a tunnel's new direction once the edit that changes it ran; empty when it did not. */
    private Optional<String> directionNotice = Optional.empty();
    private boolean disposed;
    private boolean refreshPending;
    private BooleanSupplier typingProbe = this::focusInside;

    public PropertiesPanel(OpenDocument openDocument, Selection selection) {
        this(openDocument, selection, SelectionMoves.detached());
    }

    /** {@code selectionMoves} makes the moves of X/Y (M6.7: the wires follow by the follow mode). */
    public PropertiesPanel(OpenDocument openDocument, Selection selection, SelectionMoves selectionMoves) {
        this(openDocument, selection, selectionMoves, TunnelColorSwatches.THEME_SCHEME);
    }

    /** {@code scheme} gives the colours the canvas paints with now: the colour swatches show the same ones. */
    public PropertiesPanel(OpenDocument openDocument, Selection selection, SelectionMoves selectionMoves,
                           Supplier<ColorScheme> scheme) {
        this(openDocument, selection, selectionMoves, scheme, PainterRegistry.standard());
    }

    /** {@code painters} are the editor's own: the card draws a component (also a user's) as the canvas does. */
    public PropertiesPanel(OpenDocument openDocument, Selection selection, SelectionMoves selectionMoves,
                           Supplier<ColorScheme> scheme, PainterRegistry painters) {
        // a short form fills the pane; a tall one keeps its height and scrolls
        super(new MigLayout("wrap 2, insets dialog", "[left][grow, fill, 60::]"), true);
        this.scheme = scheme;
        this.painters = painters;
        this.openDocument = openDocument;
        this.selection = selection;
        this.selectionMoves = selectionMoves;
        selection.addListener(this::selectionChanged);
        openDocument.document().addListener(documentListener);
        openDocument.addChangeListener(historyListener);
        rebuild();
    }

    /**
     * Shows «Historia para volver atrás» with nothing selected: the circuit's own memory and photo interval, or
     * {@code preferences}' values while it follows them. Without preferences (a bare panel) the group is not there.
     */
    public void showHistorySettings(AppPreferences preferences) {
        historyPreferences = Objects.requireNonNull(preferences, "preferences");
        rebuild();
    }

    /** Where the short messages about an edit go (the status bar's notice); without one they are not shown. */
    public void onNotice(Consumer<String> sink) {
        this.noticeSink = sink;
    }

    /**
     * {@code panel} in a vertical scroll pane (never a horizontal one: the form follows the pane's width): a form
     * taller than the inspector, like the Teclado's, scrolls instead of being clipped.
     */
    public static JScrollPane inScrollPane(PropertiesPanel panel) {
        return panel.inScrollPane();
    }

    /**
     * Rows an extension adds under a component's own rows (the memory's «Contenido», its buttons and warnings). They
     * are asked for each time the component is shown, so they show the document as it is then.
     */
    public interface ComponentRows {

        /** Adds the rows of {@code component} through {@code rows}; nothing for a component it does not know. */
        void addRows(Component component, Rows rows);

        /** Where in the panel these rows go; under the parameters unless said otherwise. */
        default RowsPlace place() {
            return RowsPlace.AFTER_PARAMETERS;
        }
    }

    /**
     * Where {@link ComponentRows} put their rows: above «Etiqueta» (a name that is not the label's), under the
     * parameters, or at the very end (the description's button, which always closes a user component's panel).
     * Contributors of one place keep the order they were added in.
     */
    public enum RowsPlace {
        BEFORE_LABEL, AFTER_PARAMETERS, LAST
    }

    /** Where {@link ComponentRows} put their rows, in this panel's two columns. */
    public interface Rows {

        /** A row with {@code caption} on the left and {@code editor} on the right. */
        void add(String caption, java.awt.Component editor);

        /** A row as wide as the panel (a warning, a line of buttons). */
        void addWide(java.awt.Component content);

        /**
         * A section header like the panel's own («GENERAL»), as wide as the panel: «De la máquina (se cambia adentro)»
         * over a machine piece's summary. Its accessible name is {@code title}.
         */
        default void addSection(String title) {
            addWide(new JLabel(title));
        }

        /**
         * Runs {@code commit} when the panel applies what its editors hold before showing something else (a click on
         * another part changes the selection before a field hears it lost the focus): a row that applies on Enter or
         * focus loss gives its apply here, so what was typed is not dropped.
         */
        default void onCommit(Runnable commit) {
        }
    }

    /** Shows {@code contributor}'s rows for every component from now on; the returned runnable takes them back. */
    public Runnable addComponentRows(ComponentRows contributor) {
        Objects.requireNonNull(contributor, "contributor");
        componentRows.add(contributor);
        return () -> componentRows.remove(contributor);
    }

    /**
     * Shows again what is selected, after applying what the editors hold: an extension's rows changed (a linked file
     * went missing).
     */
    public void refresh() {
        if (disposed) {
            return;
        }
        if (typingProbe.getAsBoolean()) {
            // Never commit or lose half-typed input because a file went missing: show the news once the focus leaves.
            refreshWhenFocusLeaves();
            return;
        }
        rebuild();
    }

    private void refreshWhenFocusLeaves() {
        if (refreshPending) {
            return;
        }
        refreshPending = true;
        KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        PropertyChangeListener listener = new PropertyChangeListener() {
            @Override
            public void propertyChange(PropertyChangeEvent event) {
                if (!typingProbe.getAsBoolean()) {
                    manager.removePropertyChangeListener("permanentFocusOwner", this);
                    refreshPending = false;
                    SwingUtilities.invokeLater(PropertiesPanel.this::refresh);
                }
            }
        };
        manager.addPropertyChangeListener("permanentFocusOwner", listener);
    }

    /** Whether the user has the cursor in one of this panel's fields. */
    private boolean focusInside() {
        java.awt.Component owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        return owner instanceof JTextComponent && SwingUtilities.isDescendingFrom(owner, this);
    }

    /** Replaces the test for «the user is typing here» (tests have no focus). */
    void typingProbe(BooleanSupplier probe) {
        typingProbe = probe;
    }

    /** Stops following the document and the selection. The selection has no removal, so the listener goes inert. */
    public void dispose() {
        disposed = true;
        openDocument.document().removeListener(documentListener);
        openDocument.removeChangeListener(historyListener);
        disposeHistoryRows();
    }

    private void disposeHistoryRows() {
        if (historyRows != null) {
            historyRows.dispose();
            historyRows = null;
        }
    }

    /** The circuit's problems, as the strip's badge counts them: the circuit card (nothing selected) shows them. */
    public void setProblems(int errors, int warnings) {
        problemErrors = errors;
        problemWarnings = warnings;
        if (card.isCircuit()) {
            card.setProblems(errors, warnings);
        }
    }

    PropertyCard card() {
        return card;
    }

    /** The names of the sections shown, in order (a section with nothing in it is not there). */
    List<String> sectionTitles() {
        List<String> titles = new ArrayList<>();
        collectSectionTitles(this, titles);
        return titles;
    }

    private static void collectSectionTitles(Container container, List<String> titles) {
        for (java.awt.Component child : container.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            if (child instanceof SectionHeader header) {
                titles.add(header.text());
            } else if (child instanceof Container nested) {
                collectSectionTitles(nested, titles);
            }
        }
    }

    JTextField textField() {
        return textField;
    }

    JTextField circuitNameField() {
        return circuitNameField;
    }

    /** The text of the note shown, of one or more lines; null when no note is shown. */
    NoteTextArea noteArea() {
        return noteArea;
    }

    ParameterForm parameterForm() {
        return parameterForm;
    }

    /** The «Descripción» box shown, empty when nothing, several elements or a part without description is shown. */
    Optional<DescriptionBox> descriptionBox() {
        return Optional.ofNullable(descriptionBox);
    }

    String error() {
        return error.getText();
    }

    WrappedErrorText errorLabel() {
        return error;
    }

    /** Applies what the editors hold now, as Enter or focus loss would. */
    void commitEdits() {
        // taken first: the panel's own edit may ask the extensions for their rows again
        List<Runnable> extensions = Stream.concat(keptExtensionCommits.stream(), extensionCommits.stream()).toList();
        pendingEdits.run();
        extensions.forEach(Runnable::run);
    }

    private void selectionChanged() {
        if (disposed || selection.ids().equals(shown)) {
            return;
        }
        commitEdits();
        rebuild();
        // another element's form starts at its top, not where the last one was scrolled to
        if (getParent() instanceof JViewport viewport) {
            viewport.setViewPosition(new Point(0, 0));
        }
    }

    private void documentChanged(CircuitDocument document, DocumentChange change) {
        if (shown.isEmpty() && card.isCircuit()) {
            card.setCounts(document.components().size(), document.wires().size());
            card.setCircuitName(document.name());
        }
        boolean touchesShown = shown.stream()
                .anyMatch(id -> change.changed().contains(id) || change.removed().contains(id));
        if (!touchesShown) {
            return;
        }
        if (applying) {
            // the editors stay; «Negar salida» turns an AND into a NAND, with the NAND's description
            renameShownComponent();
            reAddExtensionRows();
            describeShownComponent();
        } else {
            rebuild();
        }
    }

    /** Names the one component shown again from its parameters now, leaving the editors as they are. */
    private void renameShownComponent() {
        if (shown.size() != 1) {
            return;
        }
        openDocument.document().component(shown.iterator().next()).ifPresent(component -> {
            String typeName = Messages.componentName(openDocument.registry().typeOf(component), component.parameters());
            card.setTexts(PropertyCard.titleOf(typeName, component.label()), typeName);
        });
    }

    /**
     * Shows the description of the one component shown, from its parameters now, at the bottom of the panel. The
     * box takes all the height left under the parameters; it goes away when that part has none.
     */
    private void describeShownComponent() {
        if (descriptionBox != null) {
            remove(descriptionBox);
            descriptionBox = null;
        }
        if (shown.size() == 1) {
            openDocument.document().component(shown.iterator().next()).ifPresent(this::showDescriptionOf);
        }
        // Always, also for nothing or several shown: removing the old rows alone leaves them painted on screen.
        revalidate();
        repaint();
    }

    private void showDescriptionOf(Component component) {
        String text = Descriptions.of(openDocument.registry().typeOf(component), component.parameters());
        if (!text.isBlank()) {
            descriptionBox = DescriptionBox.filling(text);
            add(descriptionBox, "span 2, grow, push, wmin 0, gaptop 8");
        }
    }

    private void rebuild() {
        generation++;
        removeAll();
        disposeHistoryRows();
        descriptionBox = null;
        textField = null;
        circuitNameField = null;
        noteArea = null;
        parameterForm = null;
        frameColor = null;
        frameSpinners = null;
        stickyColor = null;
        stickyKind = null;
        noteStyleRows = Map.of();
        extensionRowParts.clear();
        extensionCommits.clear();
        keptExtensionCommits.clear();
        pendingEdits = () -> { };
        error.setText(" ");
        shown = selection.ids();
        if (shown.isEmpty()) {
            showCard(PropertyCard.forCircuit(openDocument.document().name(),
                    openDocument.document().components().size(), openDocument.document().wires().size()));
            card.setProblems(problemErrors, problemWarnings);
            addSection("properties.section.general");
            showCircuitName();
            showHistoryRows();
        } else if (shown.size() > 1) {
            showCard(PropertyCard.forElement(Messages.format("properties.several", shown.size()), "select"));
            List<TextLabel> notes = shownNotes();
            if (notes.size() == shown.size()) {
                addSection("properties.section.general");
                addNoteStyleRows(notes);
            }
        } else {
            showElement(openDocument.document().element(shown.iterator().next()).orElse(null));
        }
        add(error, ERROR_CONSTRAINTS);
        describeShownComponent();
        handWheelUp(this);
    }

    private void passWheelToTheOuterPane(JScrollPane inner, MouseWheelEvent wheel) {
        if (!inner.getVerticalScrollBar().isVisible()
                && SwingUtilities.getAncestorOfClass(JScrollPane.class, this) instanceof JScrollPane outer) {
            outer.dispatchEvent(SwingUtilities.convertMouseEvent(inner, wheel, outer));
        }
    }

    /**
     * A scroll pane inside the form (a multi-line text) whose own bar is hidden hands the mouse wheel to the pane
     * around this panel: Swing stops at the first scroll pane under the pointer even when it has nothing to scroll.
     */
    private void handWheelUp(Container container) {
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof JScrollPane inner && inner.getClientProperty(WHEEL_HANDED_UP) == null) {
                inner.putClientProperty(WHEEL_HANDED_UP, Boolean.TRUE);
                inner.addMouseWheelListener(wheel -> passWheelToTheOuterPane(inner, wheel));
            }
            if (child instanceof Container nested) {
                handWheelUp(nested);
            }
        }
    }

    /** With nothing selected: the circuit's own name, kept apart from its file's; each change one undo step. */
    private void showCircuitName() {
        JTextField field = addTextRow(Messages.text("properties.circuitName"), "name", openDocument.document().name());
        // A new circuit has no name yet: it takes its file's on the first save.
        field.putClientProperty("JTextField.placeholderText", Messages.text("properties.circuitName.placeholder"));
        int built = generation;
        Runnable apply = () -> applyIfCurrent(built, () -> renameCircuit(field));
        listenForCommit(field, apply);
        circuitNameField = field;
        pendingEdits = apply;
    }

    private void showHistoryRows() {
        if (historyPreferences != null) {
            historyRows = new HistorySettingsRows(openDocument, historyPreferences);
            historyRows.addTo(this);
        }
    }

    HistorySettingsRows historyRows() {
        return historyRows;
    }

    private void renameCircuit(JTextField field) {
        if (field.getText().isBlank()) {
            error.setText(Messages.text("properties.emptyCircuitName"));
            return;
        }
        error.setText(" ");
        RenameCircuitCommand.renaming(openDocument.document(), field.getText()).ifPresent(openDocument::execute);
        // the name kept has no outer spaces: put back (from its start) only when it differs from what is typed
        String kept = openDocument.document().name();
        if (!field.getText().equals(kept)) {
            field.setText(kept);
            field.setCaretPosition(0);
        }
    }

    /** Shows the circuit's name again after an undo, a redo or the AI changed it, unless the user is typing it. */
    private void historyChanged() {
        if (!disposed && historyRows != null) {
            historyRows.refresh();
        }
        if (!disposed && shown.isEmpty() && card.isCircuit()) {
            card.setCircuitName(openDocument.document().name()); // the card follows even while the name is typed
        }
        if (disposed || applying || circuitNameField == null || typingProbe.getAsBoolean()) {
            return;
        }
        String name = openDocument.document().name();
        if (!circuitNameField.getText().equals(name)) {
            circuitNameField.setText(name);
            circuitNameField.setCaretPosition(0);
            error.setText(" ");
        }
    }

    private void showElement(DocumentElement element) {
        switch (element) {
            case null -> showCard(PropertyCard.forElement(Messages.text("properties.none"), "select"));
            case Component component -> showComponent(component);
            case TextLabel label -> showText(label);
            case Wire wire ->
                    showCard(PropertyCard.forElement(Messages.format("properties.wire", length(wire)), "wire"));
            case Frame frame -> showFrame(frame);
            case StickyNote note -> showStickyNote(note);
        }
    }

    private void showComponent(Component component) {
        ComponentType type = openDocument.registry().typeOf(component);
        String typeName = Messages.componentName(type, component.parameters());
        showCard(PropertyCard.forComponent(type, painters, typeName, component.label(), scheme));
        addSection("properties.section.general");
        // read once: these rows stay where they are when the panel's own edit asks the others again
        addExtensionRows(component, RowsPlace.BEFORE_LABEL, false);
        JTextField field = addTextRow(Messages.text("properties.label"), "label", component.label());
        ElementId id = component.id();
        int built = generation;
        Runnable applyLabel = () -> applyIfCurrent(built,
                () -> labelCommand(id, field).ifPresent(openDocument::execute));
        listenForCommit(field, applyLabel);
        textField = field;
        OrientationText.of(component.orientation())
                .ifPresent(text -> addRow(Messages.text("properties.orientation"), new JLabel(text)));
        if (type.parameters().isEmpty()) {
            pendingEdits = applyLabel;
            addExtensionRows(component);
            return;
        }
        ParameterForm form = new ParameterForm(type, component.parameters(), scheme);
        // the parameter rows join this panel's grid, so «Etiqueta» and the parameters share the same columns
        form.addRowsTo(this);
        Runnable applyParameters = () -> applyIfCurrent(built, () -> TunnelNames.executeRemembering(openDocument, id,
                () -> {
                    parametersCommand(id, type, form).ifPresent(openDocument::execute);
                    flushDirectionNotice();
                }));
        form.addCommitListener(applyParameters);
        parameterForm = form;
        // Both editors still pending (selection change, focus leaving the panel) are one user action: one undo step.
        pendingEdits = () -> applyIfCurrent(built, () -> TunnelNames.executeRemembering(openDocument, id,
                () -> {
                    executeTogether(Stream.of(labelCommand(id, field), parametersCommand(id, type, form))
                            .flatMap(Optional::stream).toList());
                    flushDirectionNotice();
                }));
        addExtensionRows(component);
    }

    /**
     * Asks the {@link ComponentRows} again after this panel's own edit, which keeps the editors: their rows describe
     * the parameters (a bus part's «Bits por pin» and summary after «Ancho» 8 → 6 must say «(el último de 2)»). The
     * error line stays under them.
     */
    private void reAddExtensionRows() {
        if (shown.size() != 1 || extensionRowParts.isEmpty()) {
            return;
        }
        Optional<Component> component = openDocument.document().component(shown.iterator().next());
        if (component.isEmpty()) {
            return;
        }
        extensionRowParts.forEach(this::remove);
        extensionRowParts.clear();
        extensionCommits.clear();
        remove(error);
        addExtensionRows(component.get());
        add(error, ERROR_CONSTRAINTS);
    }

    private void addExtensionRows(Component component) {
        addExtensionRows(component, RowsPlace.AFTER_PARAMETERS, true);
        addExtensionRows(component, RowsPlace.LAST, true);
    }

    private void addExtensionRows(Component component, RowsPlace place, boolean again) {
        int before = getComponentCount();
        Rows rows = new Rows() {
            @Override
            public void add(String caption, java.awt.Component editor) {
                addRow(caption, editor);
            }

            @Override
            public void addWide(java.awt.Component content) {
                PropertiesPanel.this.add(content, "span 2, growx, wmin 0");
            }

            @Override
            public void addSection(String title) {
                PropertiesPanel.this.add(new SectionHeader(title), "span 2, growx, wmin 0, gaptop 6");
            }

            @Override
            public void onCommit(Runnable commit) {
                (again ? extensionCommits : keptExtensionCommits).add(Objects.requireNonNull(commit, "commit"));
            }
        };
        for (ComponentRows contributor : List.copyOf(componentRows)) {
            if (contributor.place() == place) {
                contributor.addRows(component, rows);
            }
        }
        if (again) {
            extensionRowParts.addAll(List.of(getComponents()).subList(before, getComponentCount()));
        }
    }

    private void showText(TextLabel label) {
        showCard(PropertyCard.forElement(Messages.text("properties.textLabel"), "text-tool"));
        addSection("properties.section.general");
        // a note may hold several lines (IA.3): a one-line field would flatten them
        JLabel caption = new JLabel(Messages.text("properties.text"), ParameterIcons.labelIcon("text"),
                JLabel.LEADING);
        NoteTextArea area = new NoteTextArea(label.text());
        caption.setLabelFor(area);
        add(caption);
        add(area, "growx, wmin 0");
        ElementId id = label.id();
        int built = generation;
        Runnable apply = () -> applyIfCurrent(built, () -> labelCommand(id, area).ifPresent(openDocument::execute));
        area.addConfirmListener(apply);
        area.addFocusListener(FocusEvents.onLost(apply));
        noteArea = area;
        pendingEdits = apply;
        addNoteStyleRows(List.of(label));
    }

    /** The notes among the elements shown, in document order. */
    private List<TextLabel> shownNotes() {
        return openDocument.document().labels().stream().filter(note -> shown.contains(note.id())).toList();
    }

    /**
     * «Fondo», «Letra» and «Borde» for {@code notes}: each row shows the colour the notes share, or no choice when
     * they differ; a pick paints that part of every note, one undo step.
     */
    private void addNoteStyleRows(List<TextLabel> notes) {
        int built = generation;
        List<ElementId> ids = notes.stream().map(TextLabel::id).toList();
        Map<NoteStyle.Role, ColorSwatches<NoteColor>> rows = new EnumMap<>(NoteStyle.Role.class);
        for (NoteStyle.Role role : NoteStyle.Role.values()) {
            List<NoteColor> colors = notes.stream().map(note -> note.style().color(role)).distinct().toList();
            ColorSwatches<NoteColor> swatches = NoteColorSwatches.of(role, List.of(NoteColor.values()),
                    colors.getFirst(), scheme);
            if (colors.size() > 1) {
                swatches.showNoChoice();
            }
            swatches.addChoiceListener(() -> applyIfCurrent(built, () -> SetNoteStyleCommand.setting(
                    openDocument.document(), ids, role, swatches.selectedValue()).ifPresent(openDocument::execute)));
            addRow(NoteColorNames.of(role), "color", swatches);
            rows.put(role, swatches);
        }
        noteStyleRows = rows;
    }

    /** The swatches of {@code role} for the notes shown; null when no note is shown alone or with other notes only. */
    ColorSwatches<NoteColor> noteStyle(NoteStyle.Role role) {
        return noteStyleRows.get(role);
    }

    /**
     * A frame: title, colour and the rectangle in grid units (the lock is the padlock's and the ⋯ menu's). Each edit
     * is one undo step. X and Y move the frame, or the whole block when it is locked; the size is editable only while
     * unlocked.
     */
    private void showFrame(Frame frame) {
        showCard(PropertyCard.forElement(Messages.text("properties.frame"), "frame-tool"));
        addSection("properties.section.general");
        ElementId id = frame.id();
        int built = generation;
        JTextField field = addTextRow(Messages.text("properties.frameTitle"), "name", frame.title());
        Runnable applyTitle = () ->
                applyIfCurrent(built, () -> editFrame(id, now -> now.withTitle(field.getText().strip())));
        listenForCommit(field, applyTitle);
        textField = field;
        pendingEdits = applyTitle;

        ColorSwatches<FrameTint> color = frameTintSwatches(frame.tint());
        addRow(Messages.text("properties.frameColor"), "color", color);
        color.addChoiceListener(() -> applyIfCurrent(built, () -> editFrame(id,
                now -> now.withTint(color.selectedValue()))));
        frameColor = color;

        JSpinner x = spinner(frame.topLeft().x(), Integer.MIN_VALUE / 2);
        JSpinner y = spinner(frame.topLeft().y(), Integer.MIN_VALUE / 2);
        JSpinner width = spinner(frame.width(), Frame.MINIMUM_WIDTH);
        JSpinner height = spinner(frame.height(), Frame.MINIMUM_HEIGHT);
        addRow(Messages.text("properties.frameX"), x);
        addRow(Messages.text("properties.frameY"), y);
        addRow(Messages.text("properties.frameWidth"), width);
        addRow(Messages.text("properties.frameHeight"), height);
        x.addChangeListener(event -> applyIfCurrent(built, () -> moveFrame(id, (int) x.getValue(), null)));
        y.addChangeListener(event -> applyIfCurrent(built, () -> moveFrame(id, null, (int) y.getValue())));
        width.addChangeListener(event -> applyIfCurrent(built, () -> editFrame(id, now -> now.locked() ? now
                : now.withRectangle(now.topLeft(), (int) width.getValue(), now.height()))));
        height.addChangeListener(event -> applyIfCurrent(built, () -> editFrame(id, now -> now.locked() ? now
                : now.withRectangle(now.topLeft(), now.width(), (int) height.getValue()))));
        width.setEnabled(!frame.locked());
        height.setEnabled(!frame.locked());
        frameSpinners = new JSpinner[]{x, y, width, height};
    }

    /**
     * A sticky note: its paper colour and its kind («Texto» / «Lista»), each change one undo step (the text is edited
     * on the paper itself). While a locked frame holds the note both rows are disabled, as every edit of it is.
     */
    private void showStickyNote(StickyNote note) {
        showCard(PropertyCard.forElement(Messages.text("properties.stickyNote"), "sticky-note-tool"));
        addSection("properties.section.general");
        ElementId id = note.id();
        int built = generation;
        boolean editable = !StickyNoteLock.isLocked(openDocument, id);
        StickyNoteEdits edits = new StickyNoteEdits(openDocument);

        ColorSwatches<StickyColor> color = new ColorSwatches<>(List.of(StickyColor.values()), note.color(),
                StickyColorNames::of, paper -> Optional.of(scheme.get().stickyPaper(paper)));
        color.addChoiceListener(() -> applyIfCurrent(built, () -> edits.setColor(id, color.selectedValue())));
        for (int index = 0; index < StickyColor.values().length; index++) {
            color.swatch(index).setEnabled(editable);
        }
        addRow(Messages.text("properties.stickyColor"), "color", color);
        stickyColor = color;

        boolean checklist = note.content() instanceof StickyChecklist;
        JRadioButton text = new JRadioButton(Messages.text("stickyNotes.menu.text"), !checklist);
        JRadioButton list = new JRadioButton(Messages.text("stickyNotes.menu.list"), checklist);
        ButtonGroup kinds = new ButtonGroup();
        kinds.add(text);
        kinds.add(list);
        text.addActionListener(event -> applyIfCurrent(built, () -> edits.setKind(id, false)));
        list.addActionListener(event -> applyIfCurrent(built, () -> edits.setKind(id, true)));
        JPanel kind = new JPanel(new MigLayout("insets 0"));
        kind.setOpaque(false);
        kind.add(text);
        kind.add(list);
        text.setEnabled(editable);
        list.setEnabled(editable);
        addRow(Messages.text("properties.stickyKind"), kind);
        stickyKind = new JRadioButton[]{text, list};
    }

    /** The paper colour swatches of the sticky note shown; null when no sticky note is shown. */
    ColorSwatches<StickyColor> stickyColor() {
        return stickyColor;
    }

    /** «Texto» and «Lista» of the sticky note shown; null when no sticky note is shown. */
    JRadioButton[] stickyKind() {
        return stickyKind;
    }

    /**
     * One swatch per frame tint, painted opaque in the variant of the theme shown now (the frame itself is a veil of
     * it); «Sin color» is the crossed-out swatch.
     */
    private ColorSwatches<FrameTint> frameTintSwatches(FrameTint selected) {
        return new ColorSwatches<>(List.of(FrameTint.values()), selected, FrameTintNames::of, this::opaqueTint);
    }

    /** The tint as the swatch shows it, read from the scheme now (never kept); none for «Sin color». */
    private Optional<Color> opaqueTint(FrameTint tint) {
        if (tint == FrameTint.NONE) {
            return Optional.empty();
        }
        Color veil = scheme.get().frameTint(tint);
        return Optional.of(new Color(veil.getRed(), veil.getGreen(), veil.getBlue()));
    }

    private static JSpinner spinner(int value, int minimum) {
        return new JSpinner(new SpinnerNumberModel(value, minimum, Integer.MAX_VALUE / 2, 1));
    }

    private void showCard(PropertyCard shownCard) {
        card = shownCard;
        add(card, "span 2, growx, wmin 0, gapbottom 4");
    }

    /** A section's header across both columns (the first one sits right under the card). */
    private void addSection(String key) {
        add(new SectionHeader(Messages.text(key)), "span 2, growx, wmin 0, gaptop 6");
    }

    private void addRow(String caption, java.awt.Component editor) {
        addRow(caption, "", editor);
    }

    /** A row whose caption has the icon of the setting {@code parameterName} (an empty one for an unknown name). */
    private void addRow(String caption, String parameterName, java.awt.Component editor) {
        JLabel label = new JLabel(caption, ParameterIcons.labelIcon(parameterName), JLabel.LEADING);
        label.setLabelFor(editor);
        add(label);
        add(editor);
    }

    /** One undo step for {@code change} applied to the frame as it is now; nothing when it changes nothing. */
    private void editFrame(ElementId id, UnaryOperator<Frame> change) {
        openDocument.document().frame(id).ifPresent(current -> applyFrameChange(current, change));
        refreshFrameFields(id);
    }

    private void applyFrameChange(Frame current, UnaryOperator<Frame> change) {
        Frame next = change.apply(current);
        if (!next.equals(current)) {
            openDocument.execute(new ChangeFrameCommand(current, next));
        }
    }

    /** New X and/or Y: the frame moves alone, or with its contents when it is locked (one undo step). */
    private void moveFrame(ElementId id, Integer newX, Integer newY) {
        openDocument.document().frame(id).ifPresent(current -> moveFrameBy(current, newX, newY));
        refreshFrameFields(id);
    }

    private void moveFrameBy(Frame current, Integer newX, Integer newY) {
        int deltaX = newX == null ? 0 : newX - current.topLeft().x();
        int deltaY = newY == null ? 0 : newY - current.topLeft().y();
        if (deltaX == 0 && deltaY == 0) {
            return;
        }
        Set<ElementId> moved = FrameContents.withLockedBlocks(openDocument.document(), openDocument.registry(),
                Set.of(current.id()));
        // the canvas drag's command; the wires follow by the mode, as no key is held here
        selectionMoves.move(openDocument, selection, moved, deltaX, deltaY, selectionMoves.followMode());
    }

    /** Puts what the document holds into the editors (after our own edit nothing rebuilds the panel). */
    private void refreshFrameFields(ElementId id) {
        Optional<Frame> frame = openDocument.document().frame(id);
        if (frame.isEmpty() || frameSpinners == null) {
            return;
        }
        Frame now = frame.get();
        frameColor.select(now.tint());
        frameSpinners[0].setValue(now.topLeft().x());
        frameSpinners[1].setValue(now.topLeft().y());
        frameSpinners[2].setValue(now.width());
        frameSpinners[3].setValue(now.height());
        frameSpinners[2].setEnabled(!now.locked());
        frameSpinners[3].setEnabled(!now.locked());
    }

    ColorSwatches<FrameTint> frameColor() {
        return frameColor;
    }

    /** X, Y, Ancho, Alto. */
    JSpinner[] frameSpinners() {
        return frameSpinners;
    }

    private JTextField addTextRow(String caption, String parameterName, String value) {
        JLabel label = new JLabel(caption, ParameterIcons.labelIcon(parameterName), JLabel.LEADING);
        JTextField field = FragmentRefusingTransferHandler.install(new JTextField(value, 16));
        label.setLabelFor(field);
        add(label);
        add(field, "growx, wmin 0");
        field.setCaretPosition(0);
        return field;
    }

    private static void listenForCommit(JTextField field, Runnable apply) {
        field.addActionListener(event -> apply.run());
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent event) {
                apply.run();
                // a long text shows its start, not where the caret was left; a menu, a popup or another application
                // only borrows the focus, and the caret stays where the user was typing
                if (!event.isTemporary()) {
                    field.setCaretPosition(0);
                }
            }
        });
    }

    /** Runs {@code work} only for editors of the current build, never re-entrantly and never after dispose. */
    private void applyIfCurrent(int built, Runnable work) {
        if (disposed || built != generation || applying) {
            return;
        }
        applying = true;
        try {
            work.run();
        } finally {
            applying = false;
        }
    }

    /** The edit the text field asks for, if any; an empty free text only shows the error. */
    private Optional<Command> labelCommand(ElementId id, JTextComponent field) {
        Optional<DocumentElement> element = openDocument.document().element(id);
        if (element.isEmpty()) {
            return Optional.empty();
        }
        String text = field.getText().strip();
        String current = switch (element.get()) {
            case Component component -> component.label();
            case TextLabel label -> label.text();
            case Wire wire -> text;
            case Frame frame -> text;
            case StickyNote note -> text;
        };
        if (element.get() instanceof TextLabel && text.isEmpty()) {
            error.setText(Messages.text("properties.emptyText"));
            return Optional.empty();
        }
        error.setText(" ");
        return text.equals(current) ? Optional.empty() : Optional.of(new SetLabelCommand(id, text));
    }

    /** The edit the parameter form asks for, if any; an invalid value only shows the error. */
    private Optional<Command> parametersCommand(ElementId id, ComponentType type, ParameterForm form) {
        Optional<Component> component = openDocument.document().component(id);
        if (component.isEmpty()) {
            return Optional.empty();
        }
        Optional<String> problem = form.validationError();
        if (problem.isPresent()) {
            error.setText(problem.get());
            form.takeNotice();
            return Optional.empty();
        }
        error.setText(" ");
        form.showNormalizedText();
        Map<String, Object> current = type.resolveParameters(component.get().parameters());
        // a Constante's new «Mostrar como» keeps its bits: its value is written again in the new format
        Map<String, Object> values = ConstantFormatChange.keepingTheBits(type.id(), current,
                type.resolveParameters(form.rawValues()));
        if (values.equals(current)) {
            return Optional.empty();
        }
        Optional<String> refusal = PinJoinRefusal.of(openDocument, id, values);
        if (refusal.isPresent()) {
            // the control goes back to the part's value; the sentence stays until the selection or the part changes
            form.showValues(current);
            error.setText(refusal.get());
            return Optional.empty();
        }
        form.showTexts(values);
        Optional<String> formNotice = form.takeNotice();
        directionNotice = directionNotice(component.get(), values).or(() -> formNotice);
        if (!form.commitDescription().equals(ParameterForm.CONFIGURE)) {
            // a profile chosen or a «↺»: its own name in «Deshacer …» (a profiled part is never a tunnel)
            return Optional.of(ChangeParametersWithWiresCommand.of(openDocument.document(), openDocument.registry(),
                    id, values, form.commitDescription()));
        }
        // a tunnel whose name changed follows the rename rules (spec §7), as «Configurar…» does
        return Optional.of(TunnelNames.parametersCommand(openDocument, id, type, values));
    }

    /** What to say when {@code values} change the direction of tunnel {@code component}; empty for anything else. */
    private static Optional<String> directionNotice(Component component, Map<String, Object> values) {
        if (!Tunnels.isTunnel(component.typeId()) || Tunnels.isUndirected(component)
                == Tunnels.UNDIRECTED.equals(values.get(Tunnels.DIRECTION))) {
            return Optional.empty();
        }
        String name = Tunnels.nameOf(component);
        if (Tunnels.UNDIRECTED.equals(values.get(Tunnels.DIRECTION))) {
            return Optional.of(Messages.format("tunnel.direction.undirected", name));
        }
        boolean entrance = Tunnels.kindOf(component).orElseThrow() == TunnelKind.ENTRANCE;
        return Optional.of(Messages.format(entrance ? "tunnel.direction.entrance" : "tunnel.direction.exit", name));
    }

    private void flushDirectionNotice() {
        directionNotice.ifPresent(noticeSink);
        directionNotice = Optional.empty();
    }

    /** One undo step for whatever the editors asked for. */
    private void executeTogether(List<Command> commands) {
        if (commands.size() == 1) {
            openDocument.execute(commands.get(0));
        } else if (commands.size() > 1) {
            openDocument.execute(new CompositeCommand("command.configure", commands));
        }
    }

    private static int length(Wire wire) {
        return wire.isHorizontal() ? wire.end().x() - wire.start().x() : wire.end().y() - wire.start().y();
    }
}
