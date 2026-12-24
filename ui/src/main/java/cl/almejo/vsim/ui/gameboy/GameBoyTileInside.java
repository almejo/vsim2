package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.paint.GameBoyCoreTexts;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoView;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import java.awt.Dimension;
import java.awt.Graphics;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * «Ficha N por dentro»: per pixel row its address, its two bytes, the eight pixels drawn almost touching (a thin line
 * between them) and their colour numbers, read from the bytes (the first byte gives the low bit, the second the high
 * one; the leftmost pixel is bit 7). Follows the bytes while shown.
 */
final class GameBoyTileInside extends GameBoyLiveViewer {

    static final String NAME = "gameBoyVideo.tiles.inside";
    static final String TITLE_NAME = "gameBoyVideo.tiles.insideTitle";

    private static final int COLUMNS = 8;
    private static final int CELL = 14;
    private static final int GAP = 1;

    private final JLabel title = new JLabel();
    private final List<JLabel[]> rows = new ArrayList<>();
    private final List<PixelStrip> strips = new ArrayList<>();
    private int tile = -1;

    private record Key(int tile, Object vram, int palette) {
    }

    GameBoyTileInside(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme) {
        super(source, scheme);
        setName(NAME);
        setLayout(new MigLayout("insets 4, gap 8 2, wrap 4", "[][][][]"));
        title.setName(TITLE_NAME);
        add(title, "span 4");
        add(new JLabel(Messages.text("gameBoyVideo.tiles.inside.address")));
        add(new JLabel(Messages.text("gameBoyVideo.tiles.inside.bytes")));
        add(new JLabel(Messages.text("gameBoyVideo.tiles.inside.pixels")));
        add(new JLabel(Messages.text("gameBoyVideo.tiles.inside.colours")));
        for (int row = 0; row < GameBoyVideoView.TILE_SIZE; row++) {
            JLabel[] labels = {new JLabel(), new JLabel(), new JLabel()};
            PixelStrip strip = new PixelStrip();
            add(labels[0]);
            add(labels[1]);
            add(strip);
            add(labels[2]);
            rows.add(labels);
            strips.add(strip);
        }
        GameBoyNote note = new GameBoyNote(Messages.text("gameBoyVideo.tiles.insideNote"));
        note.setName("gameBoyVideo.tiles.insideNote");
        add(note, "span 4, growx, wmin 10");
        follow();
    }

    /** Shows tile {@code number} (0–383) from now on. */
    void show(int number) {
        tile = number;
        refresh();
    }

    @Override
    Object keyOf(GameBoyVideoState state) {
        return new Key(tile, state.vram(), state.registers().bgp());
    }

    @Override
    void rebuild(GameBoyVideoState state) {
        if (tile < 0) {
            title.setText(Messages.text("gameBoyVideo.tiles.insideNone"));
            rows.forEach(labels -> {
                for (JLabel label : labels) {
                    label.setText("");
                }
            });
            strips.forEach(strip -> strip.show(new int[0]));
            accessibleName(Messages.text("gameBoyVideo.tiles.insideNone"));
            return;
        }
        String address = GameBoyCoreTexts.hex(GameBoyVideoView.tileAddress(tile), 4);
        title.setText(Messages.format("gameBoyVideo.tiles.insideTitle", tile, address));
        accessibleName(title.getText());
        for (int row = 0; row < GameBoyVideoView.TILE_SIZE; row++) {
            int index = row * GameBoyVideoView.BYTES_PER_ROW;
            int[] tones = new int[COLUMNS];
            StringBuilder colours = new StringBuilder();
            for (int column = 0; column < COLUMNS; column++) {
                int colour = GameBoyVideoView.tileColour(state, tile, row, column);
                tones[column] = GameBoyVideoView.tone(state.registers().bgp(), colour);
                colours.append(column == 0 ? "" : " ").append(colour);
            }
            JLabel[] labels = rows.get(row);
            labels[0].setText(GameBoyCoreTexts.hex(GameBoyVideoView.tileAddress(tile) + index, 4));
            labels[1].setText(GameBoyCoreTexts.hex(GameBoyVideoView.tileByte(state, tile, index), 2) + " "
                    + GameBoyCoreTexts.hex(GameBoyVideoView.tileByte(state, tile, index + 1), 2));
            labels[2].setText(colours.toString());
            strips.get(row).show(tones);
        }
    }

    /** The tile shown, or −1; for tests. */
    int tile() {
        return tile;
    }

    /** The tones of the pixel row {@code row}, for tests. */
    int[] tonesOfRow(int row) {
        return strips.get(row).tones;
    }

    /** The eight pixels of a row, each a square of its green with a thin gap between them. */
    private static final class PixelStrip extends javax.swing.JComponent {

        private int[] tones = new int[0];

        void show(int[] newTones) {
            tones = newTones;
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(COLUMNS * UIScale.scale(CELL), UIScale.scale(CELL));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            int cell = UIScale.scale(CELL);
            int gap = UIScale.scale(GAP);
            for (int column = 0; column < tones.length; column++) {
                graphics.setColor(GameBoyTones.color(tones[column]));
                graphics.fillRect(column * cell, 0, cell - gap, cell - gap);
            }
        }
    }
}
