package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoView;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyVideoFace;
import cl.almejo.vsim.ui.paint.GameBoyVideoSamples;
import com.formdev.flatlaf.util.UIScale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The tiles, background and sprites viewers of the video's inspector, headless: a known VRAM and OAM drawn into an
 * image, pixel by pixel.
 */
class GameBoyVideoViewersTest {

    private static final int IDENTITY = 0xE4;
    private static final int LCDC = 0xFF40;
    private static final int BACKGROUND_MAP = 0x9800;
    private static final int WINDOW_MAP = 0x9C00;

    private final GameBoyVideo video = new GameBoyVideo();
    private final AtomicReference<GameBoyVideoState> shown = new AtomicReference<>();
    private final ColorScheme scheme = ColorScheme.LIGHT;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        video.write(LCDC, 0x00);
        video.write(0xFF47, IDENTITY);
        video.write(0xFF48, IDENTITY);
        video.write(0xFF49, 0x1B);
        publish();
    }

    @AfterEach
    void restoreLanguage() {
        Messages.initialize(Messages.SPANISH);
    }

    private void publish() {
        shown.set(video.state());
    }

    private void write(int address, int value) {
        video.write(address, value);
        publish();
    }

    /** Tile {@code number} (at 8000) with row {@code y} as {@code rows[y]}, eight 0–3 digits each. */
    private void tile(int base, int number, String... rows) {
        for (int y = 0; y < rows.length; y++) {
            int low = 0;
            int high = 0;
            for (int x = 0; x < 8; x++) {
                int colour = rows[y].charAt(x) - '0';
                low |= (colour & 1) << (7 - x);
                high |= (colour >> 1) << (7 - x);
            }
            video.write(base + number * 16 + y * 2, low);
            video.write(base + number * 16 + y * 2 + 1, high);
        }
        publish();
    }

    private void solid(int base, int number, int colour) {
        String row = String.valueOf(colour).repeat(8);
        tile(base, number, row, row, row, row, row, row, row, row);
    }

    private void fillMap(int map, int number) {
        for (int index = 0; index < 32 * 32; index++) {
            video.write(map + index, number);
        }
        publish();
    }

    private static int green(int tone) {
        return GameBoyTones.color(tone).getRGB();
    }

    private static BufferedImage paint(JComponent component) {
        Dimension size = component.getPreferredSize();
        component.setSize(size);
        component.doLayout();
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        component.paint(graphics);
        graphics.dispose();
        return image;
    }

    private static List<String> labels(Container root) {
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : root.getComponents()) {
            if (child instanceof JLabel label) {
                texts.add(label.getText());
            }
            if (child instanceof Container container) {
                texts.addAll(labels(container));
            }
        }
        return texts;
    }

    // --- Fichas ---

    @Test
    void theGridDrawsEachTileWhereItBelongsWithTheBackgroundTones() {
        tile(0x8000, 5, "01230123", "00000000", "00000000", "00000000", "00000000", "00000000", "00000000",
                "33333333");
        GameBoyTileGrid grid = new GameBoyTileGrid(shown::get, () -> scheme, tile -> { });
        BufferedImage image = paint(grid);
        int pixel = grid.tileSide() / 8;
        int left = 5 * grid.cell();

        assertThat(image.getRGB(left + 2 * pixel, 0)).isEqualTo(green(2));
        assertThat(image.getRGB(left + 1 * pixel, 0)).isEqualTo(green(1));
        assertThat(image.getRGB(left + 7 * pixel, 7 * pixel)).isEqualTo(green(3));
        assertThat(image.getRGB(left + 4 * pixel, 3 * pixel)).isEqualTo(green(0));
        assertThat(image.getRGB(0, 0)).isEqualTo(green(0));
    }

    @Test
    void theGridUsesTheBackgroundPaletteAndTheInterfaceSize() {
        solid(0x8000, 0, 1);
        write(0xFF47, 0b11_10_00_01);
        GameBoyTileGrid grid = new GameBoyTileGrid(shown::get, () -> scheme, tile -> { });

        BufferedImage image = paint(grid);
        assertThat(image.getRGB(0, 0)).isEqualTo(green(0b00));
        assertThat(image.getRGB(grid.cell(), 0)).isEqualTo(green(0b01));
        int cell = 8 * UIScale.scale(3) + UIScale.scale(1);
        assertThat(grid.getPreferredSize()).isEqualTo(new Dimension(16 * cell - UIScale.scale(1),
                24 * cell - UIScale.scale(1)));
        assertThat(grid.tileAt(cell * 3 + 1, cell * 2 + 1)).isEqualTo(35);
        assertThat(grid.tileAt(-1, 0)).isEqualTo(-1);
    }

    @Test
    void aLineSeparatesNeighbouringTiles() {
        GameBoyTileGrid grid = new GameBoyTileGrid(shown::get, () -> scheme, tile -> { });

        BufferedImage image = paint(grid);

        assertThat(image.getRGB(grid.tileSide(), 0)).isEqualTo(scheme.gridLineMajor().getRGB());
        assertThat(image.getRGB(0, grid.tileSide())).isEqualTo(scheme.gridLineMajor().getRGB());
        assertThat(image.getRGB(grid.cell(), grid.cell())).isEqualTo(green(0));
    }

    @Test
    void aClickOnATileChoosesItAndMarksIt() {
        List<Integer> chosen = new ArrayList<>();
        GameBoyTileGrid grid = new GameBoyTileGrid(shown::get, () -> scheme, chosen::add);

        grid.choose(grid.tileAt(grid.cell() * 2, grid.cell()));

        assertThat(chosen).containsExactly(18);
        assertThat(grid.selected()).isEqualTo(18);
        BufferedImage image = paint(grid);
        assertThat(image.getRGB(2 * grid.cell(), grid.cell()))
                .isEqualTo(GameBoyVideoFace.color(GameBoyVideoFace.Meaning.LINE_MARK, scheme).getRGB());
    }

    @Test
    void theHexViewerHasAnAddressAndSixteenBytesPerTile() {
        tile(0x8000, 2, "01230123", "00000000", "00000000", "00000000", "00000000", "00000000", "00000000",
                "33333333");
        GameBoyVideoState state = shown.get();

        assertThat(GameBoyTileHexList.hex(state, 2)).isEqualTo("55 33 00 00 00 00 00 00 00 00 00 00 00 00 FF FF");
        GameBoyTileHexList list = new GameBoyTileHexList(shown::get, () -> scheme, tile -> { });
        assertThat(list.getPreferredSize().height).isEqualTo(384 * list.rowHeight());
        assertThat(list.tileAt(2 * list.rowHeight() + 1)).isEqualTo(2);
        assertThat(paint(list).getWidth()).isPositive();
    }

    @Test
    void theTileInsideShowsPerRowTheAddressTheBytesTheColoursAndTheTones() {
        tile(0x8000, 5, "01230123", "00000000", "00000000", "00000000", "00000000", "00000000", "00000000",
                "33333333");
        GameBoyTileInside inside = new GameBoyTileInside(shown::get, () -> scheme);

        inside.show(5);

        List<String> texts = labels(inside);
        assertThat(texts).contains("Ficha 5 por dentro (8050)", "8050", "55 33", "0 1 2 3 0 1 2 3", "805E", "FF FF",
                "3 3 3 3 3 3 3 3");
        assertThat(inside.tonesOfRow(0)).containsExactly(0, 1, 2, 3, 0, 1, 2, 3);
        assertThat(inside.tonesOfRow(7)).containsOnly(3);
    }

    @Test
    void theTilesTabSwitchesViewsAndAClickOpensTheInsidePanel() {
        GameBoyTilesTab tab = new GameBoyTilesTab(shown::get, () -> scheme);

        assertThat(labels(tab.inside())).contains("Elige una ficha para verla por dentro");
        tab.hexButton().doClick();
        tab.hexList().choose(7);

        assertThat(tab.inside().tile()).isEqualTo(7);
        assertThat(labels(tab.inside())).contains("Ficha 7 por dentro (8070)");
        tab.gridButton().doClick();
        tab.grid().choose(9);
        assertThat(tab.inside().tile()).isEqualTo(9);
    }

    @Test
    void theInsidePanelFollowsTheBytesButRedrawsOnlyOnChange() {
        GameBoyTileInside inside = new GameBoyTileInside(shown::get, () -> scheme);
        inside.show(0);
        int before = inside.redraws();

        inside.refresh();
        inside.refresh();
        assertThat(inside.redraws()).isEqualTo(before);

        write(0x8000, 0x80);
        inside.refresh();
        assertThat(inside.redraws()).isEqualTo(before + 1);
        assertThat(inside.tonesOfRow(0)[0]).isEqualTo(1);
    }

    @Test
    void theGridRedrawsOnlyWhenTheTilesOrThePaletteChange() {
        GameBoyTileGrid grid = new GameBoyTileGrid(shown::get, () -> scheme, tile -> { });
        int before = grid.redraws();

        publish();
        grid.refresh();
        assertThat(grid.redraws()).isEqualTo(before);

        write(0x8010, 0xFF);
        grid.refresh();
        assertThat(grid.redraws()).isEqualTo(before + 1);
        write(0xFF47, 0x1B);
        grid.refresh();
        assertThat(grid.redraws()).isEqualTo(before + 2);
    }

    // --- Fondo ---

    private void mapWithTheWindow() {
        solid(0x8000, 1, 0);
        solid(0x8000, 2, 3);
        fillMap(BACKGROUND_MAP, 1);
        fillMap(WINDOW_MAP, 2);
        write(0xFF4B, 47);
        write(0xFF4A, 30);
        write(LCDC, 0xF1);
    }

    @Test
    void theWindowIsALayerOverTheMapThatTheSwitchTurnsOff() {
        mapWithTheWindow();
        GameBoyBackgroundTab tab = new GameBoyBackgroundTab(shown::get, () -> scheme);

        assertThat(paint(tab.view()).getRGB(50, 40)).isEqualTo(green(3));
        assertThat(paint(tab.view()).getRGB(20, 40)).isEqualTo(green(0));
        tab.windowSwitch().doClick();
        assertThat(paint(tab.view()).getRGB(50, 40)).isEqualTo(green(0));
    }

    @Test
    void theVisibleRectangleStartsAtScxAndScyAndWrapsRoundTheEdges() {
        solid(0x8000, 1, 0);
        fillMap(BACKGROUND_MAP, 1);
        write(0xFF43, 250);
        write(0xFF42, 120);
        write(LCDC, 0x91);
        GameBoyMapView view = new GameBoyMapView(shown::get, () -> scheme, () -> false);
        BufferedImage image = paint(view);
        int mark = GameBoyVideoFace.color(GameBoyVideoFace.Meaning.LINE_MARK, scheme).getRGB();

        assertThat(image.getRGB(250, 150)).isEqualTo(mark);
        assertThat(image.getRGB(250, 255)).isEqualTo(mark);
        assertThat(image.getRGB(250, 0)).isEqualTo(mark);
        assertThat(image.getRGB(153, 150)).isEqualTo(mark);
        assertThat(image.getRGB(100, 150)).isEqualTo(green(0));
        assertThat(image.getRGB(200, 150)).isEqualTo(green(0));
        assertThat(view.getPreferredSize()).isEqualTo(new Dimension(256 * UIScale.scale(1), 256 * UIScale.scale(1)));
    }

    @Test
    void theMapUsesTheMapAndTileAreaLcdcChooses() {
        solid(0x8000, 1, 1);
        solid(0x9000, 1, 3);
        video.write(BACKGROUND_MAP + 33, 1);
        publish();
        write(LCDC, 0x81);
        GameBoyMapView signed = new GameBoyMapView(shown::get, () -> scheme, () -> false);
        write(LCDC, 0x91);
        GameBoyMapView unsigned = new GameBoyMapView(shown::get, () -> scheme, () -> false);

        assertThat(paint(signed).getRGB(8, 8)).isEqualTo(green(3));
        assertThat(paint(unsigned).getRGB(8, 8)).isEqualTo(green(1));
    }

    @Test
    void theMapRedrawsOnlyOnChange() {
        GameBoyMapView view = new GameBoyMapView(shown::get, () -> scheme, () -> false);
        int before = view.redraws();

        view.refresh();
        assertThat(view.redraws()).isEqualTo(before);
        write(0xFF43, 3);
        view.refresh();
        assertThat(view.redraws()).isEqualTo(before + 1);
    }

    // --- Sprites ---

    @Test
    void aSpriteIsDrawnMirroredWithItsPaletteAndToneZeroTransparent() {
        tile(0x8000, 1, "10000002", "00000000", "00000000", "00000000", "00000000", "00000000", "00000000",
                "00000000");
        video.write(0xFE00, 16);
        video.write(0xFE01, 8);
        video.write(0xFE02, 1);
        video.write(0xFE03, 0x20 | 0x10);
        publish();
        GameBoyVideoView.Sprite sprite = GameBoyVideoView.sprites(shown.get()).get(0);

        int[] tones = GameBoyVideoImages.sprite(shown.get(), sprite);

        assertThat(tones).hasSize(64);
        assertThat(tones[0]).isEqualTo(GameBoyVideoView.tone(0x1B, 2));
        assertThat(tones[7]).isEqualTo(GameBoyVideoView.tone(0x1B, 1));
        assertThat(tones[3]).isEqualTo(GameBoyTones.TRANSPARENT);
        assertThat(tones[8]).isEqualTo(GameBoyTones.TRANSPARENT);
    }

    @Test
    void aTallSpriteIsSixteenRowsAndTheListGrowsWithIt() {
        solid(0x8000, 2, 3);
        solid(0x8000, 3, 2);
        video.write(0xFE02, 2);
        publish();
        GameBoySpriteList list = new GameBoySpriteList(shown::get, () -> scheme);
        int shortRow = list.rowHeight();
        write(LCDC, 0x04);

        list.refresh();

        assertThat(list.rowHeight()).isGreaterThan(shortRow);
        assertThat(GameBoyVideoImages.sprite(shown.get(), list.sprites().get(0))).hasSize(8 * 16);
        assertThat(GameBoyVideoImages.sprite(shown.get(), list.sprites().get(0))[8 * 15]).isEqualTo(2);
        assertThat(GameBoyVideoImages.sprite(shown.get(), list.sprites().get(0))[0]).isEqualTo(3);
        assertThat(list.getPreferredSize().height).isEqualTo(40 * list.rowHeight());
    }

    @Test
    void theSpritesOnTheCurrentLineAreMarkedAndTheOptionsReadInWords() {
        video.write(0xFE00, 16);
        video.write(0xFE03, 0x20 | 0x40 | 0x80 | 0x10);
        write(LCDC, 0x91);
        GameBoySpriteList list = new GameBoySpriteList(shown::get, () -> scheme);
        BufferedImage image = paint(list);
        int atRight = list.getPreferredSize().width - 1;

        assertThat(list.sprites().get(0).onLine()).isTrue();
        assertThat(image.getRGB(atRight, 1) & 0xFF000000).isNotZero();
        assertThat(image.getRGB(atRight, 1)).isNotEqualTo(image.getRGB(atRight, 3 * list.rowHeight() + 1));
        assertThat(image.getRGB(atRight, 3 * list.rowHeight() + 1) >>> 24).isZero();
        assertThat(GameBoySpriteList.options(list.sprites().get(0)))
                .isEqualTo("espejo X, espejo Y, detrás del fondo, OBP1");
        assertThat(GameBoySpriteList.options(list.sprites().get(1))).isEqualTo("OBP0");
    }

    @Test
    void theSpritesTabCountsTheDmaWhileItCopies() {
        shown.set(GameBoyVideoSamples.copying().video());
        GameBoySpritesTab tab = new GameBoySpritesTab(shown::get, () -> scheme);

        assertThat(tab.status().getText()).isEqualTo("Llenándose por DMA: 90 de 160");
        shown.set(GameBoyVideoSamples.after(10, GameBoyVideoEvent.NONE).video());
        tab.refresh();
        assertThat(tab.status().getText()).startsWith("Línea actual: LY ");
    }

    @Test
    void aSpritesPictureSitsOnACheckerboardInAColumnAsWideAsItsHeader() {
        GameBoySpriteList list = new GameBoySpriteList(shown::get, () -> scheme);
        list.setSize(list.getPreferredSize());
        FontMetrics metrics = list.getFontMetrics(list.textFont());

        assertThat(list.columnLeft(2) - list.columnLeft(1))
                .isGreaterThan(metrics.stringWidth(GameBoySpriteList.headers().get(1)));
        BufferedImage image = paint(list);
        int pixel = list.pictureWidth() / 8;
        int top = UIScale.scale(3);
        assertThat(image.getRGB(list.columnLeft(1), top)).isEqualTo(green(0));
        assertThat(image.getRGB(list.columnLeft(1) + pixel, top)).isNotEqualTo(green(0));
    }

    @Test
    void theSpritesNumbersAreWrittenInTheTextColour() {
        GameBoySpriteList list = new GameBoySpriteList(shown::get, () -> scheme);
        list.setSize(list.getPreferredSize());

        BufferedImage image = paint(list);

        boolean written = false;
        for (int x = list.columnLeft(2); x < list.columnLeft(3); x++) {
            for (int y = 0; y < list.rowHeight(); y++) {
                written |= image.getRGB(x, y) == scheme.text().getRGB();
            }
        }
        assertThat(written).isTrue();
    }

    @Test
    void theSpriteListRedrawsOnlyWhenWhatItShowsChanges() {
        GameBoySpriteList list = new GameBoySpriteList(shown::get, () -> scheme);
        int before = list.redraws();

        list.refresh();
        assertThat(list.redraws()).isEqualTo(before);
        write(0xFE01, 40);
        list.refresh();
        assertThat(list.redraws()).isEqualTo(before + 1);
        write(0xFF48, 0x1B);
        list.refresh();
        assertThat(list.redraws()).isEqualTo(before + 2);
    }

    @Test
    void everyViewerHasAnAccessibleName() {
        GameBoyTileGrid grid = new GameBoyTileGrid(shown::get, () -> scheme, tile -> { });
        GameBoyTileHexList hex = new GameBoyTileHexList(shown::get, () -> scheme, tile -> { });
        GameBoyMapView map = new GameBoyMapView(shown::get, () -> scheme, () -> true);
        GameBoySpriteList sprites = new GameBoySpriteList(shown::get, () -> scheme);

        assertThat(grid.getAccessibleContext().getAccessibleName())
                .isEqualTo("Las 384 fichas de la VRAM, todas juntas");
        assertThat(hex.getAccessibleContext().getAccessibleName()).contains("fichas");
        assertThat(map.getAccessibleContext().getAccessibleName()).contains("columna 0, fila 0");
        assertThat(sprites.getAccessibleContext().getAccessibleName()).startsWith("Los 40 sprites");
    }
}
