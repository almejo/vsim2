package cl.almejo.vsim.ui.sticky;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.StickyChecklist;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.TextFonts;
import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every sticky note of every bundled example is big enough for its whole text: the layout the canvas draws keeps every
 * word (it cuts the last row with «…» when the paper is too small). The examples are files, so their notes read the
 * same in Spanish and in English; the check runs under both bundles anyway.
 */
class BundledExampleNotesFitTest {

    /**
     * Fonts differ from system to system (a line is 13 px high on one, 14 on another, and glyphs are wider or
     * narrower), so the notes are measured with the canvas font made this much bigger: room to spare.
     */
    private static final float FONT_SAFETY = 1.2f;

    @Test
    void everyStickyNoteOfEveryBundledExampleShowsItsWholeTextEvenInABiggerFont() throws Exception {
        FontMetrics pessimistic = pessimisticMetrics();
        List<String> cut = new ArrayList<>();
        for (Locale language : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(language);
            for (String id : BundledExamples.ids()) {
                CircuitDocument document = BundledExamples.open(id, StandardComponentTypes.registry());
                for (StickyNote note : document.stickyNotes()) {
                    String drawn = StickyNoteLayout.of(note, pessimistic, GridPoint.PIXELS_PER_UNIT).lines().stream()
                            .map(StickyNoteLayout.Line::text).collect(Collectors.joining());
                    if (!withoutSpaces(drawn).equals(withoutSpaces(textOf(note)))) {
                        cut.add(id + " (note " + note.id() + ", " + language + ", " + note.width() + "x"
                                + note.height() + ")");
                    }
                }
            }
        }
        Messages.initialize(Messages.SPANISH);
        assertThat(cut).as("notes whose text is cut").isEmpty();
    }

    private static FontMetrics pessimisticMetrics() {
        Font bigger = TextFonts.labelFont().deriveFont(TextFonts.labelFont().getSize2D() * FONT_SAFETY);
        Graphics2D scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        try {
            scratch.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            return scratch.getFontMetrics(bigger);
        } finally {
            scratch.dispose();
        }
    }

    private static String textOf(StickyNote note) {
        return switch (note.content()) {
            case StickyText text -> text.text();
            case StickyChecklist checklist -> checklist.items().stream().map(item -> item.text())
                    .collect(Collectors.joining());
        };
    }

    private static String withoutSpaces(String text) {
        return text.replaceAll("\\s+", "");
    }
}
