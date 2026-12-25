package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.computer.gameboy.SharedBytes;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;

import java.lang.reflect.Array;
import java.lang.reflect.RecordComponent;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntFunction;

/**
 * The first place where two values differ, found by walking records, arrays and the Game Boy's memories down to the
 * field: {@code core.state.registers.pc}, {@code video.video.oam[12]}.
 */
record StateDifference(String field, Object loose, Object chip) {

    /** Empty when they are equal (the usual case: nothing is walked then). */
    static Optional<StateDifference> between(String field, Object loose, Object chip) {
        if (Objects.deepEquals(loose, chip)) {
            return Optional.empty();
        }
        if (loose == null || chip == null || loose.getClass() != chip.getClass()) {
            return Optional.of(new StateDifference(field, loose, chip));
        }
        return inside(field, loose, chip).or(() -> Optional.of(new StateDifference(field, loose, chip)));
    }

    private static Optional<StateDifference> inside(String field, Object loose, Object chip) {
        if (loose.getClass().isArray()) {
            int length = Array.getLength(loose);
            return length != Array.getLength(chip)
                    ? Optional.of(new StateDifference(field + ".length", length, Array.getLength(chip)))
                    : firstOf(field, 0, length, index -> Array.get(loose, index), index -> Array.get(chip, index));
        }
        if (loose instanceof SharedBytes.Photo photo && chip instanceof SharedBytes.Photo other) {
            return firstOf(field, 0, photo.size(), photo::get, other::get);
        }
        if (loose instanceof Sm83HighRam ram && chip instanceof Sm83HighRam other) {
            return firstOf(field, Sm83HighRam.FIRST_ADDRESS, Sm83HighRam.INTERRUPT_ENABLE_ADDRESS + 1, ram::at,
                    other::at);
        }
        return loose instanceof Record ? insideRecord(field, loose, chip) : Optional.empty();
    }

    private static Optional<StateDifference> firstOf(String field, int first, int end, IntFunction<Object> loose,
                                                     IntFunction<Object> chip) {
        for (int index = first; index < end; index++) {
            Optional<StateDifference> difference = between(field + "[" + index + "]", loose.apply(index),
                    chip.apply(index));
            if (difference.isPresent()) {
                return difference;
            }
        }
        return Optional.empty();
    }

    private static Optional<StateDifference> insideRecord(String field, Object loose, Object chip) {
        for (RecordComponent component : loose.getClass().getRecordComponents()) {
            Optional<StateDifference> difference = between(field + "." + component.getName(),
                    valueOf(component, loose), valueOf(component, chip));
            if (difference.isPresent()) {
                return difference;
            }
        }
        return Optional.empty();
    }

    private static Object valueOf(RecordComponent component, Object record) {
        try {
            component.getAccessor().setAccessible(true);
            return component.getAccessor().invoke(record);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("cannot read " + component, exception);
        }
    }

    @Override
    public String toString() {
        return field + ": loose parts " + shown(loose) + ", chip " + shown(chip);
    }

    private static String shown(Object value) {
        return value instanceof Integer number ? number + " (hex " + Integer.toHexString(number) + ")"
                : String.valueOf(value);
    }
}
