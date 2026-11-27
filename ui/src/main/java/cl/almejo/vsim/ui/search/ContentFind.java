package cl.almejo.vsim.ui.search;

import cl.almejo.vsim.core.search.CompiledQuery;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What the find bar searches while the view shows another content instead of its circuit panes (a machine's diagram):
 * the content finds its own things, highlights them and takes the view to one. Offered through a
 * {@link cl.almejo.vsim.ui.window.ContentSlot} of the view. EDT only.
 */
public interface ContentFind {

    /**
     * One match: {@code key} identifies the thing across searches (so the current match stays current while it still
     * matches), {@code where} is what the bar says under the counter (empty for nothing).
     */
    record Match(Object key, String where) {
    }

    /** Every match of {@code query}, in reading order; none for a query that matches nothing. */
    List<Match> find(CompiledQuery query);

    /** Highlights {@code matches}, {@code current} more strongly; both empty clears the highlight. */
    void show(Set<Object> matches, Optional<Object> current);

    /** Selects {@code key}'s thing alone and brings it into view. */
    void goTo(Object key);
}
