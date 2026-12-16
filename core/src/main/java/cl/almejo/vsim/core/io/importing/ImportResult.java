package cl.almejo.vsim.core.io.importing;

import cl.almejo.vsim.core.document.CircuitDocument;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * A Logisim project imported by the importer: the main circuit as a document holding a custom component
 * definition for each of the project's other circuits, and every note of the way (sorted by circuit, then kind).
 */
public record ImportResult(CircuitDocument document, List<ImportNote> notes) {

    public ImportResult {
        Objects.requireNonNull(document, "document");
        notes = List.copyOf(notes);
    }

    /**
     * This result with {@code extra} notes added, all in order of kind again (the sort keeps equal kinds as they were).
     */
    public ImportResult withNotes(List<ImportNote> extra) {
        if (extra.isEmpty()) {
            return this;
        }
        List<ImportNote> all = new ArrayList<>(notes);
        all.addAll(extra);
        all.sort(Comparator.comparing(ImportNote::kind));
        return new ImportResult(document, all);
    }
}
