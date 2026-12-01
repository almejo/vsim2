package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.verilog.YosysNetlist;
import cl.almejo.vsim.core.io.verilog.YosysNetlistReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class VerilogSourcesTest {

    @TempDir
    Path folder;

    private static YosysNetlist netlist(String... sources) throws CircuitFormatException {
        StringBuilder cells = new StringBuilder();
        for (int index = 0; index < sources.length; index++) {
            cells.append(index == 0 ? "" : ",").append("\"c").append(index).append("\": {\"type\": \"$and\", ")
                    .append("\"attributes\": {\"src\": \"").append(sources[index]).append("\"}}");
        }
        String json = "{\"modules\": {\"m\": {\"attributes\": {\"src\": \"" + sources[0] + "\"}, \"cells\": {"
                + cells + "}}}}";
        return YosysNetlistReader.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void readsTheFilesTheSrcAttributesNameFromTheJsonsFolder() throws Exception {
        Files.writeString(folder.resolve("un módulo.v"), "module m; endmodule");

        assertThat(VerilogSources.read(folder, netlist("un módulo.v:3.1-3.9", "un módulo.v:4.1-4.2")))
                .containsExactly("module m; endmodule");
    }

    @Test
    void aFileThatIsNotThereIsLeftOutWithoutAFuss() throws Exception {
        assertThat(VerilogSources.read(folder, netlist("falta.v:1.1-1.2"))).isEmpty();
    }

    @Test
    void aNameOutsideTheFolderIsNeverRead() throws Exception {
        Path outside = Files.writeString(folder.resolve("fuera.v"), "secreto");
        Path inner = Files.createDirectory(folder.resolve("adentro"));

        assertThat(VerilogSources.read(inner, netlist("../fuera.v:1.1-1.2"))).isEmpty();
        assertThat(VerilogSources.read(inner, netlist(outside.toAbsolutePath() + ":1.1-1.2"))).isEmpty();
    }

    @Test
    void severalPlacesInOneSrcAreAllRead() throws IOException, CircuitFormatException {
        Files.writeString(folder.resolve("a.v"), "A");
        Files.writeString(folder.resolve("b.v"), "B");

        assertThat(VerilogSources.read(folder, netlist("a.v:1.1-1.2|b.v:2.1-2.2"))).containsExactly("A", "B");
    }
}
