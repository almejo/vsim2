package cl.almejo.vsim.core.bundled.sm83;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One cycle of one instruction: a value for every {@link MicroField}. Immutable; equal rows have equal signals.
 *
 * @param signals the value of each field, all of them present
 */
record MicroRow(Map<MicroField, MicroSignals.Signal> signals) {

    MicroRow {
        signals = Map.copyOf(signals);
    }

    /** The row that says {@code said} and leaves every other field at its first value. */
    static MicroRow of(MicroSignals.Signal... said) {
        Map<MicroField, MicroSignals.Signal> signals = new EnumMap<>(MicroField.class);
        for (MicroField field : MicroField.values()) {
            signals.put(field, field.signals().getFirst());
        }
        return new MicroRow(signals).with(said);
    }

    /** This row with {@code said} changed. */
    MicroRow with(MicroSignals.Signal... said) {
        Map<MicroField, MicroSignals.Signal> changed = new HashMap<>(signals);
        for (MicroSignals.Signal signal : said) {
            changed.put(MicroField.of(signal), signal);
        }
        return new MicroRow(changed);
    }

    MicroSignals.Signal get(MicroField field) {
        return signals.get(field);
    }

    /** The word of the microcode, both halves. */
    long encode() {
        long word = 0;
        for (MicroField field : MicroField.values()) {
            word |= (long) get(field).ordinal() << field.firstBit();
        }
        return word;
    }

    /** The half of the word in the ROM «Compute». */
    long computeHalf() {
        return encode() & (1L << MicroField.HALF_WIDTH) - 1;
    }

    /** The half of the word in the ROM «Store». */
    long storeHalf() {
        return encode() >> MicroField.HALF_WIDTH;
    }

    /** The row whose word has these halves, as the two microcode ROMs give them. */
    static MicroRow decode(long compute, long store) {
        long word = store << MicroField.HALF_WIDTH | compute;
        Map<MicroField, MicroSignals.Signal> signals = new EnumMap<>(MicroField.class);
        for (MicroField field : MicroField.values()) {
            int code = (int) (word >> field.firstBit()) & (1 << field.width()) - 1;
            signals.put(field, field.signals().get(code));
        }
        return new MicroRow(signals);
    }

    /** The texts of the fields that say something, in the order of the word. */
    String text() {
        List<String> texts = new ArrayList<>();
        for (MicroField field : MicroField.values()) {
            if (get(field).ordinal() != 0) {
                texts.add(get(field).text());
            }
        }
        return String.join(" · ", texts);
    }
}
