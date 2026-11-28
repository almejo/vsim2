package cl.almejo.vsim.ui.minimap;

import java.awt.Color;

/** One set of easy-to-tell colours for the map tests, so a test can count the pixels of each layer. */
final class MapTestColours {

    static final MapColours SAMPLE = new MapColours(new Color(0xFFFFFF), new Color(0xF0E0A0),
            new Color(0x808080), new Color(0xA00000), new Color(0x00C000), new Color(0x102030), new Color(0x8080FF),
            new Color(0x0050FF), new Color(0xFF0000));

    private MapTestColours() {
    }
}
