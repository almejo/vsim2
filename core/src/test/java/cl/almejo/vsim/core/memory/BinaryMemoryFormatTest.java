package cl.almejo.vsim.core.memory;

import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BinaryMemoryFormatTest {

    private static final int ROM_32K = 32768;

    private final BinaryMemoryFormat format = new BinaryMemoryFormat();

    private static byte[] randomBytes(int count) {
        byte[] bytes = new byte[count];
        new Random(42).nextBytes(bytes);
        return bytes;
    }

    @Test
    void aFileOf32768BytesFillsA32KRomExactly() throws MemoryFileProblem {
        byte[] bytes = randomBytes(ROM_32K);
        MemoryFile file = format.read(bytes);
        assertThat(file.header().isEmpty()).isTrue();
        for (int address = 0; address < ROM_32K; address++) {
            assertThat(file.contents().word(address)).isEqualTo(bytes[address] & 0xFF);
        }
        assertThat(file.contents().word(ROM_32K)).isZero();
        BinaryMemoryFormat.checkFits(bytes.length, ROM_32K, 8);
    }

    @Test
    void wordsThatAreNotWholeBytesAreRefusedWithAMessage() {
        assertThatThrownBy(() -> BinaryMemoryFormat.checkFits(10, 256, 12))
                .isInstanceOfSatisfying(MemoryFileProblem.class, problem -> {
                    assertThat(problem.messageKey()).isEqualTo("memory.file.binaryWidth");
                    assertThat(problem.arguments()).containsExactly(12);
                });
    }

    @Test
    void aFileLargerThanTheMemoryIsAProblemNotACut() {
        assertThatThrownBy(() -> BinaryMemoryFormat.checkFits(257, 256, 8))
                .isInstanceOfSatisfying(MemoryFileProblem.class, problem -> {
                    assertThat(problem.messageKey()).isEqualTo("memory.file.binaryTooLarge");
                    assertThat(problem.arguments()).containsExactly(257, 256L, 8);
                });
    }

    @Test
    void aMemoryOfWiderWordsHoldsMoreBytes() throws MemoryFileProblem {
        BinaryMemoryFormat.checkFits(1024, 256, 32);

        assertThatThrownBy(() -> BinaryMemoryFormat.checkFits(1025, 256, 32)).isInstanceOf(MemoryFileProblem.class);
    }

    @Test
    void theBytesAreGroupedInWordsInTheOrderAskedFor() throws MemoryFileProblem {
        byte[] bytes = {0x11, 0x22, 0x33, (byte) 0x84, 0x55, 0x66};
        MemoryContents read = format.read(bytes).contents();

        MemoryContents little = BinaryMemoryFormat.inWords(read, bytes.length, 32, ByteOrder.LITTLE_ENDIAN);
        assertThat(little.word(0)).isEqualTo(0x84332211L);
        assertThat(little.word(1)).isEqualTo(0x6655L);
        MemoryContents big = BinaryMemoryFormat.inWords(read, bytes.length, 32, ByteOrder.BIG_ENDIAN);
        assertThat(big.word(0)).isEqualTo(0x11223384L);
        assertThat(big.word(1)).isEqualTo(0x55660000L);
        assertThat(BinaryMemoryFormat.inWords(read, bytes.length, 16, ByteOrder.LITTLE_ENDIAN).word(1))
                .isEqualTo(0x8433L);
        assertThat(BinaryMemoryFormat.inWords(read, bytes.length, 8, ByteOrder.BIG_ENDIAN)).isEqualTo(read);
    }

    @Test
    void itIsKnownByItsExtensionsAndCannotWrite() {
        assertThat(format.id()).isEqualTo("binary");
        assertThat(format.binary()).isTrue();
        assertThat(format.canWrite()).isFalse();
        assertThat(format.extensions()).containsExactly(".gb", ".bin", ".rom");
    }

    @Test
    void detectionByExtensionAndByContent() {
        byte[] hexText = "00\n3A\n".getBytes(StandardCharsets.UTF_8);
        byte[] vsimText = "# vsim: rom\n3A\n".getBytes(StandardCharsets.UTF_8);
        byte[] anything = "hola".getBytes(StandardCharsets.UTF_8);
        assertThat(MemoryFormats.forBytes("game.gb", anything, MemoryFileEncoding.AUTO).id()).isEqualTo("binary");
        assertThat(MemoryFormats.forBytes("rom.BIN", anything, MemoryFileEncoding.AUTO).id()).isEqualTo("binary");
        assertThat(MemoryFormats.forBytes("notes.txt", vsimText, MemoryFileEncoding.AUTO).id()).isEqualTo("vsim");
        assertThat(MemoryFormats.forBytes("notes.txt", hexText, MemoryFileEncoding.AUTO).id()).isEqualTo("vsim");
        assertThat(MemoryFormats.forBytes("x.hex", hexText, MemoryFileEncoding.AUTO).id()).isEqualTo("vsim");
        // a text file with a VSim header or Logisim signature stays text even with a binary extension
        assertThat(MemoryFormats.forBytes("x.rom", vsimText, MemoryFileEncoding.AUTO).id()).isEqualTo("vsim");
        assertThat(MemoryFormats.forBytes("x.bin", "v2.0 raw\n1 2\n".getBytes(StandardCharsets.UTF_8),
                MemoryFileEncoding.AUTO).id()).isEqualTo("logisim");
        assertThat(MemoryFormats.forBytes("random", randomBytes(300), MemoryFileEncoding.AUTO).id())
                .isEqualTo("binary");
        assertThat(MemoryFormats.forBytes("nul.txt", new byte[]{'1', 0, '2'}, MemoryFileEncoding.AUTO).id())
                .isEqualTo("binary");
    }

    @Test
    void theUserCanForceTheGroup() {
        byte[] hexText = "00\n3A\n".getBytes(StandardCharsets.UTF_8);
        assertThat(MemoryFormats.forBytes("x.txt", hexText, MemoryFileEncoding.BINARY).id()).isEqualTo("binary");
        assertThat(MemoryFormats.forBytes("x.gb", hexText, MemoryFileEncoding.TEXT).id()).isEqualTo("vsim");
    }

    @Test
    void textFormatsReadBytesAsUtf8AndRefuseOtherBytes() throws MemoryFileProblem {
        assertThat(new VsimMemoryFormat().read("3A\n".getBytes(StandardCharsets.UTF_8)).contents().word(0))
                .isEqualTo(0x3A);
        assertThatThrownBy(() -> new VsimMemoryFormat().read(new byte[]{(byte) 0xFF, (byte) 0xFE, 0}))
                .isInstanceOfSatisfying(MemoryFileProblem.class,
                        problem -> assertThat(problem.messageKey()).isEqualTo("memory.file.notText"));
    }
}
