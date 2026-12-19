package cl.almejo.vsim.core.pixels;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * «Paleta propia» as the circuit keeps it: the colours of the numbers 0 to 15, {@code #RRGGBB} separated by commas. It
 * always holds the sixteen, so a screen given fewer bits uses the first ones and gets the others back with more.
 */
public final class OwnPalette {

    /** The colours it has: one for each number of 4 bits, the most an own palette goes with. */
    public static final int SIZE = 16;
    /** Where an own palette starts: black, white and fourteen colours easy to tell apart. */
    public static final String DEFAULT = "#000000,#FFFFFF,#E53935,#43A047,#1E88E5,#FDD835,#8E24AA,#00ACC1,"
            + "#FB8C00,#6D4C41,#9E9E9E,#616161,#F06292,#AED581,#4FC3F7,#FFF59D";

    private static final Pattern COLOR = Pattern.compile("#?[0-9A-Fa-f]{6}");

    private OwnPalette() {
    }

    /**
     * {@code text} as it is kept: in capitals, and with the default's colours for the last numbers when it gives fewer
     * than {@link #SIZE}.
     *
     * @throws IllegalArgumentException when it is not 1 to {@link #SIZE} colours
     */
    public static String normalize(String text) {
        List<String> given = Arrays.stream(text.split(",", -1)).map(String::strip).toList();
        if (given.size() > SIZE || !given.stream().allMatch(color -> COLOR.matcher(color).matches())) {
            throw new IllegalArgumentException("a palette is 1 to " + SIZE
                    + " colours #RRGGBB separated by commas: " + text);
        }
        List<String> colors = new ArrayList<>(given);
        colors.addAll(Arrays.asList(DEFAULT.split(",")).subList(given.size(), SIZE));
        return colors.stream().map(OwnPalette::canonical).collect(Collectors.joining(","));
    }

    /** The {@link #SIZE} colours of {@code text} (normalized or not), as {@code 0xRRGGBB}. */
    public static List<Integer> colors(String text) {
        return Arrays.stream(normalize(text).split(",")).map(color -> Integer.parseInt(color.substring(1), 16))
                .toList();
    }

    private static String canonical(String color) {
        return (color.startsWith("#") ? color : "#" + color).toUpperCase(Locale.ROOT);
    }
}
