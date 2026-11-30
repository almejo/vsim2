package cl.almejo.vsim.ui.whatsnew;

/**
 * Which page of «Primeros pasos» shows, as a number from 1, and where it may go: one page at a time, never past the
 * first or the last; «Siguiente ›» goes on and, on the last page («Empezar»), closes. When the tutorial comes by itself
 * it starts on the welcome (page {@link #WELCOME}, before page 1), which no page change leaves: only {@link #start()}
 * does. No Swing: the panel shows it.
 */
final class TutorialPager {

    /** The number of the welcome, before the first page. */
    static final int WELCOME = 0;

    private final int count;
    private int page = 1;

    /** A pager over {@code count} pages (at least one), on the first. */
    TutorialPager(int count) {
        if (count < 1) {
            throw new IllegalArgumentException("a tutorial has at least one page, not " + count);
        }
        this.count = count;
    }

    /** A pager over {@code count} pages that starts on the welcome. */
    static TutorialPager withWelcome(int count) {
        TutorialPager pager = new TutorialPager(count);
        pager.page = WELCOME;
        return pager;
    }

    /** Whether the welcome is shown now. */
    boolean onWelcome() {
        return page == WELCOME;
    }

    /** «Empezar» on the welcome: goes to the first page (nothing when it is not on the welcome). */
    void start() {
        if (onWelcome()) {
            page = 1;
        }
    }

    /** The page shown, from 1 ({@link #WELCOME} on the welcome). */
    int page() {
        return page;
    }

    /** Goes to {@code requested} (from 1); false, and nothing changes, when there is no such page. */
    boolean show(int requested) {
        if (onWelcome() || requested < 1 || requested > count) {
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
