package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoView;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyVideoFace;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The 40 entries of the OAM, one per row: number, the tile drawn as on the screen (flipped, with its palette, tone 0
 * transparent, 8 × 16 when LCDC says so), Y, X, tile and options. The ones on the current line (LY) are marked.
 * Meant for a scroll pane.
 */
final class GameBoySpriteList extends GameBoyRowList {

    static final String NAME = "gameBoyVideo.sprites.list";
    private static final int PIXEL = 2;
    private static final int PADDING = 3;
    private static final int MARK_ALPHA = 60;
    private static final int[] COLUMN_CHARACTERS = {3, 0, 4, 4, 4};
    private static final int OPTIONS_CHARACTERS = 30;

    private final transient List<GameBoyVideoView.Sprite> sprites = new ArrayList<>();
    private final transient List<BufferedImage> pictures = new ArrayList<>();
    private int height = GameBoyVideoView.TILE_SIZE;

    private record Key(Object oam, Object vram, int lcdc, int obp0, int obp1, int line) {
    }

    GameBoySpriteList(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme) {
        super(source, scheme);
        setName(NAME);
        follow();
    }

    @Override
    Object keyOf(GameBoyVideoState state) {
        return new Key(state.oam(), state.vram(), state.registers().lcdc(), state.registers().obp0(),
                state.registers().obp1(), state.line());
    }

    @Override
    void rebuild(GameBoyVideoState state) {
        sprites.clear();
        pictures.clear();
        height = GameBoyVideoView.spriteHeight(state);
        for (GameBoyVideoView.Sprite sprite : GameBoyVideoView.sprites(state)) {
            sprites.add(sprite);
            pictures.add(GameBoyTones.image(GameBoyVideoImages.sprite(state, sprite), GameBoyVideoView.TILE_SIZE));
        }
        long onLine = sprites.stream().filter(GameBoyVideoView.Sprite::onLine).count();
        accessibleName(Messages.format("gameBoyVideo.sprites.accessible", sprites.size(), state.line(), onLine));
    }

    /** The options of a sprite in words: flips, priority and the palette it uses. */
    static String options(GameBoyVideoView.Sprite sprite) {
        List<String> words = new ArrayList<>();
        if (sprite.flipX()) {
            words.add(Messages.text("gameBoyVideo.sprites.flipX"));
        }
        if (sprite.flipY()) {
            words.add(Messages.text("gameBoyVideo.sprites.flipY"));
        }
        if (sprite.behindBackground()) {
            words.add(Messages.text("gameBoyVideo.sprites.behind"));
        }
        words.add(sprite.secondPalette() ? "OBP1" : "OBP0");
        return String.join(", ", words);
    }

    @Override
    int rowHeight() {
        return height * UIScale.scale(PIXEL) + 2 * UIScale.scale(PADDING);
    }

    /** The left edge of column {@code column} (0 = number, 1 = picture, 2 = Y, 3 = X, 4 = tile, 5 = options). */
    int columnLeft(int column) {
        FontMetrics metrics = getFontMetrics(textFont());
        int padding = UIScale.scale(PADDING);
        int left = padding;
        for (int index = 0; index < column; index++) {
            left += (index == 1 ? GameBoyVideoView.TILE_SIZE * UIScale.scale(PIXEL)
                    : metrics.stringWidth("0".repeat(COLUMN_CHARACTERS[index]))) + padding;
        }
        return left;
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(textFont());
        return new Dimension(columnLeft(5) + metrics.stringWidth("0".repeat(OPTIONS_CHARACTERS)),
                GameBoyVideoView.SPRITE_COUNT * rowHeight());
    }

    /** The headers' texts, in column order. */
    static List<String> headers() {
        return List.of("#", Messages.text("gameBoyVideo.sprites.picture"), "Y", "X",
                Messages.text("gameBoyVideo.sprites.tile"), Messages.text("gameBoyVideo.sprites.options"));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D painter = (Graphics2D) graphics.create();
        ColorScheme colors = scheme();
        painter.setFont(textFont());
        FontMetrics metrics = painter.getFontMetrics();
        int[] visible = rowsInView(painter, sprites.size());
        int side = GameBoyVideoView.TILE_SIZE * UIScale.scale(PIXEL);
        for (int number = visible[0]; number <= visible[1]; number++) {
            GameBoyVideoView.Sprite sprite = sprites.get(number);
            int top = number * rowHeight();
            if (sprite.onLine()) {
                tint(painter, GameBoyVideoFace.color(GameBoyVideoFace.Meaning.LINE_MARK, colors), MARK_ALPHA, top);
            }
            int baseline = baseline(painter, top);
            painter.setColor(colors.text());
            painter.drawString(String.valueOf(number), columnLeft(0), baseline);
            painter.drawImage(pictures.get(number), columnLeft(1), top + UIScale.scale(PADDING), side,
                    height * UIScale.scale(PIXEL), null);
            painter.drawString(String.valueOf(sprite.y()), columnLeft(2), baseline);
            painter.drawString(String.valueOf(sprite.x()), columnLeft(3), baseline);
            painter.drawString(String.format("%02X", sprite.tile()), columnLeft(4), baseline);
            painter.drawString(options(sprite), columnLeft(5), baseline);
        }
        painter.dispose();
    }

    /** The sprites as last read; for tests. */
    List<GameBoyVideoView.Sprite> sprites() {
        return List.copyOf(sprites);
    }
}
