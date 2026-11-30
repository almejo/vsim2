package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.io.CircuitReader;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import javax.imageio.ImageIO;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The pictures of «Primeros pasos» are painted from VSim's real window (FlatLaf light and dark, Spanish and English)
 * by {@link TutorialPicturePainter} and committed with the scene files. Rewrite them after changing the interface or a
 * scene, from the repository root:
 * {@code VSIM_WRITE_TUTORIAL=1 ./gradlew :ui:test --tests '*TutorialPicturesTest.writeThePictures'}. Without the flag
 * this checks that every picture is there with its size and that the committed scenes are what the builder makes.
 */
class TutorialPicturesTest {

    private static final Path RESOURCES = Path.of("src/main/resources", TutorialScenes.FOLDER);

    static Stream<String> pictureNames() {
        return TutorialPicturePainter.pictures().stream().map(TutorialPicturePainter.Picture::fileName);
    }

    static Stream<String> sceneNames() {
        return TutorialScenes.files().keySet().stream();
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "VSIM_WRITE_TUTORIAL", matches = "1")
    void writeThePictures() throws Exception {
        Files.createDirectories(RESOURCES);
        for (Map.Entry<String, Supplier<CircuitDocument>> scene : TutorialScenes.files().entrySet()) {
            Files.writeString(RESOURCES.resolve(scene.getKey()), written(scene.getValue().get()),
                    StandardCharsets.UTF_8);
        }
        TutorialPicturePainter.paintEach((picture, image) -> ImageIO.write(image, "png",
                RESOURCES.resolve(picture.fileName()).toFile()));
    }

    @ParameterizedTest
    @MethodSource("pictureNames")
    void everyPictureExistsWithItsSize(String name) throws IOException {
        TutorialPicturePainter.Picture picture = TutorialPicturePainter.pictures().stream()
                .filter(candidate -> candidate.fileName().equals(name)).findFirst().orElseThrow();
        try (InputStream stream = resource(name)) {
            assertThat(stream).as(name).isNotNull();
            BufferedImage image = ImageIO.read(stream);
            assertThat(image.getWidth()).as(name).isEqualTo(picture.width());
            assertThat(image.getHeight()).as(name).isEqualTo(picture.height());
        }
    }

    @Test
    void thereAreFivePagesAndAWelcomeInTwoLanguagesAndTwoThemesAtMostOfTheWindowsSize() {
        assertThat(TutorialPicturePainter.pictures()).hasSize(24).allSatisfy(picture -> {
            assertThat(picture.width()).isLessThanOrEqualTo(TutorialPicturePainter.WINDOW_WIDTH);
            assertThat(picture.height()).isLessThanOrEqualTo(TutorialPicturePainter.WINDOW_HEIGHT);
        });
        assertThat(pictureNames()).contains("es-light-1.png", "en-dark-5.png", "es-light-welcome.png",
                "en-dark-welcome.png");
    }

    @ParameterizedTest
    @MethodSource("sceneNames")
    void theScenesEqualTheBuilder(String name) throws Exception {
        try (InputStream stream = resource(name)) {
            assertThat(stream).as(name).isNotNull();
            CircuitDocument committed = new CircuitReader(StandardComponentTypes.registry())
                    .read(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            assertThat(written(committed)).isEqualTo(written(TutorialScenes.files().get(name).get()));
        }
    }

    /** Painting a picture installs FlatLaf and another language: both are put back for the tests that follow. */
    @Test
    void theLookAndMessagesAreRestored() throws Exception {
        LookAndFeel before = UIManager.getLookAndFeel();
        Locale language = Messages.locale();

        BufferedImage image = TutorialPicturePainter.paint(TutorialPicturePainter.pictures().get(19));

        assertThat(image.getWidth()).isEqualTo(TutorialPicturePainter.WINDOW_WIDTH);
        assertThat(UIManager.getLookAndFeel()).isSameAs(before);
        assertThat(Messages.locale()).isEqualTo(language);
    }

    /**
     * A picture is the same every time it is painted (the simulation time in the status bar included), so writing the
     * pictures again without a change rewrites the same bytes.
     */
    @Test
    void aPictureIsTheSameEveryTimeItIsPainted() throws Exception {
        TutorialPicturePainter.Picture wholeWindow = TutorialPicturePainter.pictures().get(0);

        BufferedImage first = TutorialPicturePainter.paint(wholeWindow);
        BufferedImage second = TutorialPicturePainter.paint(wholeWindow);

        assertThat(differingPixels(first, second)).as(wholeWindow.fileName()).isZero();
    }

    private static long differingPixels(BufferedImage first, BufferedImage second) {
        long differing = 0;
        for (int row = 0; row < first.getHeight(); row++) {
            for (int column = 0; column < first.getWidth(); column++) {
                if (first.getRGB(column, row) != second.getRGB(column, row)) {
                    differing++;
                }
            }
        }
        return differing;
    }

    private static InputStream resource(String name) {
        return TutorialPicturesTest.class.getResourceAsStream("/" + TutorialScenes.FOLDER + "/" + name);
    }

    private static String written(CircuitDocument document) {
        return new CircuitFormat(StandardComponentTypes.registry()).write(document);
    }
}
