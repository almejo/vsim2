package cl.almejo.vsim.core.component;

import java.util.Objects;

/**
 * The second level of the palette: a group inside a {@link ComponentCategory} («Computadoras ▸ Game Boy»,
 * «Computadoras ▸ 6502»). A type belongs to at most one ({@link ComponentType#subcategory()}); the types of a category
 * that have none are listed directly under it, before its subcategories.
 */
public enum ComponentSubcategory {
    /** «Game Boy»: the parts of the Game Boy's chip, the core today, its video and system parts later. */
    GAME_BOY(ComponentCategory.COMPUTERS),
    /** «6502»: the CPU 6502. */
    CPU_6502(ComponentCategory.COMPUTERS),
    /** «RISC-V»: the processor today; its timer and serial port later. */
    RISC_V(ComponentCategory.COMPUTERS);

    private final ComponentCategory category;

    ComponentSubcategory(ComponentCategory category) {
        this.category = Objects.requireNonNull(category, "category");
    }

    /** The category this group is inside. */
    public ComponentCategory category() {
        return category;
    }
}
