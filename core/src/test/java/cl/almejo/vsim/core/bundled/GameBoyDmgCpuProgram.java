package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.computer.sm83.Sm83Disassembler;
import cl.almejo.vsim.core.memory.MemoryContents;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The program in the cartridge of «Game Boy con DMG-CPU», our own, written by hand for that example: a wall round the
 * screen, the word VSIM and a face the arrows move two pixels a picture; while A is held its mouth is open, and
 * pressing it sounds a short note. Where the face is lives in the work RAM (C000, C001), so a student can look.
 *
 * <p>The listing is the source: the cartridge's bytes are read from its second column, and the tiles are drawn with
 * characters ({@code .} is colour 0, {@code 1} to {@code 3} the others). The header is ours too: a plain 32 KB ROM
 * with a title, and no logo.
 */
final class GameBoyDmgCpuProgram {

    static final String[] WALL = {
        "33333333",
        "22232222",
        "22232222",
        "33333333",
        "22222223",
        "22222223",
        "33333333",
        "22232222"};
    private static final String[] LETTER_V = {
        "........",
        ".33..33.",
        ".33..33.",
        ".33..33.",
        ".33..33.",
        "..3333..",
        "...33...",
        "........"};
    private static final String[] LETTER_S = {
        "........",
        "..3333..",
        ".33.....",
        "..333...",
        "....33..",
        ".....33.",
        ".3333...",
        "........"};
    private static final String[] LETTER_I = {
        "........",
        ".333333.",
        "...33...",
        "...33...",
        "...33...",
        "...33...",
        ".333333.",
        "........"};
    private static final String[] LETTER_M = {
        "........",
        ".33...33",
        ".333.333",
        ".3333333",
        ".33.3.33",
        ".33...33",
        ".33...33",
        "........"};
    static final List<String[]> WORD = List.of(LETTER_V, LETTER_S, LETTER_I, LETTER_M);
    /** The top left quarter of the face; the program mirrors it for the right one. */
    static final String[] FACE_TOP = {
        ".....333",
        "...33111",
        "..311111",
        ".3111111",
        ".3113111",
        "31113111",
        "31113111",
        "31111111"};
    static final String[] SMILE = {
        "31111111",
        "31311111",
        "31131111",
        ".3113333",
        ".3111111",
        "..311111",
        "...33111",
        ".....333"};
    static final String[] OPEN_MOUTH = {
        "31111111",
        "31113333",
        "31113333",
        ".3113333",
        ".3111333",
        "..311111",
        "...33111",
        ".....333"};
    /** Tiles 1 to 8, as the program copies them to the VRAM from {@link #TILES_ADDRESS}. */
    private static final List<String[]> TILES = List.of(WALL, LETTER_V, LETTER_S, LETTER_I, LETTER_M, FACE_TOP, SMILE,
            OPEN_MOUTH);

    /** The source, one instruction a line: address, bytes, then the assembler words. */
    static final List<String> LISTING = List.of(
            "0150  F3        DI                           ; nothing interrupts: the program waits by looking at LY",
            "0151  31 00 E0  LD SP,E000                   ; the stack grows down from the top of the work RAM",
            "0154  CD 30 02  CALL vblank                  ; the screen is only turned off in the vertical blank",
            "0157  AF        XOR A",
            "0158  E0 40     LDH (FF40),A                 ; LCDC: screen off, the VRAM is free",
            "015A  21 00 80  LD HL,8000                   ; clear the VRAM (8000-9FFF)",
            "015D  AF        clear: XOR A",
            "015E  22        LD (HL+),A",
            "015F  CB 6C     BIT 5,H                      ; H is A0 after 9FFF",
            "0161  28 FA     JR Z,clear",
            "0163  21 00 FE  LD HL,FE00                   ; clear the sprites (OAM)",
            "0166  06 A0     LD B,A0",
            "0168  AF        XOR A",
            "0169  22        oam: LD (HL+),A",
            "016A  05        DEC B",
            "016B  20 FC     JR NZ,oam",
            "016D  21 00 03  LD HL,0300                   ; the tiles, from 0300 to 8010: tile 1 and on",
            "0170  11 10 80  LD DE,8010",
            "0173  06 80     LD B,80",
            "0175  2A        tiles: LD A,(HL+)",
            "0176  12        LD (DE),A",
            "0177  13        INC DE",
            "0178  05        DEC B",
            "0179  20 FA     JR NZ,tiles",
            "017B  21 00 98  LD HL,9800                   ; the wall: top row",
            "017E  CD 3D 02  CALL row",
            "0181  21 20 9A  LD HL,9A20                   ; the wall: bottom row (row 17)",
            "0184  CD 3D 02  CALL row",
            "0187  21 20 98  LD HL,9820                   ; the wall: left and right columns",
            "018A  11 13 00  LD DE,0013",
            "018D  06 10     LD B,10",
            "018F  36 01     sides: LD (HL),01",
            "0191  19        ADD HL,DE                    ; 19 tiles to the right",
            "0192  36 01     LD (HL),01",
            "0194  11 0D 00  LD DE,000D",
            "0197  19        ADD HL,DE                    ; 13 more: the next row's left",
            "0198  11 13 00  LD DE,0013",
            "019B  05        DEC B",
            "019C  20 F1     JR NZ,sides",
            "019E  21 48 98  LD HL,9848                   ; the word VSIM, row 2, column 8",
            "01A1  3E 02     LD A,02                      ; tiles 2 to 5 are V, S, I, M",
            "01A3  22        word: LD (HL+),A",
            "01A4  3C        INC A",
            "01A5  FE 06     CP 06",
            "01A7  20 FA     JR NZ,word",
            "01A9  3E 50     LD A,50                      ; the face starts in the middle: x in C000",
            "01AB  EA 00 C0  LD (C000),A",
            "01AE  3E 58     LD A,58                      ; y in C001",
            "01B0  EA 01 C0  LD (C001),A",
            "01B3  AF        XOR A",
            "01B4  EA 02 C0  LD (C002),A                  ; C002: the buttons held in the frame before",
            "01B7  3E 80     LD A,80                      ; sound on, full volume, every channel on both sides",
            "01B9  E0 26     LDH (FF26),A",
            "01BB  3E 77     LD A,77",
            "01BD  E0 24     LDH (FF24),A",
            "01BF  3E FF     LD A,FF",
            "01C1  E0 25     LDH (FF25),A",
            "01C3  3E E4     LD A,E4                      ; palettes: colour 0 the lightest, 3 the darkest",
            "01C5  E0 47     LDH (FF47),A",
            "01C7  E0 48     LDH (FF48),A",
            "01C9  3E 93     LD A,93                      ; screen, background and sprites on",
            "01CB  E0 40     LDH (FF40),A",
            "01CD  CD 30 02  frame: CALL vblank           ; once per picture",
            "01D0  CD 46 02  CALL draw                    ; the sprites, while the OAM is free",
            "01D3  3E 20     LD A,20                      ; read the arrows (bit 4 = 0)",
            "01D5  E0 00     LDH (FF00),A",
            "01D7  F0 00     LDH A,(FF00)",
            "01D9  2F        CPL                          ; a pressed one is 0 in the register",
            "01DA  47        LD B,A                       ; B: right, left, up, down in bits 0 to 3",
            "01DB  3E 10     LD A,10                      ; read A, B, Select, Start (bit 5 = 0)",
            "01DD  E0 00     LDH (FF00),A",
            "01DF  F0 00     LDH A,(FF00)",
            "01E1  2F        CPL",
            "01E2  E6 0F     AND 0F",
            "01E4  4F        LD C,A",
            "01E5  21 00 C0  LD HL,C000                   ; x, in steps of 2, inside the wall",
            "01E8  7E        LD A,(HL)",
            "01E9  CB 40     BIT 0,B",
            "01EB  28 06     JR Z,noright",
            "01ED  FE 90     CP 90",
            "01EF  28 02     JR Z,noright",
            "01F1  C6 02     ADD A,02",
            "01F3  CB 48     noright: BIT 1,B",
            "01F5  28 06     JR Z,noleft",
            "01F7  FE 10     CP 10",
            "01F9  28 02     JR Z,noleft",
            "01FB  D6 02     SUB 02",
            "01FD  22        noleft: LD (HL+),A",
            "01FE  7E        LD A,(HL)                    ; y",
            "01FF  CB 50     BIT 2,B",
            "0201  28 06     JR Z,noup",
            "0203  FE 18     CP 18",
            "0205  28 02     JR Z,noup",
            "0207  D6 02     SUB 02",
            "0209  CB 58     noup: BIT 3,B",
            "020B  28 06     JR Z,nodown",
            "020D  FE 88     CP 88",
            "020F  28 02     JR Z,nodown",
            "0211  C6 02     ADD A,02",
            "0213  22        nodown: LD (HL+),A",
            "0214  46        LD B,(HL)                    ; the buttons of the frame before",
            "0215  71        LD (HL),C",
            "0216  CB 41     BIT 0,C                      ; A held now...",
            "0218  28 B3     JR Z,frame",
            "021A  CB 40     BIT 0,B                      ; ...and not before: a short note",
            "021C  20 AF     JR NZ,frame",
            "021E  3E 80     LD A,80                      ; channel 2: half square wave",
            "0220  E0 16     LDH (FF16),A",
            "0222  3E F1     LD A,F1                      ; loud, fading out fast",
            "0224  E0 17     LDH (FF17),A",
            "0226  3E 83     LD A,83                      ; 1048 Hz",
            "0228  E0 18     LDH (FF18),A",
            "022A  3E 87     LD A,87                      ; start the note",
            "022C  E0 19     LDH (FF19),A",
            "022E  18 9D     JR frame",
            "0230  F0 44     vblank: LDH A,(FF44)         ; LY: wait for line 144 to go by...",
            "0232  FE 90     CP 90",
            "0234  28 FA     JR Z,vblank",
            "0236  F0 44     vwait: LDH A,(FF44)          ; ...and for the next one",
            "0238  FE 90     CP 90",
            "023A  20 FA     JR NZ,vwait",
            "023C  C9        RET",
            "023D  06 14     row: LD B,14                 ; 20 wall tiles from HL",
            "023F  36 01     rowloop: LD (HL),01",
            "0241  23        INC HL",
            "0242  05        DEC B",
            "0243  20 FA     JR NZ,rowloop",
            "0245  C9        RET",
            "0246  21 00 FE  draw: LD HL,FE00             ; four sprites: y, x, tile, attributes",
            "0249  0E 07     LD C,07                      ; the mouth: closed...",
            "024B  FA 02 C0  LD A,(C002)",
            "024E  CB 47     BIT 0,A",
            "0250  28 01     JR Z,closed",
            "0252  0C        INC C                        ; ...or open while A is held",
            "0253  FA 01 C0  closed: LD A,(C001)",
            "0256  57        LD D,A                       ; D: y",
            "0257  FA 00 C0  LD A,(C000)",
            "025A  5F        LD E,A                       ; E: x",
            "025B  72        LD (HL),D                    ; top left",
            "025C  23        INC HL",
            "025D  73        LD (HL),E",
            "025E  23        INC HL",
            "025F  36 06     LD (HL),06",
            "0261  23        INC HL",
            "0262  36 00     LD (HL),00",
            "0264  23        INC HL",
            "0265  72        LD (HL),D                    ; top right: the same tile mirrored",
            "0266  23        INC HL",
            "0267  7B        LD A,E",
            "0268  C6 08     ADD A,08",
            "026A  22        LD (HL+),A",
            "026B  36 06     LD (HL),06",
            "026D  23        INC HL",
            "026E  36 20     LD (HL),20",
            "0270  23        INC HL",
            "0271  7A        LD A,D",
            "0272  C6 08     ADD A,08",
            "0274  57        LD D,A",
            "0275  72        LD (HL),D                    ; bottom left",
            "0276  23        INC HL",
            "0277  73        LD (HL),E",
            "0278  23        INC HL",
            "0279  71        LD (HL),C",
            "027A  23        INC HL",
            "027B  36 00     LD (HL),00",
            "027D  23        INC HL",
            "027E  72        LD (HL),D                    ; bottom right",
            "027F  23        INC HL",
            "0280  7B        LD A,E",
            "0281  C6 08     ADD A,08",
            "0283  22        LD (HL+),A",
            "0284  71        LD (HL),C",
            "0285  23        INC HL",
            "0286  36 20     LD (HL),20",
            "0288  C9        RET");

    private static final int ENTRY = 0x100;
    private static final int TITLE = 0x134;
    private static final int HEADER_CHECKSUM = 0x14D;
    private static final int TILES_ADDRESS = 0x300;
    private static final int LAST_ADDRESS = 0x7FFF;
    private static final int TILE_SIDE = 8;
    private static final String NAME = "VSIM DMG";
    /** NOP and JP 0150: past the header. */
    private static final int[] START = {0x00, 0xC3, 0x50, 0x01};
    private static final Pattern LINE = Pattern.compile(
            "([0-9A-F]{4}) {2}((?:[0-9A-F]{2} )+) *(?:[a-z]+: )?([^;]+?) *(?:;.*)?");
    private static final Pattern LABEL_OPERAND = Pattern.compile("[a-z]+$");

    private GameBoyDmgCpuProgram() {
    }

    /** One instruction of the listing. */
    private record Instruction(int address, int[] bytes, String words) {
    }

    private static Instruction read(String line) {
        var matcher = LINE.matcher(line);
        if (!matcher.matches()) {
            throw new IllegalStateException("not a listing line: " + line);
        }
        int[] bytes = java.util.Arrays.stream(matcher.group(2).trim().split(" "))
                .mapToInt(digits -> Integer.parseInt(digits, 16)).toArray();
        return new Instruction(Integer.parseInt(matcher.group(1), 16), bytes, matcher.group(3));
    }

    /** The cartridge's image: the start, the header, the program, the tiles and a last byte. */
    static MemoryContents image() {
        int[] image = new int[LAST_ADDRESS + 1];
        System.arraycopy(START, 0, image, ENTRY, START.length);
        for (int index = 0; index < NAME.length(); index++) {
            image[TITLE + index] = NAME.charAt(index);
        }
        image[HEADER_CHECKSUM] = headerChecksum(image);
        for (String line : LISTING) {
            Instruction instruction = read(line);
            System.arraycopy(instruction.bytes(), 0, image, instruction.address(), instruction.bytes().length);
        }
        int address = TILES_ADDRESS;
        for (String[] tile : TILES) {
            for (String row : tile) {
                image[address++] = plane(row, 0);
                image[address++] = plane(row, 1);
            }
        }
        // A memory keeps no trailing zeros: without this byte the image would be shorter than its header says.
        image[LAST_ADDRESS] = 0xFF;
        MemoryContents contents = MemoryContents.empty();
        for (int index = 0; index < image.length; index++) {
            if (image[index] != 0) {
                contents = contents.with(index, image[index]);
            }
        }
        return contents;
    }

    private static int headerChecksum(int[] image) {
        int checksum = 0;
        for (int address = TITLE; address < HEADER_CHECKSUM; address++) {
            checksum = checksum - image[address] - 1;
        }
        return checksum & 0xFF;
    }

    /** One of the two bit planes of a row of a tile, its leftmost pixel in bit 7. */
    private static int plane(String row, int plane) {
        int bits = 0;
        for (int column = 0; column < TILE_SIDE; column++) {
            char pixel = row.charAt(column);
            int colour = pixel == '.' ? 0 : pixel - '0';
            bits = bits << 1 | colour >> plane & 1;
        }
        return bits;
    }

    /** Each line's words are what the disassembler reads in its bytes (a jump to a label up to the label). */
    static void assertListingMatches() {
        MemoryContents contents = image();
        int next = read(LISTING.getFirst()).address();
        for (String line : LISTING) {
            Instruction instruction = read(line);
            assertThat(instruction.address()).as(line).isEqualTo(next);
            next += instruction.bytes().length;
            int opcode = (int) contents.word(instruction.address());
            boolean prefixed = opcode == 0xCB;
            String name = Sm83Disassembler.name(prefixed ? (int) contents.word(instruction.address() + 1) : opcode,
                    prefixed, (int) contents.word(instruction.address() + 1),
                    (int) contents.word(instruction.address() + 2));
            var label = LABEL_OPERAND.matcher(instruction.words());
            if (label.find()) {
                assertThat(name).as(line).startsWith(instruction.words().substring(0, label.start()));
            } else {
                assertThat(name).as(line).isEqualTo(instruction.words());
            }
        }
    }
}
