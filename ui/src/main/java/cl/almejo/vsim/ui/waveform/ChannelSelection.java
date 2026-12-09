package cl.almejo.vsim.ui.waveform;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The rows selected in the waveform panel, by channel id: a click selects one row, Ctrl+clic adds or takes away a row,
 * Mayús+clic selects the range from the last clicked row (the anchor), Ctrl+Mayús+clic adds that range. Ids that are
 * no longer channels leave it ({@link #retain}), so a delete on the canvas never leaves a selected row behind.
 */
final class ChannelSelection {

    private final Set<String> selected = new LinkedHashSet<>();
    private String anchor;

    /** A plain click: {@code probeId} alone, and the anchor of a later range. */
    void click(String probeId) {
        selected.clear();
        selected.add(probeId);
        anchor = probeId;
    }

    /** Ctrl+clic: {@code probeId} joins the selection or leaves it, and becomes the anchor. */
    void toggle(String probeId) {
        if (!selected.remove(probeId)) {
            selected.add(probeId);
        }
        anchor = probeId;
    }

    /** Applies a left click on {@code probeId}; {@code rows} gives the order a range follows. */
    void apply(RowClick click, String probeId, List<String> rows) {
        switch (click) {
            case SINGLE -> click(probeId);
            case TOGGLE -> toggle(probeId);
            case RANGE -> range(probeId, rows, false);
            case ADD_RANGE -> range(probeId, rows, true);
        }
    }

    /**
     * Mayús+clic: the rows from the anchor to {@code probeId} in {@code rows}' order, added to the selection with
     * Ctrl+Mayús+clic, instead of it otherwise. Without an anchor among the rows it is a plain click.
     */
    private void range(String probeId, List<String> rows, boolean added) {
        int from = anchor == null ? -1 : rows.indexOf(anchor);
        int to = rows.indexOf(probeId);
        if (from < 0 || to < 0) {
            click(probeId);
            return;
        }
        if (!added) {
            selected.clear();
        }
        selected.addAll(rows.subList(Math.min(from, to), Math.max(from, to) + 1));
    }

    /** Ctrl+A: every row. */
    void selectAll(List<String> rows) {
        selected.clear();
        selected.addAll(rows);
    }

    /** Esc, or after a remove: nothing selected, no anchor. */
    void clear() {
        selected.clear();
        anchor = null;
    }

    /** Keeps only the ids still in {@code existing}; the anchor too. */
    void retain(Collection<String> existing) {
        selected.retainAll(existing);
        if (anchor != null && !existing.contains(anchor)) {
            anchor = null;
        }
    }

    boolean contains(String probeId) {
        return selected.contains(probeId);
    }

    boolean isEmpty() {
        return selected.isEmpty();
    }

    int size() {
        return selected.size();
    }

    /** The selected ids in {@code rows}' order. */
    List<String> ids(List<String> rows) {
        return rows.stream().filter(selected::contains).toList();
    }

    /**
     * The one row ← / → follow: the anchor while it is selected, else the first selected one (in selection order), none
     * when nothing is selected.
     */
    Optional<String> primary() {
        if (anchor != null && selected.contains(anchor)) {
            return Optional.of(anchor);
        }
        return selected.stream().findFirst();
    }
}
