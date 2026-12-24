package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.library.PieceMemories;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.memory.MemoryLinkPaths;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import cl.almejo.vsim.ui.theme.WrappedErrorText;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InstanceNames;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * The memory rows of the «Propiedades» tab (memory spec §4, §4.1): «Contenido» says whether the words live in the
 * circuit or in a linked file, with «Editar contenido…» and «Abrir en editor externo»; a linked file that cannot be
 * used says why; and contents beyond the last word or wider than the word are warned about («⚠ El contenido tiene
 * 300 palabras y la memoria 256…») with «Agrandar a 512» / «Ensanchar a 10 bits» (one undo step each) and «Ver en
 * el editor». Nothing is ever cut.
 */
final class MemoryInspectorRows implements PropertiesPanel.ComponentRows {

    private final EditorView view;
    private final MemoryEditorLauncher launcher;
    private final MemoryLinkActions links;
    private final LinkedMemoryWatcher watcher;

    MemoryInspectorRows(EditorView view, MemoryEditorLauncher launcher, MemoryLinkActions links,
                        LinkedMemoryWatcher watcher) {
        this.view = view;
        this.launcher = launcher;
        this.links = links;
        this.watcher = watcher;
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (MemoryTypes.kindOf(component.typeId()).isEmpty()) {
            return;
        }
        ComponentType type = view.openDocument().registry().typeOf(component);
        Map<String, Object> resolved = type.resolveParameters(component.parameters());
        long words = MemoryTypes.words(resolved);
        int width = (Integer) resolved.get(MemoryTypes.WIDTH);
        // inside a component, the piece of «Valores de» may start from its own contents (spec §6.6b)
        String text = view.openDocument().pieceMemoryContents().getOrDefault(component.id(),
                (String) resolved.get(MemoryTypes.CONTENTS));
        MemoryContents contents = MemoryContents.decode(text);
        addContentRows(component, rows);
        watcher.problem(component.id()).ifPresent(problem ->
                rows.addWide(named(new WrappedErrorText(problem), "memory.inspector.problem")));
        if (contents.highestAddress() >= words) {
            addHiddenWordsRows(component, contents, words, rows);
        }
        if (contents.widestBits() > width) {
            addHiddenBitsRows(component, contents, width, rows);
        }
    }

    private void addContentRows(Component component, PropertiesPanel.Rows rows) {
        String link = MemoryLinkPaths.linkOf(component);
        boolean linked = !link.isBlank();
        String format = formatName(component);
        String source = String.valueOf(component.parameters().getOrDefault(MemoryTypes.SOURCE, ""));
        String where = linked
                ? withFormat(Messages.format("memory.inspector.linked",
                MemoryLinkPaths.displayPath(link, view.openDocument().path())), format)
                : !source.isEmpty() ? withFormat(Messages.format("memory.inspector.copyOf", source), format)
                : ownPieceName(component.id()).map(piece -> Messages.format("memory.inspector.ownPiece", piece))
                .orElseGet(() -> Messages.text("memory.inspector.inCircuit"));
        // A long place («Enlazado: …», a wider system font) shortens with «…» instead of widening the panel; the
        // tooltip keeps the whole text.
        JLabel place = named(new JLabel(where), "memory.inspector.contents");
        place.setToolTipText(where);
        place.setMinimumSize(new java.awt.Dimension(0, place.getPreferredSize().height));
        rows.add(Messages.text("memory.inspector.contents"), place);
        ElementId id = component.id();
        JButton edit = button("memory.inspector.edit", Messages.text("memory.menu.edit"),
                () -> launcher.open(view, id, OptionalLong.empty()));
        JButton external = button("memory.inspector.external", Messages.text("memory.inspector.external"),
                () -> links.openExternal(view, id));
        external.setEnabled(linked);
        rows.add("", line(edit, external));
    }

    /** «texto» or «binario», "" when the memory does not know how its file was read. */
    private static String formatName(Component component) {
        return switch (String.valueOf(component.parameters().getOrDefault(MemoryTypes.SOURCE_FORMAT, ""))) {
            case MemoryTypes.SOURCE_FORMAT_BINARY, MemoryTypes.SOURCE_FORMAT_BINARY_BIG_ENDIAN ->
                    Messages.text("memory.face.format.binary");
            case MemoryTypes.SOURCE_FORMAT_TEXT -> Messages.text("memory.face.format.text");
            default -> "";
        };
    }

    private static String withFormat(String place, String format) {
        return format.isEmpty() ? place : Messages.format("memory.inspector.withFormat", place, format);
    }

    /**
     * In a component tab, the piece of «Valores de» when it keeps its own contents of memory {@code id} (spec §6.6b),
     * which are what it starts with instead of the component's.
     */
    private Optional<String> ownPieceName(ElementId id) {
        OpenDocument place = view.openDocument();
        Optional<String> context = place.isBody() ? place.contextPath() : Optional.empty();
        return context.filter(path -> place.parent()
                        .flatMap(circuit -> PieceMemories.stored(circuit.document(), PieceMemories.placeOf(path, id)))
                        .isPresent())
                .map(path -> InstanceNames.routeText(path, place.parent().orElseThrow().document()));
    }

    private void addHiddenWordsRows(Component component, MemoryContents contents, long words,
                                    PropertiesPanel.Rows rows) {
        long stored = contents.highestAddress() + 1;
        rows.addWide(named(new WrappedErrorText(Messages.format("memory.inspector.hiddenWords",
                String.valueOf(stored), String.valueOf(words), String.valueOf(stored - words))),
                "memory.inspector.hidden"));
        ElementId id = component.id();
        JButton see = button("memory.inspector.view", Messages.text("memory.inspector.view"),
                () -> launcher.open(view, id, OptionalLong.of(words - 1)));
        long grown = wordsToShow(contents);
        if (grown > words) {
            String grownText = String.valueOf(grown);
            JButton grow = button("memory.inspector.grow", Messages.format("memory.inspector.grow",
                    Messages.choiceName(MemoryTypes.WORDS, grownText)),
                    () -> change(id, MemoryTypes.WORDS, grownText, "command.growMemory"));
            rows.add("", line(grow, see));
        } else {
            rows.add("", line(see));
        }
    }

    private void addHiddenBitsRows(Component component, MemoryContents contents, int width,
                                   PropertiesPanel.Rows rows) {
        int widest = Math.min(MemoryTypes.MAXIMUM_WIDTH, contents.widestBits());
        rows.addWide(named(new WrappedErrorText(Messages.format("memory.inspector.hiddenBits", widest, width)),
                "memory.inspector.hiddenBits"));
        ElementId id = component.id();
        rows.add("", line(button("memory.inspector.widen", Messages.format("memory.inspector.widen", widest),
                () -> change(id, MemoryTypes.WIDTH, widest, "command.widenMemory"))));
    }

    /** The words a memory needs to show every stored word: the next power of 2, at most 32M. */
    static long wordsToShow(MemoryContents contents) {
        return MemoryFileImport.wordsFor(contents);
    }

    private void change(ElementId id, String parameter, Object value, String descriptionKey) {
        MemoryLinks.memory(view.openDocument(), id).ifPresent(component -> view.openDocument().execute(
                MemoryLinks.changing(view.openDocument(), component, Map.of(parameter, value), descriptionKey)));
    }

    private static JButton button(String name, String text, Runnable action) {
        JButton button = new JButton(text);
        button.setName(name);
        button.addActionListener(event -> action.run());
        return button;
    }

    private static JPanel line(JButton... buttons) {
        JPanel line = new JPanel(new MigLayout("insets 0, wrap 1, gapy 4", "[grow, fill]"));
        line.setOpaque(false);
        for (JButton button : buttons) {
            button.setToolTipText(button.getText());
            line.add(button, "growx, wmin 0");
        }
        return line;
    }

    private static <T extends java.awt.Component> T named(T component, String name) {
        component.setName(name);
        return component;
    }
}
