package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysCell;
import cl.almejo.vsim.core.io.verilog.YosysModule;
import cl.almejo.vsim.core.io.verilog.YosysNetlist;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The Verilog files a netlist's {@code src} attributes name ({@code file.v:10.19-10.30}, several places joined by
 * {@code |}), read from the JSON's folder when they are there. Only files inside that folder are read, and a file
 * that is missing or unreadable is left out: the machines' state names then fall back to S0, S1… with their note.
 */
final class VerilogSources {

    private static final long LARGEST_FILE_BYTES = 5L * 1024 * 1024;

    private VerilogSources() {
    }

    /** The texts of the files the netlist names that exist under {@code directory}; the others are left out. */
    static List<String> read(Path directory, YosysNetlist netlist) {
        Path root = directory.toAbsolutePath().normalize();
        List<String> texts = new ArrayList<>();
        for (String name : names(netlist)) {
            readInside(root, name).ifPresent(texts::add);
        }
        return texts;
    }

    private static Set<String> names(YosysNetlist netlist) {
        Set<String> names = new LinkedHashSet<>();
        for (YosysModule module : netlist.modules().values()) {
            addNames(names, module.attributes().get("src"));
            for (YosysCell cell : module.cells().values()) {
                addNames(names, cell.attributes().get("src"));
            }
        }
        return names;
    }

    private static void addNames(Set<String> names, String source) {
        if (source == null) {
            return;
        }
        for (String place : source.split("\\|")) {
            int colon = place.lastIndexOf(':');
            String name = colon < 0 ? place : place.substring(0, colon);
            if (!name.isBlank()) {
                names.add(name);
            }
        }
    }

    private static Optional<String> readInside(Path root, String name) {
        try {
            Path file = root.resolve(name).normalize();
            if (!file.startsWith(root) || !Files.isRegularFile(file) || Files.size(file) > LARGEST_FILE_BYTES) {
                return Optional.empty();
            }
            return Optional.of(Files.readString(file));
        } catch (IOException | InvalidPathException | SecurityException unreadable) {
            return Optional.empty();
        }
    }
}
