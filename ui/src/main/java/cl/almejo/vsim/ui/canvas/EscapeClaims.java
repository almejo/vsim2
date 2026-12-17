package cl.almejo.vsim.ui.canvas;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/**
 * Who wants the next Esc and what it does for them: something that goes on or is shown (a search that Esc stops, a
 * pinned card that it closes), before what Esc usually does there. The first one added whose claim holds gets it.
 */
public final class EscapeClaims {

    private final List<Claim> claims = new CopyOnWriteArrayList<>();

    private record Claim(BooleanSupplier holds, Runnable onEscape) {

        private Claim {
            Objects.requireNonNull(holds, "holds");
            Objects.requireNonNull(onEscape, "onEscape");
        }
    }

    /** While {@code holds}, an Esc runs {@code onEscape} and goes no further. The returned runnable removes it. */
    public Runnable add(BooleanSupplier holds, Runnable onEscape) {
        Claim claim = new Claim(holds, onEscape);
        claims.add(claim);
        return () -> claims.remove(claim);
    }

    /** Whether somebody wants the next Esc. */
    public boolean isClaimed() {
        return claims.stream().anyMatch(claim -> claim.holds().getAsBoolean());
    }

    /** Gives an Esc to the first one that wants it; false, and nothing done, when nobody does. */
    public boolean serve() {
        for (Claim claim : claims) {
            if (claim.holds().getAsBoolean()) {
                claim.onEscape().run();
                return true;
            }
        }
        return false;
    }
}
