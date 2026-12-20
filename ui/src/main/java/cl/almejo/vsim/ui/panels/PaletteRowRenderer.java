package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.PalettePanel.TopSection;
import cl.almejo.vsim.ui.panels.PalettePanel.UserComponent;
import cl.almejo.vsim.ui.panels.PalettePanel.UserSection;

import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import java.awt.Component;

/** Draws the palette rows: component icon and name, the section headers and the favourite stars. */
final class PaletteRowRenderer extends DefaultTreeCellRenderer {
    private final PalettePanel panel;

    PaletteRowRenderer(PalettePanel panel) {
        this.panel = panel;
    }

    @Override
    public Component getTreeCellRendererComponent(JTree owner, Object value, boolean selected, boolean expanded,
                                                  boolean leaf, int row, boolean focused) {
        super.getTreeCellRendererComponent(owner, value, selected, expanded, leaf, row, focused);
        Object item = ((DefaultMutableTreeNode) value).getUserObject();
        setDisabledIcon(null); // the renderer is shared: a disabled entry's icon must not stay for the next row
        setEnabled(owner.isEnabled() && item != TopSection.EMPTY && item != TopSection.NO_RESULTS
                && !panel.isDisabled(item));
        getAccessibleContext().setAccessibleName(PalettePanel.isEntryItem(item) ? panel.accessibleName(item) : null);
        if (item instanceof PaletteEntry entry) {
            setText(entry.name());
            setIcon(panel.icon(entry));
            setToolTipText(PalettePanel.help(entry));
        } else if (item instanceof UserComponent component) {
            setText(Messages.componentName(component.type()));
            setIcon(panel.icon(component.type()));
            setToolTipText(null);
        }
        if (panel.isDisabled(item)) {
            setDisabledIcon(getIcon()); // the text greys; the drawing stays recognisable
            setToolTipText(panel.disabledReason(PalettePanel.idOf(item)).orElse(null)); // why it cannot go here
        }
        if (item instanceof TopSection section) {
            setText(Messages.text(switch (section) {
                case FAVORITES -> "palette.favorites";
                case EMPTY -> "palette.favorites.empty";
                case NO_RESULTS -> "palette.noResults";
                case RECENT -> "palette.recent";
            }));
            setIcon(switch (section) {
                case FAVORITES -> new FavoriteStar(true, selected);
                case EMPTY, NO_RESULTS -> null;
                case RECENT -> new RecentIcon(selected);
            });
            setToolTipText(null);
        } else if (item instanceof UserSection section) {
            plainHeading(section.title());
        } else if (item instanceof ComponentSubcategory subcategory) {
            plainHeading(Messages.subcategoryName(subcategory));
        } else if (item instanceof ComponentCategory category) {
            plainHeading(Messages.categoryName(category));
        }
        return this;
    }

    /** A heading row: its text alone, with no icon and no tooltip. */
    private void plainHeading(String text) {
        setText(text);
        setIcon(null);
        setToolTipText(null);
    }
}
