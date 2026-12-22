package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoView;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyVideoFace;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** All 384 tiles (8000–97FF) together, as they are in the VRAM; a click chooses one. */
final class GameBoyTileGrid extends GameBoyLiveViewer {

    static final String NAME = "gameBoyVideo.tiles.grid";
    /** Screen pixels to a tile pixel, before the interface size. */
    private static final int PIXEL = 3;
    /** The line between tiles, so a light tile never melts into its neighbour. */
    private static final int GAP = 1;

    private final transient IntConsumer chosen;
    private transient BufferedImage picture;
    private int selected = -1;

    private record Key(Object vram, int palette) {
    }

    GameBoyTileGrid(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme, IntConsumer chosen) {
        super(source, scheme);
        this.chosen = chosen;
        setName(NAME);
        accessibleName(Messages.text("gameBoyVideo.tiles.accessibleGrid"));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                choose(tileAt(event.getX(), event.getY()));
            }
        });
        follow();
    }

    /** The edge of a tile on the screen. */
    int tileSide() {
        return GameBoyVideoView.TILE_SIZE * UIScale.scale(PIXEL);
    }

    /** From one tile's left edge to the next one's: the tile and the line between them. */
    int cell() {
        return tileSide() + UIScale.scale(GAP);
    }

    /** The tile under a point, or −1. */
    int tileAt(int x, int y) {
        int column = x / cell();
        int row = y / cell();
        if (x < 0 || y < 0 || column >= GameBoyVideoImages.GRID_COLUMNS || row >= GameBoyVideoImages.GRID_ROWS) {
            return -1;
        }
        return row * GameBoyVideoImages.GRID_COLUMNS + column;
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
        picture = GameBoyTones.image(GameBoyVideoImages.tileGrid(state),
                GameBoyVideoImages.GRID_COLUMNS * GameBoyVideoView.TILE_SIZE);
    }

    @Override
    public Dimension getPreferredSize() {
        int gap = UIScale.scale(GAP);
        return new Dimension(GameBoyVideoImages.GRID_COLUMNS * cell() - gap,
                GameBoyVideoImages.GRID_ROWS * cell() - gap);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D painter = (Graphics2D) graphics.create();
        painter.setColor(scheme().gridLineMajor());
        painter.fillRect(0, 0, getPreferredSize().width, getPreferredSize().height);
        int side = GameBoyVideoView.TILE_SIZE;
        for (int tile = 0; tile < GameBoyVideoView.TILE_COUNT; tile++) {
            int column = tile % GameBoyVideoImages.GRID_COLUMNS;
            int row = tile / GameBoyVideoImages.GRID_COLUMNS;
            int left = column * cell();
            int top = row * cell();
            painter.drawImage(picture, left, top, left + tileSide(), top + tileSide(), column * side, row * side,
                    (column + 1) * side, (row + 1) * side, null);
        }
        if (selected >= 0) {
            painter.setColor(GameBoyVideoFace.color(GameBoyVideoFace.Meaning.LINE_MARK, scheme()));
            painter.drawRect(selected % GameBoyVideoImages.GRID_COLUMNS * cell(),
                    selected / GameBoyVideoImages.GRID_COLUMNS * cell(), tileSide() - 1, tileSide() - 1);
        }
        painter.dispose();
    }

    /** The tile marked, or −1; for tests. */
    int selected() {
        return selected;
    }
}
