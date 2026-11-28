package cl.almejo.vsim.ui.whatsnew;

/**
 * Which page of «Primeros pasos» shows, as a number from 1, and where it may go: one page at a time, never past the
 * first or the last; «Siguiente ›» goes on and, on the last page («Empezar»), closes. No Swing: the panel shows it.
 */
final class TutorialPager {

    private final int count;
    private int page = 1;

    /** A pager over {@code count} pages (at least one), on the first. */
    TutorialPager(int count) {
        if (count < 1) {
            throw new IllegalArgumentException("a tutorial has at least one page, not " + count);
        }
        this.count = count;
    }

    /** The page shown, from 1. */
    int page() {
        return page;
    }

    /** Goes to {@code requested} (from 1); false, and nothing changes, when there is no such page. */
    boolean show(int requested) {
        if (requested < 1 || requested > count) {
            return false;
        }
        page = requested;
        return true;
    }

    /** The next page; false on the last one. */
    boolean next() {
        return show(page + 1);
    }

    /** The page before; false on the first one. */
    boolean previous() {
        return show(page - 1);
    }

    /** Whether «‹ Anterior» has somewhere to go. */
    boolean canGoBack() {
        return page > 1;
    }

    boolean isLast() {
        return page == count;
    }

    /** Whether the primary button closes the tutorial now («Empezar» on the last page) instead of going on. */
    boolean primaryCloses() {
        return isLast();
    }
}
