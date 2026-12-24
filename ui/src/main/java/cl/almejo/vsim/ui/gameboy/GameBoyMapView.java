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
import java.awt.image.BufferedImage;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The whole background map (256 × 256) with the rectangle the screen shows from SCX and SCY, wrapping round the edges,
 * and the window as a layer over it that can be switched on and off.
 */
final class GameBoyMapView extends GameBoyLiveViewer {

    static final String NAME = "gameBoyVideo.map.view";
    private static final int PIXEL = 1;

    private final transient BooleanSupplier windowLayer;
    private transient BufferedImage background;
    private transient BufferedImage window;
    private int scrollX;
    private int scrollY;

    private record Key(Object vram, int lcdc, int bgp, int scx, int scy, int wx, int wy, boolean windowLayer) {
    }

    GameBoyMapView(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme, BooleanSupplier windowLayer) {
        super(source, scheme);
        this.windowLayer = windowLayer;
        setName(NAME);
        follow();
    }

    @Override
    Object keyOf(GameBoyVideoState state) {
        return new Key(state.vram(), state.registers().lcdc(), state.registers().bgp(), state.registers().scx(),
                state.registers().scy(), state.registers().wx(), state.registers().wy(), windowLayer.getAsBoolean());
    }

    @Override
    void rebuild(GameBoyVideoState state) {
        background = GameBoyTones.image(GameBoyVideoImages.background(state), GameBoyVideoView.MAP_PIXELS);
        window = windowLayer.getAsBoolean()
                ? GameBoyTones.image(GameBoyVideoImages.window(state), GameBoyVideoView.SCREEN_WIDTH) : null;
        scrollX = state.registers().scx();
        scrollY = state.registers().scy();
        accessibleName(Messages.format("gameBoyVideo.map.accessible", state.registers().scx(),
                state.registers().scy()));
    }

    /** One map pixel on the screen. */
    int pixel() {
        return UIScale.scale(PIXEL);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(GameBoyVideoView.MAP_PIXELS * pixel(), GameBoyVideoView.MAP_PIXELS * pixel());
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D painter = (Graphics2D) graphics.create();
        Dimension size = getPreferredSize();
        painter.drawImage(background, 0, 0, size.width, size.height, null);
        int scale = pixel();
        int left = scrollX * scale;
        int top = scrollY * scale;
        for (int shiftX = 0; shiftX >= -size.width; shiftX -= size.width) {
            for (int shiftY = 0; shiftY >= -size.height; shiftY -= size.height) {
                Graphics2D wrapped = (Graphics2D) painter.create();
                wrapped.clipRect(0, 0, size.width, size.height);
                wrapped.translate(left + shiftX, top + shiftY);
                if (window != null) {
                    wrapped.drawImage(window, 0, 0, GameBoyVideoView.SCREEN_WIDTH * scale,
                            GameBoyVideoView.SCREEN_HEIGHT * scale, null);
                }
                wrapped.setColor(GameBoyVideoFace.color(GameBoyVideoFace.Meaning.LINE_MARK, scheme()));
                wrapped.drawRect(0, 0, GameBoyVideoView.SCREEN_WIDTH * scale - 1,
                        GameBoyVideoView.SCREEN_HEIGHT * scale - 1);
                wrapped.dispose();
            }
        }
        painter.dispose();
    }
}
