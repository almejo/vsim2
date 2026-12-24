package cl.almejo.vsim.core.component.standard;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ByteLanesTest {

    @Test
    void laneZeroIsTheLowestByteAndTheLastOneReachesTheSignBit() {
        assertThat(ByteLanes.maskOf(0)).isEqualTo(0xFFL);
        assertThat(ByteLanes.maskOf(2)).isEqualTo(0xFF0000L);
        assertThat(ByteLanes.maskOf(7)).isEqualTo(0xFF00_0000_0000_0000L);
    }

    @Test
    void oneBitTouchesOnlyItsByte() {
        assertThat(ByteLanes.touches(0x100L, 1)).isTrue();
        assertThat(ByteLanes.touches(0x100L, 0)).isFalse();
        assertThat(ByteLanes.touches(Long.MIN_VALUE, 7)).isTrue();
    }
}
