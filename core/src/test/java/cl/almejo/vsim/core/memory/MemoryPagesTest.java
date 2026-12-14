package cl.almejo.vsim.core.memory;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link MemoryPages}, the photos of a memory's words for «volver atrás»: shared pages, identity diffs and the
 * editor's {@link MutableMemoryContents#snapshot()} still working beside them.
 */
class MemoryPagesTest {

    private static final long SECOND_PAGE = MemoryPages.WORDS_PER_PAGE;
    private static final long FIFTH_PAGE = 4L * MemoryPages.WORDS_PER_PAGE;

    private static MutableMemoryContents contentsWithThreePages() {
        return new MutableMemoryContents(MemoryContents.empty().with(1, 7).with(SECOND_PAGE + 2, 8)
                .with(FIFTH_PAGE, 9));
    }

    @Test
    void aPhotoWithNothingWrittenSinceTheLastOneIsTheSameObject() {
        MutableMemoryContents contents = contentsWithThreePages();

        MemoryPages first = contents.frozenPages();
        contents.word(1);
        contents.set(1, 7);

        assertThat(contents.frozenPages()).isSameAs(first);
    }

    @Test
    void writingAfterAPhotoCopiesThePageAndLeavesThePhotoAsItWas() {
        MutableMemoryContents contents = contentsWithThreePages();
        MemoryPages photo = contents.frozenPages();

        contents.set(2, 5);

        assertThat(photo.word(2)).isZero();
        assertThat(contents.word(2)).isEqualTo(5);
        assertThat(contents.frozenPages().word(2)).isEqualTo(5);
    }

    @Test
    void pagesDifferentFromListsTheWrittenAddedAndRemovedPages() {
        MutableMemoryContents contents = contentsWithThreePages();
        MemoryPages older = contents.frozenPages();

        contents.set(3, 1);
        contents.set(4, 2);
        contents.set(SECOND_PAGE + 2, 0);
        contents.set(2 * SECOND_PAGE, 6);
        MemoryPages newer = contents.frozenPages();

        assertThat(older.pagesDifferentFrom(newer)).containsExactly(0L, 1L, 2L);
        assertThat(newer.pagesDifferentFrom(older)).containsExactly(0L, 1L, 2L);
        assertThat(newer.pagesDifferentFrom(newer)).isEmpty();
    }

    @Test
    void theEditorsSnapshotBetweenTwoPhotosKeepsThemSharingEveryPage() {
        MutableMemoryContents contents = contentsWithThreePages();
        MemoryPages first = contents.frozenPages();

        MemoryContents shown = contents.snapshot();
        MemoryPages second = contents.frozenPages();

        assertThat(shown.word(FIFTH_PAGE)).isEqualTo(9);
        assertThat(first.pagesDifferentFrom(second)).isEmpty();
    }

    @Test
    void contentsRebuiltFromAPhotoShareItsPages() {
        MemoryPages photo = contentsWithThreePages().frozenPages();

        MutableMemoryContents restored = new MutableMemoryContents(photo);

        assertThat(restored.frozenPages()).isSameAs(photo);
        assertThat(restored.word(SECOND_PAGE + 2)).isEqualTo(8);
        restored.set(SECOND_PAGE + 2, 3);
        assertThat(photo.word(SECOND_PAGE + 2)).as("the photo is never written").isEqualTo(8);
    }

    @Test
    void twoPhotosWithTheSameWordsAreEqualEvenWithoutSharing() {
        MemoryPages first = contentsWithThreePages().frozenPages();
        MemoryPages second = contentsWithThreePages().frozenPages();

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
        assertThat(first.pagesDifferentFrom(second)).isEmpty();
    }

    @Test
    void theBytesNotSharedAreOnlyThePagesThatDiffer() {
        MemoryPages initial = MemoryPages.of(MemoryContents.empty().with(1, 7).with(FIFTH_PAGE, 9));
        MutableMemoryContents contents = new MutableMemoryContents(initial);

        contents.set(SECOND_PAGE, 1);

        assertThat(contents.frozenPages().estimatedBytesNotSharedWith(initial)).as("one page")
                .isGreaterThanOrEqualTo(MemoryPages.PAGE_BYTES).isLessThan(2 * MemoryPages.PAGE_BYTES);
        assertThat(initial.estimatedBytesNotSharedWith(initial)).isZero();
    }
}
