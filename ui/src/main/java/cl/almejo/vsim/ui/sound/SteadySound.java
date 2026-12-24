package cl.almejo.vsim.ui.sound;

import java.util.OptionalDouble;

/**
 * «Sonido continuo» as the sound side sees it: whether it is on, the share of the real speed the simulation holds
 * steady now, and the way to tell the simulation that the sound's reserve runs short. Read and told on the
 * simulation thread.
 */
public interface SteadySound {

    /** Never on: the sound plays at the simulation's speed, as it comes. */
    SteadySound NONE = new SteadySound() {
        @Override
        public boolean on() {
            return false;
        }

        @Override
        public OptionalDouble share() {
            return OptionalDouble.empty();
        }

        @Override
        public void reserveShort() {
            // nothing listens
        }
    };

    /** Whether «Sonido continuo» is on now. */
    boolean on();

    /** The share of real speed held steady now (0.75); empty while it is not found yet. */
    OptionalDouble share();

    /** The sound's reserve is running short: the simulation should go a little slower. */
    void reserveShort();
}
