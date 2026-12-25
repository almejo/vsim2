package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Arrays;

/**
 * The four blocks of the «DMG-CPU», in the order of the rows; {@link #value()} is what the open row parameter holds
 * and what Propiedades knows their tabs by.
 */
enum DmgCpuBlock {
    CORE(DmgCpuTypes.BLOCK_CORE),
    VIDEO(DmgCpuTypes.BLOCK_VIDEO),
    SOUND(DmgCpuTypes.BLOCK_SOUND),
    SYSTEM(DmgCpuTypes.BLOCK_SYSTEM);

    private final String value;

    DmgCpuBlock(String value) {
        this.value = value;
    }

    String value() {
        return value;
    }

    static DmgCpuBlock of(Object parameterValue) {
        return Arrays.stream(values()).filter(block -> block.value.equals(parameterValue)).findFirst().orElse(CORE);
    }

    /** The block's name: «Núcleo», «Video», «Sonido» or «Sistema». */
    String title() {
        return Messages.choiceName(DmgCpuTypes.OPEN_BLOCK, value);
    }
}
