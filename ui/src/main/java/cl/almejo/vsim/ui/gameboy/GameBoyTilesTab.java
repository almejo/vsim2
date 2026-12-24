package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.ButtonGroup;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.util.function.Supplier;

/**
 * The «Fichas» tab: a switch «Cuadrícula» / «Visor hexa» between the two ways to see the tiles, and below them the
 * tile a click chose, «por dentro».
 */
final class GameBoyTilesTab extends JPanel {

    static final String NAME = "gameBoyVideo.tiles";
    static final String GRID_BUTTON_NAME = "gameBoyVideo.tiles.gridButton";
    static final String HEX_BUTTON_NAME = "gameBoyVideo.tiles.hexButton";
    private static final String GRID_CARD = "grid";
    private static final String HEX_CARD = "hex";
    private static final int LIST_HEIGHT = 220;

    private final JPanel cards = new JPanel(new CardLayout());
    private final GameBoyTileGrid grid;
    private final GameBoyTileHexList hexList;
    private final GameBoyTileInside inside;
    private final JToggleButton gridButton = new JToggleButton(Messages.text("gameBoyVideo.tiles.grid"), true);
    private final JToggleButton hexButton = new JToggleButton(Messages.text("gameBoyVideo.tiles.hex"));
    private final GameBoyNote help = new GameBoyNote(Messages.text("gameBoyVideo.tiles.gridHelp"));

    GameBoyTilesTab(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme) {
        super(new MigLayout("insets 6, gap 4, wrap 1, fillx", "[grow]"));
        setOpaque(false);
        setName(NAME);
        inside = new GameBoyTileInside(source, scheme);
        grid = new GameBoyTileGrid(source, scheme, inside::show);
        hexList = new GameBoyTileHexList(source, scheme, inside::show);
        ButtonGroup group = new ButtonGroup();
        group.add(gridButton);
        group.add(hexButton);
        gridButton.setName(GRID_BUTTON_NAME);
        hexButton.setName(HEX_BUTTON_NAME);
        gridButton.addActionListener(event -> showCard(GRID_CARD, "gameBoyVideo.tiles.gridHelp"));
        hexButton.addActionListener(event -> showCard(HEX_CARD, "gameBoyVideo.tiles.hexHelp"));
        JScrollPane scroll = new JScrollPane(hexList);
        int barRoom = UIScale.scale(GameBoyRowList.SCROLL_BAR_ROOM);
        scroll.setPreferredSize(new Dimension(hexList.getPreferredSize().width + barRoom, UIScale.scale(LIST_HEIGHT)));
        cards.setOpaque(false);
        cards.add(grid, GRID_CARD);
        cards.add(scroll, HEX_CARD);
        add(gridButton, "split 2");
        add(hexButton);
        add(help, "growx, wmin 10");
        add(cards);
        add(inside);
    }

    private void showCard(String card, String helpKey) {
        ((CardLayout) cards.getLayout()).show(cards, card);
        help.setText(Messages.text(helpKey));
    }

    GameBoyTileGrid grid() {
        return grid;
    }

    GameBoyTileHexList hexList() {
        return hexList;
    }

    GameBoyTileInside inside() {
        return inside;
    }

    JToggleButton hexButton() {
        return hexButton;
    }

    JToggleButton gridButton() {
        return gridButton;
    }
}
