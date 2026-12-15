package cl.almejo.vsim.core.memory;

/** Words read one by one from sparse pages: those being written ({@link MutableMemoryContents}) or a photo's. */
public interface SparseWords {

    /** The word at {@code address}; 0 for one never set. */
    long word(long address);

    /** Whether the page holding {@code address} has a non-zero word, so a reader can skip a page of zeros at once. */
    boolean pageHolds(long address);
}
