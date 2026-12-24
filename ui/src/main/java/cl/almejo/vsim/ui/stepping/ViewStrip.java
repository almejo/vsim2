package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.window.EditorView;

import java.util.Optional;

/** The strip over the circuit the view shows now (a machine's diagram takes its place too). */
final class ViewStrip implements WireSearchSession.Strip {

    private final EditorView view;
    private Optional<SearchStrip> shown = Optional.empty();

    ViewStrip(EditorView view) {
        this.view = view;
    }

    @Override
    public void show(String text, Runnable onStop) {
        if (shown.isEmpty()) {
            shown = Optional.of(new SearchStrip(view.shownCanvas()));
        }
        shown.get().show(text, onStop);
    }

    @Override
    public void hide() {
        shown.ifPresent(SearchStrip::hide);
        shown = Optional.empty();
    }
}
