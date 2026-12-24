package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyDma;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.util.List;
import java.util.function.Supplier;

/** The «Sprites» tab: the OAM's 40 entries and, while the DMA copies into it, how far it is. */
final class GameBoySpritesTab extends GameBoyLiveViewer {

    static final String NAME = "gameBoyVideo.sprites";
    static final String STATUS_NAME = "gameBoyVideo.sprites.status";
    private static final int LIST_HEIGHT = 260;

    private record Key(int copied, int line) {
    }

    private final GameBoySpriteList list;
    private final JLabel status = new JLabel();

    GameBoySpritesTab(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme) {
        super(source, scheme);
        setName(NAME);
        setLayout(new MigLayout("insets 6, gap 4, wrap 1, fillx", "[grow]"));
        list = new GameBoySpriteList(source, scheme);
        status.setName(STATUS_NAME);
        JScrollPane scroll = new JScrollPane(list);
        int barRoom = UIScale.scale(GameBoyRowList.SCROLL_BAR_ROOM);
        scroll.setPreferredSize(new Dimension(list.getPreferredSize().width + barRoom, UIScale.scale(LIST_HEIGHT)));
        scroll.setColumnHeaderView(new Headers());
        add(new GameBoyNote(Messages.text("gameBoyVideo.sprites.help")), "growx, wmin 10");
        add(status);
        add(scroll);
        follow();
    }

    @Override
    Object keyOf(GameBoyVideoState state) {
        return new Key(state.dma().isActive() ? state.dma().copied() : -1, state.line());
    }

    @Override
    void rebuild(GameBoyVideoState state) {
        GameBoyDma dma = state.dma();
        status.setText(dma.isActive()
                ? Messages.format("gameBoyVideo.sprites.dma", dma.copied(), GameBoyDma.LENGTH)
                : Messages.format("gameBoyVideo.sprites.line", state.line()));
    }

    GameBoySpriteList spriteList() {
        return list;
    }

    JLabel status() {
        return status;
    }

    /** The column headers, aligned with the list's columns. */
    private final class Headers extends JComponent {

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(list.getPreferredSize().width, getFontMetrics(getFont()).getHeight()
                    + UIScale.scale(4));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            graphics.setColor(scheme().text());
            graphics.setFont(getFont());
            FontMetrics metrics = graphics.getFontMetrics();
            List<String> texts = GameBoySpriteList.headers();
            for (int column = 0; column < texts.size(); column++) {
                graphics.drawString(texts.get(column), list.columnLeft(column), metrics.getAscent());
            }
        }
    }
}
