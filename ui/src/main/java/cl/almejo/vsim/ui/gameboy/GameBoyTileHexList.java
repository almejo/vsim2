package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.paint.GameBoyCoreTexts;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoView;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** One row per tile: its address, the tile drawn and its 16 bytes; a click chooses one. Meant for a scroll pane. */
final class GameBoyTileHexList extends GameBoyRowList {

    static final String NAME = "gameBoyVideo.tiles.hex";
    private static final int PIXEL = 2;
    private static final int PADDING = 4;
    private static final int SELECTION_ALPHA = 70;
    private static final int ADDRESS_CHARACTERS = 6;

    private final transient IntConsumer chosen;
    private final transient BufferedImage[] pictures = new BufferedImage[GameBoyVideoView.TILE_COUNT];
    private final transient String[] bytes = new String[GameBoyVideoView.TILE_COUNT];
    private int selected = -1;

    private record Key(Object vram, int palette) {
    }

    GameBoyTileHexList(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme, IntConsumer chosen) {
        super(source, scheme);
        this.chosen = chosen;
        setName(NAME);
        accessibleName(Messages.text("gameBoyVideo.tiles.accessibleHex"));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                choose(tileAt(event.getY()));
            }
        });
        follow();
    }

    /** The height of a row. */
    @Override
    int rowHeight() {
        return GameBoyVideoView.TILE_SIZE * UIScale.scale(PIXEL) + 2 * UIScale.scale(PADDING);
    }

    /** The tile of the row at height {@code y}, or −1. */
    int tileAt(int y) {
        return rowAt(y, GameBoyVideoView.TILE_COUNT);
    }

    void choose(int tile) {
        if (tile >= 0) {
            selected = tile;
            repaint();
            chosen.accept(tile);
        }
    }

    @Override
    Object keyOf(GameBoyVideoState state) {
        return new Key(state.vram(), state.registers().bgp());
    }

    @Override
    void rebuild(GameBoyVideoState state) {
        for (int number = 0; number < GameBoyVideoView.TILE_COUNT; number++) {
            pictures[number] = GameBoyTones.image(GameBoyVideoImages.tile(state, number),
                    GameBoyVideoView.TILE_SIZE);
            bytes[number] = hex(state, number);
        }
    }

    /** The 16 bytes of a tile as hexadecimal pairs. */
    static String hex(GameBoyVideoState state, int number) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < GameBoyVideoView.BYTES_PER_TILE; index++) {
            text.append(index == 0 ? "" : " ").append(GameBoyCoreTexts.hex(GameBoyVideoView.tileByte(state, number,
                    index), 2));
        }
        return text.toString();
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(textFont());
        int width = UIScale.scale(PADDING) * 4 + metrics.stringWidth("0".repeat(ADDRESS_CHARACTERS))
                + GameBoyVideoView.TILE_SIZE * UIScale.scale(PIXEL) + metrics.stringWidth(bytes[0]);
        return new Dimension(width, GameBoyVideoView.TILE_COUNT * rowHeight());
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D painter = (Graphics2D) graphics.create();
        ColorScheme colors = scheme();
        painter.setFont(textFont());
        FontMetrics metrics = painter.getFontMetrics();
        int[] visible = rowsInView(painter, GameBoyVideoView.TILE_COUNT);
        int padding = UIScale.scale(PADDING);
        int side = GameBoyVideoView.TILE_SIZE * UIScale.scale(PIXEL);
        int pictureLeft = padding + metrics.stringWidth("0".repeat(ADDRESS_CHARACTERS)) + padding;
        for (int number = visible[0]; number <= visible[1]; number++) {
            int top = number * rowHeight();
            if (number == selected) {
                tint(painter, colors.selection(), SELECTION_ALPHA, top);
            }
            int baseline = baseline(painter, top);
            painter.setColor(colors.text());
            painter.drawString(GameBoyCoreTexts.hex(GameBoyVideoView.tileAddress(number), 4), padding, baseline);
            painter.drawImage(pictures[number], pictureLeft, top + padding, side, side, null);
            painter.drawString(bytes[number], pictureLeft + side + padding, baseline);
        }
        painter.dispose();
    }

    /** The tile marked, or −1; for tests. */
    int selected() {
        return selected;
    }
}
