package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Arrays;

/**
 * The four blocks of the «DMG-CPU», in the order of the rows; {@link #value()} is what the open row parameter holds
 * and what Propiedades knows their tabs by.
 */
enum DmgCpuBlock {
    CORE(DmgCpuTypes.BLOCK_CORE, "choice.open-block.core"),
    VIDEO(DmgCpuTypes.BLOCK_VIDEO, "choice.open-block.video"),
    SOUND(DmgCpuTypes.BLOCK_SOUND, "choice.open-block.sound"),
    SYSTEM(DmgCpuTypes.BLOCK_SYSTEM, "choice.open-block.system");

    private final String value;
    private final String titleKey;

    DmgCpuBlock(String value, String titleKey) {
        this.value = value;
        this.titleKey = titleKey;
    }

    String value() {
        return value;
    }

    static DmgCpuBlock of(Object parameterValue) {
        return Arrays.stream(values()).filter(block -> block.value.equals(parameterValue)).findFirst().orElse(CORE);
    }

    /** The block's name: «Núcleo», «Video», «Sonido» or «Sistema». */
    String title() {
        return Messages.text(titleKey);
    }
}
