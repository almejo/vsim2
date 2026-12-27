package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.machine.StateColor;
import cl.almejo.vsim.core.waveform.Trace;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.Keys;
import cl.almejo.vsim.ui.actions.ShownAcceleratorItem;
import cl.almejo.vsim.ui.actions.TextPrompt;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.EscapeClaims;
import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.problems.Blink;
import cl.almejo.vsim.ui.search.FindIcons;
import cl.almejo.vsim.ui.shortcuts.FixedKeys;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The waveform panel of one view (spec §3.2): toolbar, channel names with the value at the cursor, the traces and a
 * time ruler, all on one {@link TimeAxis}. A 33 ms timer runs only while the panel is on screen and has channels, and
 * repaints only when the document publishes a new {@link WaveformSnapshot}; nothing restarts after {@link #dispose()}.
 */
public final class WaveformPanel extends JPanel {

    static final int TIMER_MILLISECONDS = 33;
    static final double WHEEL_SCROLL_PIXELS = 60;
    static final double WHEEL_ZOOM_FACTOR = 1.25;
    private static final int SCALE_LABEL_MARGIN = 6;
    /** Removes the selected rows with the focus in the panel; the remove items of the row menus show it. */
    private static final KeyStroke REMOVE_KEY = FixedKeys.WAVEFORM_REMOVE_ROWS;
    private static final String REMOVE_SELECTED = "removeSelectedChannels";
    private static final String REMOVE_SELECTED_BACKSPACE = "removeSelectedChannelsWithBackspace";
    private static final String SELECT_EVERY_CHANNEL = "selectEveryChannel";
    private static final String ESCAPE = "escapeInTheWaveforms";
    /** The bits after the point «Punto fijo» offers in a bus row's menu (those under the channel's width). */
    private static final int[] FIXED_FRACTION_CHOICES = {2, 4, 8, 12, 16};

    private final OpenDocument openDocument;
    private final ProbeActions actions;
    private final Supplier<ColorScheme> scheme;
    private final TextPrompt prompt;
    private final Consumer<String> showInCircuit;
    private final TimeAxis axis = new TimeAxis();
    private final NowTravel travel;
    private final JToolBar toolBar = new JToolBar();
    private final JToggleButton followButton;
    private final PinToggle pinButton = new PinToggle();
    private final JLabel scaleLabel = new JLabel();
    private final JLabel selectedCountLabel = new JLabel();
    private final ChannelNameColumn names;
    private final WaveformPlot plot;
    private final TimeRuler ruler;
    private final JLabel titleLabel = new JLabel();
    private final List<JButton> headerButtons = new ArrayList<>();
    private WaveformChannels channels;
    private final Timer timer;
    private final Blink rowBlink;
    private BooleanSupplier animations = () -> true;
    private EscapeClaims escapeClaims = new EscapeClaims();
    private BooleanSupplier showing = this::isShowing;
    private WaveformSnapshot displayed = WaveformSnapshot.EMPTY;
    private final ChannelSelection selection = new ChannelSelection();
    private String blinkingProbe;
    private int repaintCount;
    private long shownTickSpacing = -1;
    private Object rowsKey;
    private List<ChannelRows.ChannelRow> cachedRows = List.of();
    private Map<String, LongFunction<String>> cachedValueNames = Map.of();
    private Map<String, LongFunction<Optional<StateColor>>> cachedValueColors = Map.of();
    /** Where the pointer is in the plot or the ruler, out of a drag. */
    private Optional<Pointer> pointer = Optional.empty();
    private boolean disposed;

    public WaveformPanel(OpenDocument openDocument, ProbeActions actions, Supplier<ColorScheme> scheme,
                         TextPrompt prompt, Consumer<String> showInCircuit, Runnable hide) {
        super(new BorderLayout());
        this.openDocument = openDocument;
        this.actions = actions;
        this.scheme = scheme;
        this.prompt = prompt;
        this.showInCircuit = showInCircuit;
        this.channels = new ProbeChannels(openDocument, this::displayName);
        this.travel = new NowTravel(openDocument, axis, this::displayed, this::axisChanged);
        this.names = new ChannelNameColumn(this);
        this.plot = new WaveformPlot(this);
        this.ruler = new TimeRuler(this);
        this.followButton = new JToggleButton(toolAction("waveform.follow", WaveformIcons.FOLLOW,
                this::followToggled));
        followButton.setHideActionText(true);
        followButton.setSelected(true);
        toolBar.setFloatable(false);
        titleLabel.putClientProperty("FlatLaf.style", "font: bold");
        titleLabel.setBorder(BorderFactory.createEmptyBorder(0, SCALE_LABEL_MARGIN, 0, SCALE_LABEL_MARGIN));
        titleLabel.setVisible(false);
        toolBar.add(titleLabel);
        toolBar.add(followButton);
        addTool(toolAction("waveform.zoomIn", WaveformIcons.ZOOM_IN, this::zoomIn));
        addTool(toolAction("waveform.zoomOut", WaveformIcons.ZOOM_OUT, this::zoomOut));
        addTool(toolAction("waveform.fitAll", WaveformIcons.FIT_ALL, this::fitAll));
        addTool(toolAction("waveform.showDelays", WaveformIcons.SHOW_DELAYS, this::showDelays));
        addTool(toolAction("waveform.clear", WaveformIcons.CLEAR, openDocument::clearWaveforms));
        toolBar.add(Box.createHorizontalGlue());
        selectedCountLabel.setBorder(BorderFactory.createEmptyBorder(0, SCALE_LABEL_MARGIN, 0, SCALE_LABEL_MARGIN));
        selectedCountLabel.setVisible(false);
        toolBar.add(selectedCountLabel);
        scaleLabel.setToolTipText(Messages.text("waveform.scaleTip"));
        scaleLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, SCALE_LABEL_MARGIN));
        toolBar.add(scaleLabel);
        toolBar.add(pinButton); // next to the cross: no text between the two icons
        addTool(toolAction("waveform.hide", FindIcons.CLOSE, hide));
        List.of(titleLabel, selectedCountLabel, scaleLabel).forEach(WaveformPanel::shrinkBeforeTheIcons);
        refreshScale();
        JScrollPane scroll = new JScrollPane(plot, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setRowHeaderView(names);
        scroll.setColumnHeaderView(ruler);
        add(toolBar, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        timer = new Timer(TIMER_MILLISECONDS, event -> timerTick());
        rowBlink = new Blink(names::repaint, this::animationsOn);
        bindSelectionKeys();
        addHierarchyListener(this::hierarchyChanged);
        updateTimer();
    }

    /** Came on screen or went out of it: the timer follows, and a drag of now ends out of sight. */
    private void hierarchyChanged(HierarchyEvent event) {
        if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) {
            return;
        }
        updateTimer();
        if (!isShowing()) {
            nowDrag().stop();
        }
    }

    /** Whether the row blink (going to a probe) may blink; with «No» the row stays lit, still, for the same time. */
    public void setAnimations(BooleanSupplier animations) {
        this.animations = animations;
    }

    /**
     * Where what dragging now has to say goes (a limit reached, why it cannot be dragged): the view's notices of the
     * history. {@code advanceKey} is the key of «Avanzar al próximo evento» now, which one of them names.
     */
    public void setNotices(Consumer<String> notices, Supplier<Optional<KeyStroke>> advanceKey) {
        travel.setNotices(notices, advanceKey);
    }

    /** Who gets an Esc pressed in the panel before it: the view's (a search that Esc stops). */
    public void setEscapeClaims(EscapeClaims escapeClaims) {
        this.escapeClaims = Objects.requireNonNull(escapeClaims, "escapeClaims");
    }

    /** The document's probes changed: rows, plot height and timer follow. */
    public void probesChanged() {
        if (disposed) {
            return;
        }
        rows(); // the title follows the rows
        selection.retain(channelIds());
        selectionChanged();
        names.revalidate();
        plot.revalidate();
        updateTimer();
        repaintAll();
    }

    /** Selects the row of {@code probeId} and scrolls it into view (a click on its marker in the canvas). */
    public void selectRow(String probeId) {
        if (disposed) {
            return;
        }
        int row = channelIds().indexOf(probeId);
        if (row < 0) {
            return;
        }
        selectProbe(probeId);
        plot.scrollRectToVisible(new Rectangle(0, row * WaveformPainter.rowHeight(), 1, WaveformPainter.rowHeight()));
    }

    /** Makes the row of {@code probeId} blink for about 1.5 s (an add found its net already shown). */
    public void blinkRow(String probeId) {
        if (disposed) {
            return;
        }
        blinkingProbe = probeId;
        rowBlink.start();
    }

    /**
     * After «Avanzar» (M6.1-B): the cursor goes to {@code time}, so the name column reads every channel there. With
     * «Seguir» off and {@code time} outside the plot, the plot centers on it.
     */
    public void placeCursorAtTime(long time) {
        if (disposed) {
            return;
        }
        axis.setCursor(time);
        double x = axis.xOf(time);
        if (!axis.isFollowing() && (x < 0 || x > axis.width())) {
            axis.centerOn(time);
        }
        axisChanged();
    }

    /** The pin of presentation mode (docked or behind the bottom edge); shown only while the mode is on. */
    public PinToggle pinButton() {
        return pinButton;
    }

    /**
     * The pin pressed, an upright red pushpin, while the panel is pinned; a tilted outline one otherwise. Icon only,
     * like its neighbours; the tooltip says what a press does.
     */
    void showPinned(boolean pinned) {
        pinButton.showPinned(pinned);
    }

    /** The time under the cursor, empty without a cursor. */
    public OptionalLong cursorTime() {
        return axis.cursor();
    }

    /** The names the rows show, in order. */
    public List<String> channelNames() {
        return rows().stream().map(ChannelRows.ChannelRow::name).toList();
    }

    /**
     * Shows {@code shown}'s rows instead of the ones shown now (a machine tab shows its copy's wave strip); the
     * returned restorer shows those again, and does nothing once another source replaced {@code shown}.
     */
    public Runnable showChannels(WaveformChannels shown) {
        WaveformChannels previous = channels;
        replaceChannels(shown);
        return () -> {
            if (channels == shown) {
                replaceChannels(previous);
            }
        };
    }

    /** What the toolbar says first («Onda de Detector 11»); empty for the document's probes. */
    public Optional<String> title() {
        rows(); // the title is made with the rows
        return titleLabel.isVisible() ? Optional.of(titleLabel.getText()) : Optional.empty();
    }

    /** Whether the panel has rows to show (the document's probes, or a machine copy's channels). */
    public boolean hasChannels() {
        return channels.hasChannels();
    }

    public void dispose() {
        nowDrag().stop();
        disposed = true;
        timer.stop();
        rowBlink.dispose();
        blinkingProbe = null;
    }

    // --- shared with the parts and the tests -------------------------------------------------------------------

    TimeAxis axis() {
        return axis;
    }

    WaveformSnapshot displayed() {
        return displayed;
    }

    /** Shows {@code snapshot}: the axis follows its time and every part repaints. */
    void display(WaveformSnapshot snapshot) {
        displayed = snapshot;
        axis.follow(snapshot.time(), snapshot.headTime());
        refreshScale();
        repaintAll();
    }

    /**
     * One timer step: re-checks that the timer is still needed and shows a new snapshot when there is one; when only
     * the circuit changed (a label, so a live channel name), only the names repaint.
     */
    void timerTick() {
        updateTimer();
        if (timer.isRunning()) {
            boolean namesChanged = !channels.rowsKey().equals(rowsKey);
            if (namesChanged) {
                rows(); // remembers what the names are now built from
            }
            WaveformSnapshot latest = channels.latest();
            travel.look();
            if (latest != displayed) {
                display(latest);
            } else if (namesChanged) {
                repaintCount++;
                names.repaint();
            }
        }
    }

    /** For tests: the on/off steps of a row blink. */
    Blink rowBlink() {
        return rowBlink;
    }

    /** Replaces the on-screen check, so headless tests can run the timer. */
    void overrideShowing(BooleanSupplier check) {
        showing = check;
        updateTimer();
    }

    boolean isTimerRunning() {
        return timer.isRunning();
    }

    int repaintCount() {
        return repaintCount;
    }

    List<ChannelRows.ChannelRow> rows() {
        Object key = channels.rowsKey();
        if (!key.equals(rowsKey)) {
            rowsKey = key;
            cachedRows = channels.rows();
            Map<String, LongFunction<String>> valueNames = new HashMap<>();
            for (ChannelRows.ChannelRow row : cachedRows) {
                channels.valueNames(row.probeId()).ifPresent(function -> valueNames.put(row.probeId(), function));
            }
            cachedValueNames = Map.copyOf(valueNames);
            Map<String, LongFunction<Optional<StateColor>>> valueColors = new HashMap<>();
            for (ChannelRows.ChannelRow row : cachedRows) {
                channels.valueColors(row.probeId()).ifPresent(function -> valueColors.put(row.probeId(), function));
            }
            cachedValueColors = Map.copyOf(valueColors);
            Optional<String> title = channels.title();
            titleLabel.setText(title.orElse(""));
            titleLabel.setVisible(title.isPresent());
        }
        return cachedRows;
    }

    /** Channel id to the names its values stand for, for the rows that have them (a machine's state row). */
    Map<String, LongFunction<String>> valueNames() {
        rows();
        return cachedValueNames;
    }

    /**
     * What the painters need besides the snapshot: now, at the mouse while it is dragged; usable while the history is
     * on and there are rows to see it move in; the part it does not reach; whether the pointer is over now, and drags
     * it.
     */
    WaveMarks marks() {
        return new WaveMarks(travel.now(), hasChannels() && travel.reasonAgainst().isEmpty(), isNowLit(),
                WithoutHistory.of(displayed, channelIds(), travel.oldestSaved(), axis, axis.width()),
                isDraggingNow());
    }

    /** Whether the line of now is being dragged: the mouse may go out of the panel, which stays where it is. */
    boolean isDraggingNow() {
        return nowDrag().isDragging();
    }

    /** The gesture that drags now. */
    NowDrag nowDrag() {
        return travel.drag();
    }

    /** Replaces what moves the view while now is dragged past a side, so tests never wait. */
    void useDragTicker(FrameTicker ticker, LongSupplier clock) {
        travel.useTicker(ticker, clock);
    }

    /** Whether a press at {@code point} of the plot or the ruler takes now: never out of sight, nor without rows. */
    boolean grabsNow(Point point, NowHandle.Zone zone) {
        int width = axis.width();
        int middle = WaveformPainter.nowMiddle(axis, travel.now(), width);
        return hasChannels() && middle >= 0 && middle <= width && NowHandle.grabs(middle, point, zone);
    }

    /** A place of the plot or of the ruler, in its own pixels. */
    private record Pointer(Point point, NowHandle.Zone zone) {
    }

    /** The pointer is at {@code point} of the plot or the ruler: now lights up while it is over it. */
    void pointerAt(Point point, NowHandle.Zone zone) {
        movePointer(Optional.of(new Pointer(point, zone)));
    }

    void pointerGone() {
        movePointer(Optional.empty());
    }

    private void movePointer(Optional<Pointer> moved) {
        boolean litBefore = isNowLit();
        pointer = moved;
        if (isNowLit() != litBefore) {
            repaintAll();
        }
    }

    /** Whether the pointer is over now, asked at each paint: the line also moves under a still pointer. */
    private boolean isNowLit() {
        return pointer.filter(at -> grabsNow(at.point(), at.zone())).isPresent();
    }

    /** What the pointer says over now: what dragging it does, or why it cannot be dragged. */
    String nowToolTip() {
        return travel.reasonAgainst().orElseGet(() -> Messages.text("waveform.now.drag"));
    }

    /** The plot lost the focus, as when another window comes to the front: the release may never come. */
    void mouseMayBeLost() {
        nowDrag().loseTheMouse();
    }

    /** Channel id to the colours its values have, for the rows that have them (a machine's state row). */
    Map<String, LongFunction<Optional<StateColor>>> valueColors() {
        rows();
        return cachedValueColors;
    }

    /** Whether the rows shown are ones the user adds and edits (the circuit's probes), not a machine's own wave. */
    boolean channelsEditable() {
        return channels.editable();
    }

    List<String> channelIds() {
        return rows().stream().map(ChannelRows.ChannelRow::probeId).toList();
    }

    /** Channel id to bus format, for the painter. */
    Map<String, String> formats() {
        Map<String, String> formats = new HashMap<>();
        for (ChannelRows.ChannelRow row : rows()) {
            formats.put(row.probeId(), row.format());
        }
        return formats;
    }

    ColorScheme scheme() {
        return scheme.get();
    }

    /** The one row ← / → follow: the last clicked of the selected rows. */
    Optional<String> selectedProbe() {
        return selection.primary();
    }

    /** Selects the row of {@code probeId} alone. */
    void selectProbe(String probeId) {
        selection.click(probeId);
        selectionChanged();
    }

    /** A left click on a row, in the names or the plot ({@link RowClick}). */
    void clickRow(String probeId, RowClick click) {
        selection.apply(click, probeId, channelIds());
        selectionChanged();
    }

    /** A right press on a row: a row outside the selection becomes the only one; a selected row keeps them all. */
    void rowPressedForMenu(String probeId) {
        if (!selection.contains(probeId)) {
            selectProbe(probeId);
        }
    }

    boolean isSelected(String probeId) {
        return selection.contains(probeId);
    }

    /** The selected channels, in row order. */
    List<String> selectedIds() {
        return selection.ids(channelIds());
    }

    /** «3 canales elegidos» while two or more rows are selected, else empty. */
    Optional<String> selectedCountText() {
        int count = selection.size();
        return count > 1 ? Optional.of(Messages.format("waveform.selectedCount", count)) : Optional.empty();
    }

    /** Whether the names or the plot has the focus: the selection is drawn in the selection color, else neutral. */
    boolean selectionFocused() {
        return names().isFocusOwner() || plot().isFocusOwner();
    }

    /** The names or the plot gained or lost the focus. */
    void selectionFocusChanged() {
        names.repaint();
    }

    /** Whether any channel row is selected. */
    private boolean hasSelection() {
        return !selection.isEmpty();
    }

    /** Never while now is dragged over those rows. */
    private boolean canRemoveSelected() {
        return channels.editable() && hasSelection() && !isDraggingNow();
    }

    /** Supr / Retroceso: removes the selected channels in one undo step; nothing stays selected. */
    void removeSelected() {
        if (!canRemoveSelected()) {
            return;
        }
        List<String> removed = selectedIds();
        selectNoChannel();
        actions.remove(removed);
    }

    /** Ctrl/⌘+A in the panel. */
    private void selectEveryChannel() {
        selection.selectAll(channelIds());
        selectionChanged();
    }

    /**
     * Esc in the panel does one thing: it goes to who claims it ({@link #setEscapeClaims}), else the drag of now going
     * on is cancelled, else no row stays chosen.
     */
    private void escape() {
        if (escapeClaims.serve()) {
            return;
        }
        if (isDraggingNow()) {
            nowDrag().cancel();
        } else {
            selectNoChannel();
        }
    }

    private boolean escapeDoesSomething() {
        return escapeClaims.isClaimed() || isDraggingNow() || hasSelection();
    }

    /** Esc in the panel, and after a remove. */
    private void selectNoChannel() {
        selection.clear();
        selectionChanged();
    }

    private void selectionChanged() {
        Optional<String> count = selectedCountText();
        selectedCountLabel.setVisible(count.isPresent());
        selectedCountLabel.setText(count.orElse(""));
        names.repaint();
    }

    /**
     * The panel's own keys, while the names or the plot has the focus (as ← / →, never on the canvas): Supr and
     * Retroceso remove the selected rows, Ctrl/⌘+A selects every row, Esc as {@link #escape}.
     */
    private void bindSelectionKeys() {
        Keys.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, REMOVE_KEY, REMOVE_SELECTED, this::canRemoveSelected,
                this::removeSelected);
        Keys.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, FixedKeys.WAVEFORM_REMOVE_ROWS_WITH_BACK_SPACE,
                REMOVE_SELECTED_BACKSPACE, this::canRemoveSelected, this::removeSelected);
        Keys.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, FixedKeys.WAVEFORM_SELECT_EVERY_ROW,
                SELECT_EVERY_CHANNEL, this::selectEveryChannel);
        Keys.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, FixedKeys.WAVEFORM_ESCAPE,
                ESCAPE, this::escapeDoesSomething, this::escape);
    }

    /** The probe of the row at {@code y}, if any. */
    Optional<String> probeAt(int y) {
        List<String> ids = channelIds();
        int row = y / WaveformPainter.rowHeight();
        return y >= 0 && row < ids.size() ? Optional.of(ids.get(row)) : Optional.empty();
    }

    /** Read at each call: {@link #setAnimations} replaces the supplier. */
    private boolean animationsOn() {
        return animations.getAsBoolean();
    }

    boolean isBlinkLit(String probeId) {
        return rowBlink.isLit() && probeId.equals(blinkingProbe);
    }

    /** A click in the plot: the cursor goes to the nearest edge of any channel within 4 px, else under the mouse. */
    void placeCursor(double x) {
        axis.setCursor(snappedTime(x));
        axisChanged();
    }

    /** The time under {@code x}, rounded; an edge of any channel within 4 px wins. */
    private long snappedTime(double x) {
        long floor = (long) Math.floor(axis.timeAt(x));
        List<Long> candidates = new ArrayList<>();
        for (Trace trace : ownTraces()) {
            trace.previousEdge(floor + 1).ifPresent(candidates::add);
            trace.nextEdge(floor).ifPresent(candidates::add);
        }
        return axis.snap(x, candidates);
    }

    /**
     * The menu of a right-click on the waves at {@code x}: «Llevar la simulación a este instante (t = …)», with its
     * reason as tooltip when it cannot. The cursor and the chosen rows stay as they are.
     */
    JPopupMenu plotMenu(int x) {
        long time = timeToJumpTo(x);
        JMenuItem item = new JMenuItem(Actions.of(
                Messages.format("waveform.now.goHere", TimeAxis.timeLabel(time)), () -> travel.jumpTo(time)));
        Optional<String> reason = travel.reasonAgainstJumpTo(time);
        item.setEnabled(reason.isEmpty());
        reason.ifPresent(item::setToolTipText);
        JPopupMenu menu = new JPopupMenu();
        menu.add(item);
        return menu;
    }

    /** As a click there ({@code x} snapped to an edge), but see {@link NowTravel#timeToJumpTo}. */
    private long timeToJumpTo(double x) {
        return travel.timeToJumpTo(snappedTime(x), Math.round(axis.timeAt(x)));
    }

    /** «t = 1 237 · Δt = 3»: the time under {@code x} and, with a cursor, the distance from it. */
    String hoverText(double x) {
        long time = Math.round(axis.timeAt(x));
        String text = TimeAxis.timeLabel(time);
        OptionalLong cursor = axis.cursor();
        return cursor.isPresent() ? text + " · Δt = " + TimeAxis.format(time - cursor.getAsLong()) : text;
    }

    /**
     * As {@link #hoverText(double)}; over a named row (a machine's state) the name of its value there comes first, in
     * full, «AMARILLO · t = 12», since a narrow band shows it shortened. Where the history does not reach, «sin
     * historia» goes before all that: its label under the rows needs a room there may not be.
     */
    String hoverText(double x, int y) {
        String text = valueAndTimeText(x, y);
        return marks().withoutHistory().filter(part -> part.contains(x)).isPresent()
                ? Messages.format("waveform.valueHover", Messages.text("waveform.noHistory"), text) : text;
    }

    private String valueAndTimeText(double x, int y) {
        String time = hoverText(x);
        Optional<String> channelId = probeAt(y);
        LongFunction<String> names = channelId.map(valueNames()::get).orElse(null);
        if (names == null) {
            return time;
        }
        long at = Math.round(Math.floor(axis.timeAt(x)));
        String name = displayed.trace(channelId.get()).flatMap(trace -> trace.valueAt(at))
                .map(value -> ChannelRows.valueText(Optional.of(value), Probe.FORMAT_HEX, names)).orElse("");
        return name.isEmpty() ? time : Messages.format("waveform.valueHover", name, time);
    }

    /**
     * ← / →: the cursor jumps to the previous / next edge of the selected row, scrolling it into view; not while now is
     * dragged, which holds the view.
     */
    void moveCursorToEdge(int direction) {
        if (isDraggingNow()) {
            return;
        }
        Optional<Trace> trace = selectedProbe().flatMap(displayed::trace);
        if (trace.isEmpty()) {
            return;
        }
        long from = axis.cursor().orElse(displayed.time());
        OptionalLong edge = direction < 0 ? trace.get().previousEdge(from) : trace.get().nextEdge(from);
        if (edge.isEmpty()) {
            return;
        }
        axis.setCursor(edge.getAsLong());
        double x = axis.xOf(edge.getAsLong());
        if (x < 0 || x > axis.width()) {
            axis.centerOn(edge.getAsLong());
        }
        axisChanged();
    }

    /**
     * Wheel = scroll time; Ctrl+wheel = zoom around the pointer, {@link #WHEEL_ZOOM_FACTOR} per notch, in proportion
     * to {@code rotation} (a trackpad sends many fractions of a notch); wheel up zooms in. A rotation of 0 does
     * nothing, nor any while now is dragged, which moves the view itself.
     */
    void wheel(double x, double rotation, boolean zoom) {
        if (rotation == 0 || isDraggingNow()) {
            return;
        }
        if (zoom) {
            axis.zoomAround(x, Math.pow(WHEEL_ZOOM_FACTOR, -rotation));
        } else {
            axis.scrollBy(rotation * WHEEL_SCROLL_PIXELS);
        }
        axisChanged();
    }

    /** The plot got {@code width} pixels wide: while following, the current time stays at the right edge. */
    void plotResized(int width) {
        axis.setWidth(width);
        axis.follow(displayed.time(), displayed.headTime());
        refreshScale();
        repaintAll();
    }

    /** A drag in the ruler. */
    void scrollBy(double pixels) {
        axis.scrollBy(pixels);
        axisChanged();
    }

    /** «historial desde t = …» once old events were dropped, else the current time. */
    String rulerToolTip() {
        OptionalLong complete = ownTraces().stream()
                .filter(Trace::truncated)
                .map(Trace::firstTime)
                .filter(OptionalLong::isPresent)
                .mapToLong(OptionalLong::getAsLong)
                .max();
        return complete.isPresent()
                ? Messages.format("waveform.historyFrom", TimeAxis.format(complete.getAsLong()))
                : TimeAxis.timeLabel(displayed.time());
    }

    void showInCircuit(String probeId) {
        showInCircuit.accept(probeId);
    }

    /**
     * The right-click menu of a row; for rows that cannot be edited (a machine copy's own channels) the same items,
     * off, each saying why.
     */
    Optional<JPopupMenu> menuOfRow(String probeId) {
        if (!channels.editable()) {
            return Optional.of(readOnlyRowMenu());
        }
        return Optional.of(selection.size() > 1 && selection.contains(probeId) ? selectionMenu() : rowMenu(probeId));
    }

    /**
     * The menu of a row among two or more selected ones: «Quitar 3 canales» acts on them all; what is for one channel
     * stays, off, saying why.
     */
    private JPopupMenu selectionMenu() {
        JPopupMenu menu = new JPopupMenu();
        menu.add(oneChannelOnly("waveform.rename"));
        menu.addSeparator();
        menu.add(oneChannelOnly("waveform.moveUp"));
        menu.add(oneChannelOnly("waveform.moveDown"));
        menu.addSeparator();
        menu.add(removeItem(Messages.format("waveform.removeSeveral", selection.size()), this::removeSelected));
        menu.add(removeAllItem());
        menu.addSeparator();
        menu.add(oneChannelOnly("waveform.showInCircuit"));
        return menu;
    }

    /** «Quitar» / «Quitar 3 canales», showing Supr, the key that does the same with the focus in the panel. */
    private static JMenuItem removeItem(String text, Runnable behavior) {
        Action action = Actions.of(text, behavior);
        action.putValue(Actions.SHOWN_ACCELERATOR, REMOVE_KEY);
        return new ShownAcceleratorItem(action);
    }

    private JMenuItem removeAllItem() {
        return new JMenuItem(Actions.of(Messages.text("waveform.removeAll"), actions::removeAll));
    }

    private static JMenuItem oneChannelOnly(String key) {
        Action action = Actions.of(Messages.text(key), () -> { });
        Actions.disabledBecause(action, () -> Messages.text("waveform.oneChannelOnly"));
        action.setEnabled(false);
        return new JMenuItem(action);
    }

    /** The row menu's items, off, with the reason as their tooltip; an empty key is a separator. */
    private static JPopupMenu readOnlyRowMenu() {
        JPopupMenu menu = new JPopupMenu();
        String reason = Messages.text("waveform.rowsNotEdited");
        for (String key : List.of("waveform.rename", "waveform.showAs", "", "waveform.moveUp", "waveform.moveDown",
                "", "waveform.remove", "waveform.removeAll", "", "waveform.showInCircuit")) {
            if (key.isEmpty()) {
                menu.addSeparator();
                continue;
            }
            JMenuItem item = new JMenuItem(Messages.text(key));
            item.setEnabled(false);
            item.setToolTipText(reason);
            menu.add(item);
        }
        return menu;
    }

    /** A double click on a row's name: shows its net in the circuit, for rows that can be edited (probes). */
    void rowDoubleClicked(String probeId) {
        if (channels.editable()) {
            showInCircuit(probeId);
        }
    }

    /** The right-click menu of a row (spec §3.2). */
    JPopupMenu rowMenu(String probeId) {
        JPopupMenu menu = new JPopupMenu();
        menu.add(new JMenuItem(Actions.of(Messages.text("waveform.rename"), () -> rename(probeId))));
        if (actions.isBus(probeId)) {
            menu.add(formatMenu(probeId));
        }
        menu.addSeparator();
        menu.add(new JMenuItem(Actions.of(Messages.text("waveform.moveUp"), () -> actions.moveUp(probeId))));
        menu.add(new JMenuItem(Actions.of(Messages.text("waveform.moveDown"), () -> actions.moveDown(probeId))));
        menu.addSeparator();
        menu.add(removeItem(Messages.text("waveform.remove"), () -> actions.remove(probeId)));
        menu.add(removeAllItem());
        menu.addSeparator();
        menu.add(new JMenuItem(Actions.of(Messages.text("waveform.showInCircuit"), () -> showInCircuit(probeId))));
        return menu;
    }

    /** «Mostrar como» of a bus row: every format, the float only at a width that has one, fixed point by bits. */
    private JMenu formatMenu(String probeId) {
        JMenu formatMenu = new JMenu(Messages.text("waveform.showAs"));
        int width = actions.busWidth(probeId);
        for (String format : List.of(Probe.FORMAT_HEX, Probe.FORMAT_ASCII, Probe.FORMAT_BINARY, Probe.FORMAT_OCTAL,
                Probe.FORMAT_DECIMAL, Probe.FORMAT_SIGNED, Probe.FORMAT_FLOAT)) {
            JMenuItem item = new JMenuItem(Actions.of(Messages.text(formatKey(format)),
                    () -> actions.setFormat(probeId, format)));
            // a width with no IEEE 754 format would only show hex: the choice is not offered as available
            item.setEnabled(!Probe.FORMAT_FLOAT.equals(format) || width == 16 || width == 32 || width == 64);
            formatMenu.add(item);
        }
        JMenu fixed = new JMenu(Messages.text("waveform.format.fixed"));
        for (int fractionBits : FIXED_FRACTION_CHOICES) {
            if (fractionBits < width) {
                String format = Probe.fixedFormat(fractionBits);
                fixed.add(new JMenuItem(Actions.of(Messages.format("waveform.format.fixedBits", fractionBits),
                        () -> actions.setFormat(probeId, format))));
            }
        }
        formatMenu.add(fixed);
        return formatMenu;
    }

    private static String formatKey(String format) {
        return switch (format) {
            case Probe.FORMAT_ASCII -> "waveform.format.ascii";
            case Probe.FORMAT_BINARY -> "waveform.format.binary";
            case Probe.FORMAT_OCTAL -> "waveform.format.octal";
            case Probe.FORMAT_DECIMAL -> "waveform.format.decimal";
            case Probe.FORMAT_SIGNED -> "waveform.format.signed";
            case Probe.FORMAT_FLOAT -> "waveform.format.float";
            default -> "waveform.format.hex";
        };
    }

    JToggleButton followButton() {
        return followButton;
    }

    /** «1 div = 50 t»: the simulation time between two ruler ticks, at the right end of the toolbar. */
    String scaleText() {
        return scaleLabel.getText();
    }

    JLabel scaleLabel() {
        return scaleLabel;
    }

    /** The toolbar button whose action is named {@code name} (the buttons show only their icon). */
    AbstractButton button(String name) {
        for (Component child : toolBar.getComponents()) {
            if (child instanceof AbstractButton button && button.getAction() != null
                    && name.equals(button.getAction().getValue(Action.NAME))) {
                return button;
            }
        }
        throw new IllegalArgumentException("no toolbar button " + name);
    }

    /** The action names of the toolbar buttons, in order. */
    List<String> toolBarTexts() {
        List<String> names = new ArrayList<>();
        for (Component child : toolBar.getComponents()) {
            if (child instanceof AbstractButton button && button.getAction() != null) {
                names.add((String) button.getAction().getValue(Action.NAME));
            }
        }
        return names;
    }

    ChannelNameColumn names() {
        return names;
    }

    WaveformPlot plot() {
        return plot;
    }

    TimeRuler ruler() {
        return ruler;
    }

    // --- private ---------------------------------------------------------------------------------------------

    /**
     * «Renombrar…» prefilled with the name the row shows. Accepting a live default name unchanged keeps it live; any
     * other non-blank text fixes the name, a blank one goes back to the live default.
     */
    private void rename(String probeId) {
        Optional<Probe> probe = openDocument.document().probes().stream()
                .filter(candidate -> candidate.id().equals(probeId))
                .findFirst();
        if (probe.isEmpty()) {
            return;
        }
        String shown = displayName(probe.get());
        prompt.ask(this, Messages.text("waveform.renameTitle"), Messages.text("waveform.renamePrompt"), shown)
                .filter(name -> !(probe.get().name().isBlank() && name.strip().equals(shown)))
                .ifPresent(name -> actions.rename(probeId, name));
    }

    private String displayName(Probe probe) {
        return ProbeNames.displayName(probe, openDocument.document(), openDocument.netlist(),
                openDocument.registry());
    }

    private void followToggled() {
        travel.letGo();
        axis.setFollowing(followButton.isSelected());
        axis.follow(displayed.time(), displayed.headTime());
        repaintAll();
    }

    private void zoomIn() {
        axis.zoomIn();
        axisChanged();
    }

    private void zoomOut() {
        axis.zoomOut();
        axisChanged();
    }

    /**
     * The traces of the displayed snapshot this panel's rows are made of. The recording holds more (every machine
     * copy's own channels, recorded for its tab), which never move the cursor, the fit or the history notice.
     */
    private List<Trace> ownTraces() {
        List<Trace> traces = new ArrayList<>();
        for (ChannelRows.ChannelRow row : rows()) {
            displayed.trace(row.probeId()).ifPresent(traces::add);
        }
        return traces;
    }

    private void replaceChannels(WaveformChannels shown) {
        channels = Objects.requireNonNull(shown, "shown");
        rowsKey = null;
        selection.clear();
        blinkingProbe = null;
        headerButtons.forEach(toolBar::remove);
        headerButtons.clear();
        int index = toolBar.getComponentIndex(scaleLabel);
        for (Action action : shown.headerActions()) {
            JButton button = new JButton(action);
            shrinkBeforeTheIcons(button);
            headerButtons.add(button);
            toolBar.add(button, index++);
        }
        toolBar.revalidate();
        toolBar.repaint();
        rows();
        if (!disposed) {
            display(shown.latest());
        }
        probesChanged();
    }

    private void fitAll() {
        OptionalLong first = ownTraces().stream()
                .map(Trace::firstTime)
                .filter(OptionalLong::isPresent)
                .mapToLong(OptionalLong::getAsLong)
                .min();
        if (first.isPresent()) {
            axis.fit(first.getAsLong(), displayed.time());
            axisChanged();
        }
    }

    private void showDelays() {
        axis.showDelays(axis.cursor().orElse(displayed.time()));
        axisChanged();
    }

    private void axisChanged() {
        followButton.setSelected(axis.isFollowing());
        refreshScale();
        repaintAll();
    }

    /** Rewrites the scale label, only when the ruler's tick spacing changed. */
    private void refreshScale() {
        long spacing = axis.tickSpacing();
        if (spacing != shownTickSpacing) {
            shownTickSpacing = spacing;
            scaleLabel.setText(Messages.format("waveform.scale", TimeAxis.format(spacing)));
        }
    }

    private void updateTimer() {
        boolean needed = !disposed && showing.getAsBoolean() && channels.hasChannels();
        if (needed && !timer.isRunning()) {
            timer.start();
        } else if (!needed && timer.isRunning()) {
            timer.stop();
        }
    }

    private void repaintAll() {
        repaintCount++;
        names.repaint();
        plot.repaint();
        ruler.repaint();
    }

    /** In a panel too narrow for the toolbar {@code text} is cut («…»), so the pin and the cross stay in sight. */
    private static void shrinkBeforeTheIcons(JComponent text) {
        text.setMinimumSize(new Dimension(0, 0));
    }

    private void addTool(Action action) {
        JButton button = new JButton(action);
        button.setHideActionText(true);
        button.getAccessibleContext().setAccessibleName((String) action.getValue(Action.NAME));
        toolBar.add(button);
    }

    /**
     * A toolbar action: {@code key} is its name (menus, accessibility, tests) and {@code key + "Tip"} its tooltip;
     * the 16 px icon {@code iconName} is what the button shows.
     */
    private static Action toolAction(String key, String iconName, Runnable behavior) {
        Action action = Actions.of(Messages.text(key), behavior);
        Icon icon = Icons.get(iconName, Icons.MENU_SIZE);
        action.putValue(Action.SMALL_ICON, icon);
        action.putValue(Action.LARGE_ICON_KEY, icon);
        action.putValue(Action.SHORT_DESCRIPTION, Messages.text(key + "Tip"));
        return action;
    }
}
