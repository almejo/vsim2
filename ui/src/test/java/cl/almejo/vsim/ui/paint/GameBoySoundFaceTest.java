package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.GameBoySoundFace.Control;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The «Sonido Game Boy»'s face: scopes, silenced states, and where a click works. */
class GameBoySoundFaceTest {

    private static final ComponentType TYPE = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_SOUND);
    private static final int SIDE = 8;

    private static GameBoySoundState playing() {
        GameBoySound sound = new GameBoySound();
        sound.write(0xFF26, 0x80);
        sound.write(0xFF25, 0x11);
        sound.write(0xFF24, 0x77);
        sound.write(0xFF12, 0xF0);
        sound.write(0xFF11, 0x80);
        sound.write(0xFF13, 0x00);
        sound.write(0xFF14, 0x87);
        for (int cycle = 0; cycle < 50_000; cycle++) {
            sound.step();
        }
        return new GameBoySoundState(sound.state(), false, false, false, false);
    }

    private static BufferedImage paint(VisibleState state, Map<String, Object> parameters, Rotation rotation) {
        BufferedImage image = new BufferedImage((int) GameBoySoundFace.BODY_WIDTH * 2,
                (int) GameBoySoundFace.BODY_HEIGHT * 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.translate(GameBoySoundFace.BODY_WIDTH / 2, GameBoySoundFace.BODY_HEIGHT / 2);
        graphics.rotate(rotation.quarterTurns() * Math.PI / 2, GameBoySoundFace.BODY_WIDTH / 2,
                GameBoySoundFace.BODY_HEIGHT / 2);
        new GameBoySoundPainter().paint(graphics, TYPE, parameters, state, ColorScheme.LIGHT);
        graphics.dispose();
        return image;
    }

    private static long differences(BufferedImage first, BufferedImage second) {
        long count = 0;
        for (int y = 0; y < first.getHeight(); y++) {
            for (int x = 0; x < first.getWidth(); x++) {
                count += first.getRGB(x, y) != second.getRGB(x, y) ? 1 : 0;
            }
        }
        return count;
    }

    @Test
    void thePaletteSampleDrawsWithoutASimulation() {
        BufferedImage image = paint(VisibleState.NONE, Map.of(), Rotation.R0);

        assertThat(differences(image, new BufferedImage(image.getWidth(), image.getHeight(),
                BufferedImage.TYPE_INT_ARGB))).isGreaterThan(1000);
    }

    @Test
    void aPlayingChipDrawsMoreThanAnIdleOne() {
        assertThat(differences(paint(playing(), Map.of(), Rotation.R0), paint(VisibleState.NONE, Map.of(),
                Rotation.R0))).isGreaterThan(100);
    }

    @Test
    void aSilencedChannelOrPartLooksDifferent() {
        BufferedImage normal = paint(playing(), Map.of(), Rotation.R0);

        assertThat(differences(normal, paint(playing(), Map.of(GameBoySoundTypes.channelMuted(0), true),
                Rotation.R0))).isGreaterThan(50);
        assertThat(differences(normal, paint(playing(), Map.of(GameBoySoundTypes.MUTED, true), Rotation.R0)))
                .isGreaterThan(50);
    }

    @Test
    void everyTurnDraws() {
        for (Rotation rotation : Rotation.values()) {
            assertThat(differences(paint(playing(), Map.of(), rotation), paint(VisibleState.NONE, Map.of(),
                    rotation))).isGreaterThan(0);
        }
    }

    @Test
    void theTextsComeFromTheBundle() {
        GameBoySound.State state = playing().sound();

        assertThat(GameBoySoundTexts.note(state, 0)).isEqualTo("512 Hz");
        assertThat(GameBoySoundTexts.routing(state, 0)).isEqualTo("L R");
        assertThat(GameBoySoundTexts.power(state)).isEqualTo(Messages.text("gameBoySound.face.on"));
        assertThat(GameBoySoundTexts.registerName(0xFF16)).isEqualTo("NR21");
        assertThat(GameBoySoundTexts.registerName(0xFF1A)).isEqualTo("NR30");
        assertThat(GameBoySoundTexts.registerName(0xFF20)).isEqualTo("NR41");
    }

    private static Optional<Control> controlAt(double x, double y, Rotation rotation) {
        return GameBoySoundFace.controlAt(TYPE, new Orientation(rotation, false), new Point2D.Double(x, y));
    }

    /** The upright point (x, y) of the face, as the part's own pixels for a part turned by {@code rotation}. */
    private static Point2D turned(double x, double y, Rotation rotation) {
        double width = GameBoySoundFace.BODY_WIDTH;
        double height = GameBoySoundFace.BODY_HEIGHT;
        boolean sideways = rotation.quarterTurns() % 2 != 0;
        double frameWidth = sideways ? height : width;
        double frameHeight = sideways ? width : height;
        double scale = Math.min(1, Math.min(frameWidth / GameBoySoundFace.CONTENT_WIDTH,
                frameHeight / GameBoySoundFace.CONTENT_HEIGHT));
        double faceX = (frameWidth - GameBoySoundFace.CONTENT_WIDTH * scale) / 2 + x * scale;
        double faceY = (frameHeight - GameBoySoundFace.CONTENT_HEIGHT * scale) / 2 + y * scale;
        java.awt.geom.AffineTransform toBody = PartTransform.uprightAbout(new Orientation(rotation, false),
                width / 2, height / 2);
        toBody.translate((width - frameWidth) / 2, (height - frameHeight) / 2);
        return toBody.transform(new Point2D.Double(faceX, faceY), null);
    }

    @Test
    void theSpeakerAndEachStepOfTheBarAreControlsAndTheRestIsNot() {
        Point2D speaker = turned(185, 28, Rotation.R0);
        Point2D lastStep = turned(200 + 6 * 11 + 4, 28, Rotation.R0);

        assertThat(GameBoySoundFace.controlAt(TYPE, new Orientation(Rotation.R0, false), speaker))
                .contains(Control.SPEAKER);
        assertThat(GameBoySoundFace.controlAt(TYPE, new Orientation(Rotation.R0, false), lastStep))
                .contains(Control.step(GameBoySoundFace.STEPS));
        assertThat(controlAt(20, 20, Rotation.R0)).isEmpty();
        assertThat(controlAt(-50, -50, Rotation.R0)).isEmpty();
    }

    @Test
    void theControlsAreFoundWhateverTheTurn() {
        for (Rotation rotation : Rotation.values()) {
            Point2D speaker = turned(185, 28, rotation);

            assertThat(GameBoySoundFace.controlAt(TYPE, new Orientation(rotation, false), speaker))
                    .as("speaker turned %s", rotation).contains(Control.SPEAKER);
        }
    }

    @Test
    void aStepsVolumeIsItsShareOfTheBarAndTheLastIsFull() {
        assertThat(Control.step(GameBoySoundFace.STEPS).percent()).isEqualTo(100);
        assertThat(Control.step(1).percent()).isEqualTo(14);
        assertThat(SIDE).isPositive();
    }

    @Test
    void theContinuousSwitchSitsUnderTheScopesWhateverTheTurn() {
        for (Rotation rotation : Rotation.values()) {
            assertThat(GameBoySoundFace.controlAt(TYPE, new Orientation(rotation, false), turned(240, 219, rotation)))
                    .as("switch turned %s", rotation).contains(Control.CONTINUOUS);
        }
    }
}
