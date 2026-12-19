package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ParameterProblem;
import cl.almejo.vsim.core.component.ParameterProblemException;
import cl.almejo.vsim.core.component.ParameterProfiles;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.io.CircuitFormatException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.core.component.standard.PixelScreenTypes.BITS;
import static cl.almejo.vsim.core.component.standard.PixelScreenTypes.COORDINATES;
import static cl.almejo.vsim.core.component.standard.PixelScreenTypes.HEIGHT;
import static cl.almejo.vsim.core.component.standard.PixelScreenTypes.INPUT;
import static cl.almejo.vsim.core.component.standard.PixelScreenTypes.PALETTE;
import static cl.almejo.vsim.core.component.standard.PixelScreenTypes.PIXELS_PER_WRITE;
import static cl.almejo.vsim.core.component.standard.PixelScreenTypes.SCALE;
import static cl.almejo.vsim.core.component.standard.PixelScreenTypes.WIDTH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The «Pantalla de píxeles»: its parameters, what cannot go together, its profiles and its pins (spec §3). */
class PixelScreenTypesTest {

    private static final ComponentType SCREEN = StandardComponentTypes.registry()
            .require(StandardComponentTypes.PIXEL_SCREEN);

    private static void assertRefused(Map<String, Object> parameters, String name, String key, Object... arguments) {
        assertThat(SCREEN.check(parameters)).as("%s", parameters)
                .contains(new ParameterProblem(name, key, List.of(arguments)));
        assertThatThrownBy(() -> SCREEN.resolveParameters(parameters)).isInstanceOf(ParameterProblemException.class);
    }

    private static Map<String, Object> profile(String name) {
        return ParameterProfiles.apply(SCREEN, Map.of(), name);
    }

    @Test
    void aNewPartIsASmallBlackAndWhiteScreen() {
        Map<String, Object> defaults = SCREEN.resolveParameters(Map.of());

        assertThat(defaults).containsEntry(WIDTH, 32).containsEntry(HEIGHT, 32).containsEntry(BITS, "1")
                .containsEntry(PIXELS_PER_WRITE, "1").containsEntry(SCALE, "2")
                .containsEntry(StandardParameters.EDGE.name(), StandardParameters.RISING);
        assertThat(ParameterProfiles.differences(SCREEN, defaults)).isEmpty();
        assertThat(PixelScreenTypes.format(defaults).colorOf(1)).isEqualTo(0xFFFFFF);
    }

    @Test
    void everyProfileIsValidWhateverTheScreenHadBefore() {
        for (String input : List.of(PixelScreenTypes.SEQUENCE, COORDINATES)) {
            Map<String, Object> before = Map.of(INPUT, input, WIDTH, 639, BITS, "2", PALETTE,
                    PixelScreenTypes.PALETTE_OWN);
            for (String name : PixelScreenTypes.PROFILES) {
                Map<String, Object> chosen = ParameterProfiles.apply(SCREEN, before, name);
                assertThat(SCREEN.check(chosen)).as(name).isEmpty();
                assertThat(ParameterProfiles.differences(SCREEN, chosen)).as(name).isEmpty();
                assertThat(SCREEN.resolveParameters(chosen)).as("%s keeps the way in", name)
                        .containsEntry(INPUT, input);
            }
        }
    }

    @Test
    void theProfilesHaveTheSizesOfTheSpec() {
        assertThat(profile(PixelScreenTypes.PROFILE_GAME_BOY)).containsEntry(WIDTH, 160).containsEntry(HEIGHT, 144)
                .containsEntry(BITS, "2").containsEntry(PIXELS_PER_WRITE, "8").containsEntry(SCALE, "4");
        assertThat(profile(PixelScreenTypes.PROFILE_DIRECT_COLOR)).containsEntry(WIDTH, 320)
                .containsEntry(HEIGHT, 240).containsEntry(BITS, "16").containsEntry(PIXELS_PER_WRITE, "4");
        assertThat(SCREEN.specializedFor(profile(PixelScreenTypes.PROFILE_GAME_BOY)).size())
                .isEqualTo(new GridSize(42, 39));
    }

    @Test
    void aWidthThatIsNotAMultipleOfTheWriteIsRefusedWithTheNearestOnesThatWork() {
        assertRefused(Map.of(WIDTH, 50, PIXELS_PER_WRITE, "8"), WIDTH, PixelScreenTypes.WIDTH_NOT_MULTIPLE, 50, 8, 48,
                56);
        assertRefused(Map.of(WIDTH, 639, PIXELS_PER_WRITE, "8"), WIDTH, PixelScreenTypes.WIDTH_NOT_MULTIPLE, 639, 8,
                632, 640);
        assertRefused(Map.of(WIDTH, 9, PIXELS_PER_WRITE, 2), WIDTH, PixelScreenTypes.WIDTH_NOT_MULTIPLE, 9, 2, 8, 10);
        assertThat(SCREEN.check(Map.of(WIDTH, 56, PIXELS_PER_WRITE, "8"))).isEmpty();
    }

    @Test
    void theWidthsOfferedAreAlwaysValid() {
        for (String pixels : List.of("1", "2", "4", "8")) {
            for (int width = 8; width <= 640; width++) {
                SCREEN.check(Map.of(WIDTH, width, PIXELS_PER_WRITE, pixels)).ifPresent(problem -> {
                    for (Object offered : problem.arguments().subList(2, 4)) {
                        SCREEN.resolveParameters(Map.of(WIDTH, offered, PIXELS_PER_WRITE, pixels));
                    }
                });
            }
        }
    }

    @Test
    void aWriteOfMoreThanSixtyFourBitsIsRefusedWithTheMostPixelsThatFit() {
        assertRefused(Map.of(BITS, "16", PIXELS_PER_WRITE, "8"), PIXELS_PER_WRITE, PixelScreenTypes.WRITE_TOO_WIDE,
                16, 8, 4);
        assertThat(SCREEN.check(Map.of(BITS, "16", PIXELS_PER_WRITE, "4"))).isEmpty();
        assertThat(SCREEN.check(Map.of(BITS, "8", PIXELS_PER_WRITE, "8"))).isEmpty();
    }

    @Test
    void byCoordinatesThePixelsPerWriteDoNotCount() {
        assertThat(SCREEN.check(Map.of(INPUT, COORDINATES, WIDTH, 50, BITS, "16", PIXELS_PER_WRITE, "8"))).isEmpty();
    }

    @Test
    void aPaletteThatDoesNotExistForTheBitsIsRefused() {
        for (String bits : List.of("4", "8")) {
            assertRefused(Map.of(BITS, bits, PALETTE, PixelScreenTypes.PALETTE_GREENS), PALETTE,
                    PixelScreenTypes.GREENS_NEED_FEW_BITS, Integer.parseInt(bits));
        }
        for (String bits : List.of("1", "2")) {
            assertRefused(Map.of(BITS, bits, PALETTE, PixelScreenTypes.PALETTE_COLORS), PALETTE,
                    PixelScreenTypes.COLORS_NEED_MANY_BITS, Integer.parseInt(bits));
        }
        assertRefused(Map.of(BITS, "8", PALETTE, PixelScreenTypes.PALETTE_OWN), PALETTE,
                PixelScreenTypes.OWN_PALETTE_NEEDS_FEW_BITS, 8);
    }

    @Test
    void eachNumberOfBitsHasItsPalettesTheOneToUseFirst() {
        assertThat(PixelScreenTypes.palettesFor(1)).containsExactly("greys", "greens", "own");
        assertThat(PixelScreenTypes.palettesFor(2)).containsExactly("greens", "greys", "own");
        assertThat(PixelScreenTypes.palettesFor(4)).containsExactly("colors", "greys", "own");
        assertThat(PixelScreenTypes.palettesFor(8)).containsExactly("colors", "greys");
        assertThat(PixelScreenTypes.palettesFor(16)).containsExactly("greys");
        assertThat(PixelScreenTypes.bitsFor("own")).containsExactly(1, 2, 4);
    }

    @Test
    void aPaletteIsAcceptedExactlyWhenItIsOneOfThoseOfTheBits() {
        for (int bits : List.of(1, 2, 4, 8)) {
            for (String palette : PixelScreenTypes.PALETTES) {
                assertThat(SCREEN.check(Map.of(BITS, String.valueOf(bits), PALETTE, palette)).isEmpty())
                        .as("%s with %d bits", palette, bits)
                        .isEqualTo(PixelScreenTypes.palettesFor(bits).contains(palette));
            }
        }
    }

    /** One value at a time can always get from any valid screen to any other: greys go with every number of bits. */
    @Test
    void greysGoWithEveryNumberOfBitsAndDirectColourIgnoresThePalette() {
        for (String bits : List.of("1", "2", "4", "8", "16")) {
            assertThat(SCREEN.check(Map.of(BITS, bits, PALETTE, PixelScreenTypes.PALETTE_GREYS))).isEmpty();
        }
        for (String palette : PixelScreenTypes.PALETTES) {
            Map<String, Object> direct = SCREEN.resolveParameters(Map.of(BITS, "16", PALETTE, palette));
            assertThat(PixelScreenTypes.format(direct).colorOf(0xF800)).isEqualTo(0xFF0000);
        }
    }

    @Test
    void aFileEditedByHandIsRefusedWithTheReason() {
        assertThatThrownBy(() -> new CircuitFormat(StandardComponentTypes.registry()).read("""
                {"formatVersion":2,"kind":"circuit","components":[{"id":"c1","type":"pixel-screen","x":0,"y":0,
                  "parameters":{"width":50,"pixels-per-write":"8"}}]}
                """)).isInstanceOf(CircuitFormatException.class)
                .hasMessageContaining(PixelScreenTypes.WIDTH_NOT_MULTIPLE).hasMessageContaining("48")
                .hasCauseInstanceOf(ParameterProblemException.class);
    }

    @Test
    void valuesThatCannotBeReadAreLeftToTheirOwnParameter() {
        for (Map<String, Object> raw : List.<Map<String, Object>>of(Map.of(WIDTH, "x"), Map.of(WIDTH, 7),
                Map.of(BITS, "3"), Map.of(PIXELS_PER_WRITE, "16"), Map.of(INPUT, "other"), Map.of(PALETTE, "?"))) {
            assertThat(SCREEN.check(raw)).as("%s", raw).isEmpty();
            assertThatThrownBy(() -> SCREEN.resolveParameters(raw)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(SCREEN.check(null)).isEmpty();
    }

    @Test
    void inOrderItHasTheTerminalsPinsAndIni() {
        ComponentType screen = SCREEN.specializedFor(profile(PixelScreenTypes.PROFILE_GAME_BOY));

        assertThat(screen.pins()).extracting(PinSpec::name).containsExactly("D", "CLK", "WE", "CLR", "INI");
        assertThat(screen.pins()).extracting(PinSpec::width).containsExactly(16, 1, 1, 1, 1);
    }

    @Test
    void byCoordinatesItHasXAndYAsWideAsTheSizeNeeds() {
        ComponentType screen = SCREEN.specializedFor(Map.of(INPUT, COORDINATES, WIDTH, 160, HEIGHT, 128, BITS, "4",
                PIXELS_PER_WRITE, "8"));

        assertThat(screen.pins()).extracting(PinSpec::name).containsExactly("D", "CLK", "WE", "CLR", "X", "Y");
        assertThat(screen.pins()).extracting(PinSpec::width).containsExactly(4, 1, 1, 1, 8, 7);
    }

    @Test
    void theSmallestScreenStillHasRoomForItsPins() {
        for (String input : List.of(PixelScreenTypes.SEQUENCE, COORDINATES)) {
            ComponentType screen = SCREEN.specializedFor(Map.of(INPUT, input, WIDTH, 8, HEIGHT, 8, SCALE, "8"));
            for (PinSpec pin : screen.pins()) {
                boolean left = pin.position().x() == 0 && pin.position().y() < screen.size().height();
                boolean bottom = pin.position().y() == screen.size().height()
                        && pin.position().x() < screen.size().width();
                assertThat(left || bottom).as("%s %s", input, pin).isTrue();
            }
        }
    }

    @Test
    void whatOnlyChangesItsLookNeverTouchesTheSimulation() {
        Map<String, Object> plain = SCREEN.behaviorParameters(Map.of());
        assertThat(SCREEN.behaviorParameters(Map.of(PALETTE, PixelScreenTypes.PALETTE_GREENS,
                PixelScreenTypes.SHOW_CURSOR, true, PixelScreenTypes.OWN_PALETTE, "#FF0000"))).isEqualTo(plain);
        assertThat(StandardComponentTypes.isMirrorable(StandardComponentTypes.PIXEL_SCREEN)).isFalse();
    }
}
