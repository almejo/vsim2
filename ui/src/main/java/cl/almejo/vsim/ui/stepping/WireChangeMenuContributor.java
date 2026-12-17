package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.ui.actions.ContextMenuContributor;
import cl.almejo.vsim.ui.canvas.Selection;

import javax.swing.Action;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.awt.geom.Point2D;
import java.util.Optional;

/**
 * The right click on a wire (spec 2026-12-16-hasta-que-cambie-un-cable §3.1): «Avanzar hasta que cambie» and
 * «Retroceder hasta que cambie», first in the menu, in a group of their own. They are the actions of the toolbar
 * buttons and the keys, so each says its reason when it cannot; the right click has already selected the wire, which
 * is what they watch.
 */
final class WireChangeMenuContributor implements ContextMenuContributor {

    private final Action advance;
    private final Action rewind;

    WireChangeMenuContributor(Action advance, Action rewind) {
        this.advance = advance;
        this.rewind = rewind;
    }

    @Override
    public boolean leads() {
        return true;
    }

    @Override
    public void contribute(JPopupMenu menu, Optional<DocumentElement> target, Selection selection,
                           Point2D gridPosition) {
        if (target.isPresent() && target.get() instanceof Wire) {
            menu.add(new JMenuItem(advance));
            menu.add(new JMenuItem(rewind));
        }
    }
}
