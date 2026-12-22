package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import net.miginfocom.swing.MigLayout;

import javax.swing.JCheckBox;
import javax.swing.JPanel;
import java.util.function.Supplier;

/** The «Fondo» tab: the map and a switch for the window layer. */
final class GameBoyBackgroundTab extends JPanel {

    static final String NAME = "gameBoyVideo.map";
    static final String WINDOW_SWITCH_NAME = "gameBoyVideo.map.window";

    private final JCheckBox windowSwitch = new JCheckBox(Messages.text("gameBoyVideo.map.window"), true);
    private final GameBoyMapView view;

    GameBoyBackgroundTab(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme) {
        super(new MigLayout("insets 6, gap 4, wrap 1"));
        setOpaque(false);
        setName(NAME);
        windowSwitch.setName(WINDOW_SWITCH_NAME);
        windowSwitch.setOpaque(false);
        view = new GameBoyMapView(source, scheme, windowSwitch::isSelected);
        windowSwitch.addActionListener(event -> view.refresh());
        add(new GameBoyNote(Messages.text("gameBoyVideo.map.help")), "growx, wmin 10");
        add(windowSwitch);
        add(view);
    }

    GameBoyMapView view() {
        return view;
    }

    JCheckBox windowSwitch() {
        return windowSwitch;
    }
}
