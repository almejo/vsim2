package cl.almejo.vsim.ui.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class LinuxDrawingTest {

    @Test
    void linuxDrawsWithoutXrender() {
        Properties properties = on("Linux");

        LinuxDrawing.choose(properties);

        assertThat(properties).containsEntry(LinuxDrawing.XRENDER, "false");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Windows 11", "Mac OS X"})
    void theOtherSystemsAreLeftAlone(String system) {
        Properties properties = on(system);

        LinuxDrawing.choose(properties);

        assertThat(properties).doesNotContainKey(LinuxDrawing.XRENDER);
    }

    @Test
    void aValueGivenAtTheStartWins() {
        Properties properties = on("Linux");
        properties.setProperty(LinuxDrawing.XRENDER, "true");

        LinuxDrawing.choose(properties);

        assertThat(properties).containsEntry(LinuxDrawing.XRENDER, "true");
    }

    private static Properties on(String system) {
        Properties properties = new Properties();
        properties.setProperty("os.name", system);
        return properties;
    }
}
