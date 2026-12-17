package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.theme.WrappedToolTip;

import javax.swing.Action;
import javax.swing.JMenuItem;
import java.awt.event.MouseEvent;

/** A menu item of «… hasta que cambie» whose tooltip, with the whole name of the wire, wraps when it is long. */
final class WireChangeItem extends JMenuItem {

    WireChangeItem(Action action) {
        super(action);
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        return WrappedToolTip.ofLong(getToolTipText());
    }
}
