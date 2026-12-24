package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.paint.GameBoyCoreTexts;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoView;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyVideoFace;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Color;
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
 * transparent over a checkerboard, 8 × 16 when LCDC says so), Y, X, tile and options. The ones on the current
 * line (LY) are marked.
 * Meant for a scroll pane.
 */
final class GameBoySpriteList extends GameBoyRowList {

    static final String NAME = "gameBoyVideo.sprites.list";
    private static final int PIXEL = 3;
    private static final int PADDING = 3;
    private static final int MARK_ALPHA = 60;
    /** The darker squares of the checkerboard behind a sprite, in percent of the lightest tone. */
    private static final int CHECKER_SHARE = 88;
    private static final int[] COLUMN_CHARACTERS = {3, 0, 4, 4, 4};
    /** The column of a sprite's options, the last one. */
    private static final int OPTIONS_COLUMN = 5;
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
            left += (index == 1 ? Math.max(pictureWidth(), metrics.stringWidth(headers().get(1)))
                    : metrics.stringWidth("0".repeat(COLUMN_CHARACTERS[index]))) + padding;
        }
        return left;
    }

    /** The width of a sprite's picture on the screen. */
    int pictureWidth() {
        return GameBoyVideoView.TILE_SIZE * UIScale.scale(PIXEL);
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(textFont());
        return new Dimension(columnLeft(OPTIONS_COLUMN) + metrics.stringWidth("0".repeat(OPTIONS_CHARACTERS)),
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
        for (int number = visible[0]; number <= visible[1]; number++) {
            GameBoyVideoView.Sprite sprite = sprites.get(number);
            int top = number * rowHeight();
            if (sprite.onLine()) {
                tint(painter, GameBoyVideoFace.color(GameBoyVideoFace.Meaning.LINE_MARK, colors), MARK_ALPHA, top);
            }
            int baseline = baseline(painter, top);
            painter.setColor(colors.text());
            painter.drawString(String.valueOf(number), columnLeft(0), baseline);
            paintPicture(painter, pictures.get(number), columnLeft(1), top + UIScale.scale(PADDING));
            painter.setColor(colors.text());
            painter.drawString(String.valueOf(sprite.y()), columnLeft(2), baseline);
            painter.drawString(String.valueOf(sprite.x()), columnLeft(3), baseline);
            painter.drawString(GameBoyCoreTexts.hex(sprite.tile(), 2), columnLeft(4), baseline);
            painter.drawString(options(sprite), columnLeft(OPTIONS_COLUMN), baseline);
        }
        painter.dispose();
    }

    /**
     * A sprite's picture on a checkerboard of the lightest tone, so its transparent pixels read as see-through and
     * its dark ones stand out from the panel; a thin frame shows its size even when it is empty.
     */
    private void paintPicture(Graphics2D painter, BufferedImage picture, int left, int top) {
        int pixel = UIScale.scale(PIXEL);
        Color light = GameBoyTones.color(0);
        Color shade = new Color(light.getRed() * CHECKER_SHARE / 100, light.getGreen() * CHECKER_SHARE / 100,
                light.getBlue() * CHECKER_SHARE / 100);
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < GameBoyVideoView.TILE_SIZE; column++) {
                painter.setColor((row + column) % 2 == 0 ? light : shade);
                painter.fillRect(left + column * pixel, top + row * pixel, pixel, pixel);
            }
        }
        painter.drawImage(picture, left, top, pictureWidth(), height * pixel, null);
        painter.setColor(scheme().gridLineMajor());
        painter.drawRect(left - 1, top - 1, pictureWidth() + 1, height * pixel + 1);
    }

    /** The sprites as last read; for tests. */
    List<GameBoyVideoView.Sprite> sprites() {
        return List.copyOf(sprites);
    }
}
