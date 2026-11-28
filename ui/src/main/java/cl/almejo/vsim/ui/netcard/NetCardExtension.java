package cl.almejo.vsim.ui.netcard;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.PreferenceCheckItem;

/**
 * Ver ▸ «Resaltar la red al pasar»: a check box (shortcut id {@code view.highlightNet}, no default key) that mirrors
 * {@link AppPreferences#highlightNetOnHover()}, so every pane and window shows the same state. It sits right after
 * «Valores de los buses». The highlight and the signal card themselves are installed by {@link NetCardFeatures}.
 */
public final class NetCardExtension implements EditorExtension {

    static final String SHORTCUT = "view.highlightNet";

    private static final PreferenceCheckItem SWITCH = new PreferenceCheckItem("action.highlightNet",
            "highlightNet.searchTerms", MenuSlot.HIGHLIGHT_NET, SHORTCUT, AppPreferences::highlightNetOnHover,
            AppPreferences::setHighlightNetOnHover);

    @Override
    public Runnable install(EditorView view) {
        Teardown teardown = new Teardown();
        teardown.add(SWITCH.install(view));
        teardown.add(NetCardFeatures.install(view, view.services().preferences()));
        return teardown::run;
    }
}
