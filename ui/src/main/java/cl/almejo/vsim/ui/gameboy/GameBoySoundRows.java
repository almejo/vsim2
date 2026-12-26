package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundFrame;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoySoundInspectorFace;
import cl.almejo.vsim.ui.paint.GameBoySoundTexts;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import cl.almejo.vsim.ui.panels.RefreshWhileShown;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.accessibility.AccessibleContext;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What «Propiedades» shows for a «Sonido Game Boy»: the scopes of the four channels and of the whole part live; what
 * is heard of each (a «suena» switch and a volume, and the same for the whole part: they change only what the computer
 * plays, one undo step each); the registers with their value and what it means now; and the wave RAM as 32 bars.
 */
public final class GameBoySoundRows implements PropertiesPanel.ComponentRows {

    /** The names of the face, the listening panel, the registers' table and the wave bars, for tests. */
    public static final String FACE_NAME = "gameBoySound.face";
    public static final String LISTENING_NAME = "gameBoySound.listening";
    public static final String REGISTERS_NAME = "gameBoySound.registers";
    public static final String WAVE_NAME = "gameBoySound.wave";
    /** Control names: this plus the channel (1 to 4), then {@link #SWITCH_SUFFIX} or {@link #SLIDER_SUFFIX}. */
    public static final String CHANNEL_PREFIX = "gameBoySound.channel";
    public static final String PART_PREFIX = "gameBoySound.part";
    public static final String SWITCH_SUFFIX = ".switch";
    /** The name of the «Sonido continuo» check box under the whole part's row. */
    public static final String CONTINUOUS_NAME = "gameBoySound.continuous";
    public static final String SLIDER_SUFFIX = ".slider";

    private static final int REFRESH_MILLISECONDS = 200;
    private static final String KEY = "gameBoySound.inspector.";
    private static final int WAVE_BAR_WIDTH = 7;
    private static final int WAVE_BAR_GAP = 1;
    private static final int WAVE_HEIGHT = 48;
    private static final int WAVE_LEVELS = 15;
    private static final int WAVE_NIBBLE_MASK = 0x0F;
    private static final int NIBBLE_BITS = 4;
    private static final int WAVE_SAMPLES = GameBoySound.WAVE_RAM_SIZE * 2;

    private final GameBoyRowSources sources;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public GameBoySoundRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                            Function<OpenDocument, SimulationSnapshot> snapshots) {
        this(new GameBoyRowSources(openDocument, scheme, snapshots));
    }

    GameBoySoundRows(GameBoyRowSources sources) {
        this.sources = sources;
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!GameBoySoundControls.isSound(component)) {
            return;
        }
        addContent(component, rows);
    }

    /** The rows of the sound of {@code component}, which holds the listening parameters. */
    void addContent(Component component, PropertiesPanel.Rows rows) {
        rows.addSection(Messages.text(KEY + "section"));
        rows.addWide(face(component));
        rows.addWide(GameBoyWrappedText.note(KEY + "note"));
        rows.addSection(Messages.text(KEY + "listening"));
        rows.addWide(new Listen(component.id()));
        rows.addWide(GameBoyWrappedText.note(KEY + "listeningNote"));
        rows.addSection(Messages.text(KEY + "registers"));
        rows.addWide(new Details(component.id()));
        rows.addSection(Messages.text(KEY + "waveRam"));
        rows.addWide(new WaveBars(component.id()));
    }

    private Component currentPart(ElementId componentId) {
        return sources.openDocument().document().component(componentId).orElseThrow();
    }

    private Listening listeningOf(ElementId componentId) {
        return sources.openDocument().document().component(componentId).map(part -> Listening.of(
                sources.openDocument().registry().typeOf(part).resolveParameters(part.parameters())))
                .orElse(Listening.FULL);
    }

    private GameBoySoundState stateOf(ElementId componentId) {
        VisibleState state = sources.stateOf(componentId);
        return state instanceof GameBoySoundState sound ? sound
                : (GameBoySoundState) GameBoySoundInspectorFace.sampleState();
    }

    /** The scopes with the latest state of the simulation, drawn again while it is on screen. */
    private GameBoyInspectorFaceView face(Component component) {
        ElementId componentId = component.id();
        return new GameBoyInspectorFaceView(FACE_NAME, GameBoySoundInspectorFace.size(),
                painter -> GameBoySoundInspectorFace.paint(painter, sources.stateOf(componentId),
                        listeningOf(componentId), sources.colors()),
                () -> GameBoyInspectorFaceView.accessibleName(sources.openDocument(), componentId,
                        component.typeId(), KEY, GameBoySoundInspectorFace.summary(
                                sources.stateOf(componentId))));
    }

    /** The switches and volumes: what is heard of each channel and of the whole part. */
    final class Listen extends JPanel {

        private final transient ElementId componentId;
        private final transient List<JCheckBox> switches = new ArrayList<>();
        private final transient List<JSlider> sliders = new ArrayList<>();
        private final JCheckBox continuous = new JCheckBox(Messages.text(KEY + "continuous"));
        private boolean syncing;

        Listen(ElementId componentId) {
            super(new MigLayout("insets 0, gap 6 2, wrap 2", "[][grow, fill]"));
            this.componentId = componentId;
            setOpaque(false);
            setName(LISTENING_NAME);
            for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
                int index = channel;
                row(CHANNEL_PREFIX + (channel + 1), GameBoySoundTexts.channelName(channel),
                        muted -> GameBoySoundControls.setChannelMuted(sources.openDocument(),
                                currentPart(componentId), index, muted),
                        percent -> GameBoySoundControls.setChannelVolume(sources.openDocument(),
                                currentPart(componentId), index, percent));
            }
            row(PART_PREFIX, Messages.text(KEY + "wholePart"),
                    muted -> GameBoySoundControls.setMuted(sources.openDocument(), currentPart(componentId), muted),
                    percent -> GameBoySoundControls.setVolume(sources.openDocument(), currentPart(componentId),
                            percent));
            continuous.setName(CONTINUOUS_NAME);
            continuous.setToolTipText(Messages.text(KEY + "continuousTip"));
            continuous.addActionListener(event -> continuousClicked());
            add(continuous, "span 2");
            refresh();
            RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::refresh);
        }

        private void row(String name, String title, java.util.function.Consumer<Boolean> onMuted,
                         java.util.function.IntConsumer onVolume) {
            JCheckBox sounds = new JCheckBox(title);
            sounds.setName(name + SWITCH_SUFFIX);
            sounds.setToolTipText(Messages.text(KEY + "switchTip"));
            sounds.addActionListener(event -> {
                if (!syncing) {
                    onMuted.accept(!sounds.isSelected());
                }
            });
            JSlider volume = new JSlider(0, GameBoySoundTypes.MAXIMUM_VOLUME);
            volume.setName(name + SLIDER_SUFFIX);
            volume.setToolTipText(Messages.text(KEY + "volumeTip"));
            volume.getAccessibleContext().setAccessibleName(Messages.format(KEY + "volumeName", title));
            volume.addChangeListener(event -> {
                if (!syncing && !volume.getValueIsAdjusting()) {
                    onVolume.accept(volume.getValue());
                }
            });
            switches.add(sounds);
            sliders.add(volume);
            add(sounds);
            add(volume);
        }

        private void continuousClicked() {
            if (!syncing) {
                GameBoySoundControls.setContinuous(sources.openDocument(), currentPart(componentId),
                        continuous.isSelected());
            }
        }

        /** Sets every control from what the document holds now (an undo, a click on the part's face). */
        void refresh() {
            Listening listening = listeningOf(componentId);
            syncing = true;
            try {
                for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
                    switches.get(channel).setSelected(!listening.isChannelMuted(channel));
                    sliders.get(channel).setValue(listening.channelVolume(channel));
                }
                int whole = GameBoySoundFrame.CHANNELS;
                switches.get(whole).setSelected(!listening.muted());
                if (!sliders.get(whole).getValueIsAdjusting()) {
                    sliders.get(whole).setValue(listening.volume());
                }
                continuous.setSelected(listening.continuous());
                continuous.setEnabled(!listening.silent());
                continuous.setToolTipText(Messages.text(KEY + (listening.silent() ? "continuousSilentTip"
                        : "continuousTip")));
            } finally {
                syncing = false;
            }
        }

    }

    /** The registers, each with its value and meaning now: refreshed while on screen. */
    final class Details extends JPanel {

        private final transient ElementId componentId;
        private final transient List<JLabel> values = new ArrayList<>();
        private final transient List<JLabel> meanings = new ArrayList<>();

        Details(ElementId componentId) {
            super(new MigLayout("insets 0, gap 8 0, wrap 3", "[][][grow]"));
            this.componentId = componentId;
            setOpaque(false);
            setName(REGISTERS_NAME);
            for (int address : GameBoySoundTexts.REGISTERS) {
                RegisterTableRows.add(this, GameBoySoundTexts.addressText(address),
                        GameBoySoundTexts.registerName(address), values, meanings);
            }
            refresh();
            RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::refresh);
        }

        /** Sets every text from the latest state. */
        void refresh() {
            GameBoySound.State state = stateOf(componentId).sound();
            for (int index = 0; index < GameBoySoundTexts.REGISTERS.length; index++) {
                int address = GameBoySoundTexts.REGISTERS[index];
                values.get(index).setText(GameBoySoundTexts.byteText(state.register(address)));
                meanings.get(index).setText(GameBoyWrappedText.meaning(GameBoySoundTexts.meaning(address, state)));
            }
        }

    }

    /** The wave RAM's 32 samples as bars, the one the wave channel plays highlighted; colours read when painted. */
    final class WaveBars extends JComponent {

        private final transient ElementId componentId;

        WaveBars(ElementId componentId) {
            this.componentId = componentId;
            setName(WAVE_NAME);
            getAccessibleContext().setAccessibleName(Messages.text(KEY + "waveRam"));
            RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::repaint);
        }

        @Override
        public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = new AccessibleJComponent() { };
            }
            return accessibleContext;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(UIScale.scale((WAVE_BAR_WIDTH + WAVE_BAR_GAP) * WAVE_SAMPLES),
                    UIScale.scale(WAVE_HEIGHT));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                byte[] waveRam = stateOf(componentId).sound().waveRam();
                ColorScheme scheme = sources.colors();
                double scale = UIScale.scale(1f);
                for (int sample = 0; sample < WAVE_SAMPLES; sample++) {
                    int level = waveRam[sample / 2] >> (sample % 2 == 0 ? NIBBLE_BITS : 0) & WAVE_NIBBLE_MASK;
                    int height = (int) Math.round((level + 1) * (WAVE_HEIGHT * scale - 2) / (WAVE_LEVELS + 1));
                    painter.setColor(scheme.wireOne());
                    painter.fillRect((int) Math.round(sample * (WAVE_BAR_WIDTH + WAVE_BAR_GAP) * scale),
                            getHeight() - height, (int) Math.round(WAVE_BAR_WIDTH * scale), height);
                }
            } finally {
                painter.dispose();
            }
        }

    }
}
