package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.RefreshWhileShown;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleContext;
import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The contents of a Game Boy chip in Propiedades (the core's, the system's and the video's panels), live: painted again
 * while it is on screen, as wide as the panel (never cut in a narrow one, up to {@link #MOST_GROWTH} times bigger in a
 * wide one). Its accessible name is set by the refresh, not when a reader asks for it.
 */
public final class GameBoyInspectorFaceView extends JComponent {

    /** The most a face grows past the interface's size to fill a wide panel. */
    static final double MOST_GROWTH = 2;
    private static final int REFRESH_MILLISECONDS = 200;

    private final Dimension unscaledSize;
    private final transient Consumer<Graphics2D> painting;
    private final transient Supplier<String> accessibleName;

    /**
     * A view called {@code name} of contents {@code unscaledSize} big at 100 %, which {@code painting} paints at the
     * graphics' scale and {@code accessibleName} names.
     */
    public GameBoyInspectorFaceView(String name, Dimension unscaledSize, Consumer<Graphics2D> painting,
                             Supplier<String> accessibleName) {
        this.unscaledSize = new Dimension(Objects.requireNonNull(unscaledSize, "unscaledSize"));
        this.painting = Objects.requireNonNull(painting, "painting");
        this.accessibleName = Objects.requireNonNull(accessibleName, "accessibleName");
        setName(name);
        setOpaque(false);
        refresh();
        RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::tick);
    }

    /**
     * How much contents {@code unscaledWidth} pixels wide at 100 % are scaled in a panel {@code availableWidth}
     * pixels wide when the interface is at {@code interfaceScale} (1 at 100 %): as wide as the panel, so its small
     * texts stay readable in a wide one, but never more than {@value #MOST_GROWTH} times the interface's scale.
     */
    static double scaleFor(int availableWidth, double interfaceScale, int unscaledWidth) {
        return Math.min(interfaceScale * MOST_GROWTH, (double) availableWidth / unscaledWidth);
    }

    /**
     * The accessible name of part {@code componentId} of type {@code typeId}: its type, the label the user gave it
     * (when it has one), then {@code summary}; the formats are {@code keyPrefix} + «accessibleName» or
     * «accessibleNameLabelled».
     */
    public static String accessibleName(OpenDocument openDocument, ElementId componentId, String typeId,
                                        String keyPrefix, String summary) {
        String typeName = Messages.componentName(typeId);
        String label = openDocument.document().component(componentId).map(Component::label).orElse("");
        return label.isBlank() ? Messages.format(keyPrefix + "accessibleName", typeName, summary)
                : Messages.format(keyPrefix + "accessibleNameLabelled", typeName, label, summary);
    }

    private double scale() {
        return scaleFor(getWidth(), UIScale.scale(1f), unscaledSize.width);
    }

    /** As wide as the contents are at the interface's size and as tall as they need to be at the width given. */
    @Override
    public Dimension getPreferredSize() {
        double interfaceScale = UIScale.scale(1f);
        int width = (int) Math.round(unscaledSize.width * interfaceScale);
        int availableWidth = getWidth() > 0 ? getWidth() : width;
        double scale = scaleFor(availableWidth, interfaceScale, unscaledSize.width);
        return new Dimension(width, (int) Math.ceil(unscaledSize.height * scale));
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        boolean widthChanged = width != getWidth();
        super.setBounds(x, y, width, height);
        if (widthChanged) {
            revalidate();
        }
    }

    @Override
    public AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() { };
        }
        return accessibleContext;
    }

    /** Sets the accessible name from the latest state. */
    void refresh() {
        getAccessibleContext().setAccessibleName(accessibleName.get());
    }

    private void tick() {
        refresh();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D painter = (Graphics2D) graphics.create();
        try {
            painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            double scale = scale();
            painter.scale(scale, scale);
            painting.accept(painter);
        } finally {
            painter.dispose();
        }
    }
}
