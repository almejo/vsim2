package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.pixels.OwnPalette;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.ColorSwatches;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The colours of «Paleta propia» in the «Propiedades» tab (spec §3.2), shown only with that palette: one swatch per
 * number (2, 4 or 16, each with its number written on it) and, under them, the colours to give the number chosen. Each
 * pick writes the hidden {@code own-palette} parameter as one command (one undo step). The palette always holds the
 * sixteen colours, so fewer bits show the first ones and keep the rest for when the bits grow again.
 */
public final class PixelScreenRows implements PropertiesPanel.ComponentRows {

    /** The name of the swatches of the numbers, for tests. */
    public static final String NUMBERS_NAME = "pixelScreen.ownNumbers";
    /** The name of the swatches of the colours to give the number chosen, for tests. */
    public static final String COLORS_NAME = "pixelScreen.ownColors";

    /** The colours offered besides the one the number has: the palette's starting ones, then eight more. */
    private static final List<Integer> PRESETS = Stream.concat(OwnPalette.colors(OwnPalette.DEFAULT).stream(),
            Stream.of(0xB71C1C, 0x1B5E20, 0x0D47A1, 0xF57F17, 0x4A148C, 0x006064, 0xBCAAA4, 0xECEFF1)).toList();
    private static final String UNDO_NAME = "command.ownPaletteColor";

    private final OpenDocument openDocument;
    /** The number each screen had chosen, so the rows built again after an edit keep it. */
    private final Map<ElementId, Integer> chosenNumbers = new HashMap<>();

    public PixelScreenRows(OpenDocument openDocument) {
        this.openDocument = Objects.requireNonNull(openDocument, "openDocument");
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.PIXEL_SCREEN)) {
            return;
        }
        Map<String, Object> resolved = openDocument.registry().typeOf(component)
                .resolveParameters(component.parameters());
        int bits = Integer.parseInt(String.valueOf(resolved.get(PixelScreenTypes.BITS)));
        if (!PixelScreenTypes.PALETTE_OWN.equals(resolved.get(PixelScreenTypes.PALETTE))
                || bits >= PixelFormat.DIRECT_BITS || !PixelScreenPalettes.offered(bits).contains(
                PixelScreenTypes.PALETTE_OWN)) {
            return;
        }
        List<Integer> colors = OwnPalette.colors(String.valueOf(resolved.get(PixelScreenTypes.OWN_PALETTE)));
        int count = 1 << bits;
        int number = Math.min(chosenNumbers.getOrDefault(component.id(), 0), count - 1);
        JPanel picker = new JPanel(new MigLayout("insets 0, gap 2, wrap 1", "[grow, fill]"));
        picker.setOpaque(false);
        fillPicker(picker, component.id(), number, colors);
        JPanel panel = new JPanel(new MigLayout("insets 0, gap 4, wrap 1", "[grow, fill]"));
        panel.setOpaque(false);
        panel.add(new JLabel(Messages.text("pixelScreen.ownPalette.pickNumber")));
        panel.add(numbers(component.id(), number, colors.subList(0, count), picker, colors));
        panel.add(picker);
        rows.add(Messages.text("pixelScreen.ownPalette.caption"), panel);
    }

    private ColorSwatches<Integer> numbers(ElementId id, int selected, List<Integer> colors, JPanel picker,
                                           List<Integer> allColors) {
        ColorSwatches<Integer> numbers = new ColorSwatches<>(IntStream.range(0, colors.size()).boxed().toList(),
                selected, number -> Messages.format("pixelScreen.ownPalette.number", String.valueOf(number),
                        hex(colors.get(number))),
                number -> Optional.of(new Color(colors.get(number))), number -> Optional.of(String.valueOf(number)));
        numbers.setName(NUMBERS_NAME);
        numbers.addChoiceListener(() -> {
            chosenNumbers.put(id, numbers.selectedValue());
            fillPicker(picker, id, numbers.selectedValue(), allColors);
        });
        return numbers;
    }

    /** The colours to give {@code number}: the presets, and its own first when it is not one of them. */
    private void fillPicker(JPanel picker, ElementId id, int number, List<Integer> colors) {
        int current = colors.get(number);
        List<Integer> offered = new ArrayList<>();
        if (!PRESETS.contains(current)) {
            offered.add(current);
        }
        offered.addAll(PRESETS);
        ColorSwatches<Integer> swatches = new ColorSwatches<>(offered, current, PixelScreenRows::hex,
                rgb -> Optional.of(new Color(rgb)));
        swatches.setName(COLORS_NAME);
        swatches.addChoiceListener(() -> give(id, number, swatches.selectedValue()));
        picker.removeAll();
        picker.add(new JLabel(Messages.format("pixelScreen.ownPalette.colorOf", String.valueOf(number))));
        picker.add(swatches);
        picker.revalidate();
        picker.repaint();
    }

    /** One edit: {@code number} of the screen {@code id} takes {@code rgb}, the other fifteen colours as they were. */
    private void give(ElementId id, int number, int rgb) {
        Optional<Component> component = openDocument.document().component(id);
        if (component.isEmpty()) {
            return;
        }
        ComponentType type = openDocument.registry().typeOf(component.get());
        Map<String, Object> parameters = new HashMap<>(type.resolveParameters(component.get().parameters()));
        List<Integer> colors = new ArrayList<>(OwnPalette.colors(String.valueOf(
                parameters.get(PixelScreenTypes.OWN_PALETTE))));
        colors.set(number, rgb);
        parameters.put(PixelScreenTypes.OWN_PALETTE, colors.stream().map(PixelScreenRows::hex)
                .collect(Collectors.joining(",")));
        openDocument.execute(new ChangeParametersCommand(id, type, parameters, UNDO_NAME));
    }

    private static String hex(int rgb) {
        return String.format("#%06X", rgb);
    }
}
