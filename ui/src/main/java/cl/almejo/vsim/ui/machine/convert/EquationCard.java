package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.ColoredExpression;
import cl.almejo.vsim.ui.karnaugh.GroupChip;
import cl.almejo.vsim.ui.karnaugh.GroupPalette;
import cl.almejo.vsim.ui.karnaugh.HoverState;
import cl.almejo.vsim.ui.karnaugh.KarnaughMaps;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One equation of step 4, always in the same shape: the signal's name as the title, its Karnaugh map when there is
 * one, the equation large with each term in its group's colour, and below it one line per term: its colour chip, the
 * term and what it means in state words (the bits it came from in the tooltip). The map is on the left with the
 * equation and its lines beside it when the card is wide enough, else on top, left-aligned ({@link #arrange}); without
 * a map the equation takes the whole width. The colour ties the three together
 * through one {@link HoverState}: pointing at a group, a term or a line lights the other two, and a click pins it.
 * With a map, «¿Por qué?» opens the algebra of the explained group.
 */
final class EquationCard extends JPanel {

    private static final String EXPANDED = " ▾";
    private static final String COLLAPSED = " ▸";
    /** The card's left and right inset. */
    private static final int SIDE = 12;
    /** Between the maps and the equation when they are side by side. */
    private static final int MAPS_GAP = 24;
    /** The equation and its lines need at least this much beside the maps; with less they go under them. */
    private static final int MINIMUM_WORDS_WIDTH = 360;

    /**
     * One line under the equation.
     *
     * @param colorIndex  the palette colour of the term (its index in the equation); -1 for a plain line without a
     *                    chip
     * @param term        the term as written in the equation (empty for a plain line)
     * @param explanation what it says, in state words
     * @param bits        the same in bits («Q2 = 0, N = 1»), for the tooltip; empty when there is none
     */
    record Line(int colorIndex, String term, String explanation, String bits) {

        Line {
            Objects.requireNonNull(term, "term");
            Objects.requireNonNull(explanation, "explanation");
            Objects.requireNonNull(bits, "bits");
        }

        /** A line without chip or term: the words of an equation read from arrows. */
        static Line plain(String words) {
            return new Line(-1, "", words, "");
        }
    }

    private final String title;
    private final ColoredExpression equation;
    private final JScrollPane equationScroll;
    private final List<Line> lines;
    private final List<JPanel> lineRows = new ArrayList<>();
    private final HoverState hover;
    private final KarnaughMaps maps;
    private final JToggleButton whyToggle = new JToggleButton();
    private final JTextArea why = Paragraphs.of("");
    /** The equation, its lines and «¿Por qué?», beside the maps or under them. */
    private final JPanel words;
    /** The maps and the {@link #words}, side by side or stacked ({@link #arrange}); unused without a map. */
    private final JPanel body = new JPanel(new MigLayout());
    private boolean mapsBeside;
    private boolean arranged;

    /** A card without a map. */
    EquationCard(String title, ColoredExpression equation, List<Line> lines) {
        this(title, equation, lines, new HoverState(), Optional.empty());
    }

    /**
     * @param hover what the card points at, shared with {@code maps}; nothing is explained until the mouse comes
     * @param maps  the equation's map, when it has one
     */
    EquationCard(String title, ColoredExpression equation, List<Line> lines, HoverState hover,
                 Optional<KarnaughMaps> maps) {
        super(new MigLayout("insets 8 " + SIDE + " 8 " + SIDE + ", fillx, wrap 1, hidemode 3", "[grow, fill]"));
        this.title = Objects.requireNonNull(title, "title");
        this.equation = Objects.requireNonNull(equation, "equation");
        this.lines = List.copyOf(lines);
        this.hover = hover;
        this.maps = maps.orElse(null);
        hover.setGroup(-1);
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, titleLabel.getFont().getSize2D() * 1.1f));
        add(titleLabel);
        equation.link(hover);
        equationScroll = new JScrollPane(equation, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        equationScroll.setBorder(BorderFactory.createEmptyBorder());
        equationScroll.setOpaque(false);
        equationScroll.getViewport().setOpaque(false);
        JPanel words = new JPanel(new MigLayout("insets 0, fillx, wrap 1, hidemode 3", "[grow, fill]"));
        words.setOpaque(false);
        words.add(equationScroll, Paragraphs.WRAP);
        this.lines.forEach(line -> {
            JPanel row = row(line);
            lineRows.add(row);
            words.add(row, Paragraphs.WRAP + ", gapleft 4");
        });
        boolean explainable = maps.isPresent() && !this.lines.isEmpty();
        whyToggle.putClientProperty("JButton.buttonType", "borderless");
        whyToggle.addActionListener(event -> explain());
        whyToggle.setVisible(explainable);
        JPanel whyRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        whyRow.setOpaque(false);
        whyRow.add(whyToggle);
        words.add(whyRow, "gapleft 4");
        why.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 0));
        words.add(why, Paragraphs.WRAP);
        this.words = words;
        if (this.maps == null) {
            add(words, Paragraphs.WRAP);
        } else {
            body.setOpaque(false);
            body.add(this.maps);
            body.add(words);
            add(body, Paragraphs.WRAP + ", gaptop 4");
            arrangeBeside(true);
        }
        hover.addListener(this::hoverChanged);
        explain();
    }

    /**
     * Lays the card out for {@code cardWidth}: the maps on the left with the equation and its lines beside them when
     * both fit, else the maps on top (left-aligned) and the words below. The step calls it before laying out its cards,
     * so resizing the dialog switches it.
     */
    void arrange(int cardWidth) {
        if (maps == null) {
            return;
        }
        int available = cardWidth - 2 * UIScale.scale(SIDE);
        int needed = maps.getPreferredSize().width + UIScale.scale(MAPS_GAP) + UIScale.scale(MINIMUM_WORDS_WIDTH);
        arrangeBeside(available >= needed);
    }

    private void arrangeBeside(boolean beside) {
        if (arranged && beside == mapsBeside) {
            return;
        }
        arranged = true;
        mapsBeside = beside;
        MigLayout layout = (MigLayout) body.getLayout();
        if (beside) {
            layout.setLayoutConstraints("insets 0, fillx, gap " + MAPS_GAP + " 8");
            layout.setColumnConstraints("[][grow, fill]");
            layout.setComponentConstraints(maps, "aligny top");
            layout.setComponentConstraints(words, "aligny top, " + Paragraphs.WRAP);
        } else {
            layout.setLayoutConstraints("insets 0, fillx, wrap 1, gap 0 8");
            layout.setColumnConstraints("[grow, fill]");
            layout.setComponentConstraints(maps, "growx 0, alignx left");
            layout.setComponentConstraints(words, Paragraphs.WRAP);
        }
        body.invalidate();
    }

    /** True when the maps are on the left with the equation beside them, false when they are on top. */
    boolean mapsBeside() {
        return maps != null && mapsBeside;
    }

    private JPanel row(Line line) {
        JPanel row = new JPanel(new MigLayout("insets 2 4 2 4, fillx, aligny center", "[][][grow, fill]")) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                if (line.colorIndex() >= 0 && line.colorIndex() == hover.group()) {
                    Graphics2D graphics2D = (Graphics2D) graphics.create();
                    try {
                        graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                                RenderingHints.VALUE_ANTIALIAS_ON);
                        GroupPalette.paintBand(graphics2D, line.colorIndex(),
                                new Rectangle(0, 0, getWidth(), getHeight()));
                    } finally {
                        graphics2D.dispose();
                    }
                }
            }
        };
        row.setOpaque(false);
        List<JComponent> parts = new ArrayList<>();
        if (line.colorIndex() >= 0) {
            parts.add(new GroupChip(line.colorIndex()));
            parts.add(new JLabel(line.term()));
            parts.forEach(row::add);
        }
        JTextArea explanation = Paragraphs.of(line.explanation());
        explanation.setOpaque(false);
        parts.add(explanation);
        row.add(explanation, line.colorIndex() >= 0 ? Paragraphs.WRAP : "skip 2, " + Paragraphs.WRAP);
        if (!line.bits().isEmpty()) {
            row.setToolTipText(line.bits());
            parts.forEach(part -> part.setToolTipText(line.bits()));
        }
        if (line.colorIndex() >= 0) {
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent event) {
                    pointAtLine(lines.indexOf(line));
                }

                @Override
                public void mousePressed(MouseEvent event) {
                    hover.togglePin(line.colorIndex());
                }
            };
            row.addMouseListener(mouse);
            parts.forEach(part -> part.addMouseListener(mouse));
        }
        return row;
    }

    /** The mouse came to line {@code index}: its group is explained (on the map and in the equation too). */
    void pointAtLine(int index) {
        int colorIndex = lines.get(index).colorIndex();
        if (colorIndex >= 0) {
            hover.setGroup(colorIndex);
        }
    }

    private void hoverChanged() {
        lineRows.forEach(JComponent::repaint);
        explain();
    }

    /** «¿Por qué?»: the algebra of the explained group, or how to choose one. */
    private void explain() {
        whyToggle.setText(Messages.text("karnaugh.groups.why") + (whyToggle.isSelected() ? EXPANDED : COLLAPSED));
        String text = whyText();
        if (!text.equals(why.getText())) {
            why.setText(text);
        }
        why.setVisible(whyToggle.isVisible() && whyToggle.isSelected());
        revalidate();
        repaint();
    }

    String title() {
        return title;
    }

    ColoredExpression equation() {
        return equation;
    }

    List<Line> lines() {
        return lines;
    }

    HoverState hover() {
        return hover;
    }

    Optional<KarnaughMaps> maps() {
        return Optional.ofNullable(maps);
    }

    /** The line lit with its group's colour, or -1 for none. */
    int highlightedLine() {
        for (int index = 0; index < lines.size(); index++) {
            int colorIndex = lines.get(index).colorIndex();
            if (colorIndex >= 0 && colorIndex == hover.group()) {
                return index;
            }
        }
        return -1;
    }

    /** What «¿Por qué?» says now: the explained group's algebra, or how to choose a group. */
    String whyText() {
        if (maps == null) {
            return "";
        }
        List<String> algebra = maps.why();
        return algebra.isEmpty() ? Messages.text("machine.convert.equations.whyHint") : String.join("\n", algebra);
    }

    JComponent lineRow(int index) {
        return lineRows.get(index);
    }
}
