package cl.almejo.vsim.core.io.verilog;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The names of the states of a {@code $fsm} cell, from what the user wrote. In this order:
 * <ol>
 *     <li>the cell's {@code enum_value_<code bits>} attributes ({@code enum_value_10 = "\S2"}), which
 *     {@code read_verilog -sv} writes for a register of a SystemVerilog {@code typedef enum} type;</li>
 *     <li>a light scan of the sources (slang's JSON has no such attributes): the {@code enum} of the register's type
 *     ({@code typedef enum logic [1:0] {A, B = 2'b10, C} t; t state;}, also inside a {@code package}; a member
 *     without a value counts up from the previous one), else the only {@code enum} whose values name every code;</li>
 *     <li>{@code localparam} / {@code parameter} constants whose value is a state code: first those whose width
 *     (sized literal or declared range) is the state's width, then any;</li>
 *     <li>otherwise {@code S0}, {@code S1}… in code order.</li>
 * </ol>
 * A source of names counts only when it gives every code exactly one name and no name twice: a value two constants
 * share, or a code none has, sends the search on. The register is the cell's {@code NAME} without Yosys's
 * {@code \} and hierarchy prefix. The scan reads declarations with regular expressions after removing comments; it
 * is not a Verilog parser (a macro or a generated name is not seen).
 */
public final class StateNames {

    private static final String ENUM_ATTRIBUTE_PREFIX = "enum_value_";
    private static final String NUMBERED_PREFIX = "S";

    private static final Pattern COMMENTS = Pattern.compile("//[^\\n]*|/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_]\\w*");
    /** {@code [typedef] enum <base type> { <members> } <declarators>;} */
    private static final Pattern ENUM = Pattern.compile(
            "(typedef\\s+)?\\benum\\b[^{;]*\\{([^}]*)}\\s*([^;]*);");
    private static final Pattern ENUM_MEMBER = Pattern.compile("\\s*([A-Za-z_]\\w*)\\s*(?:=\\s*([^,]+))?\\s*");
    private static final Pattern CONSTANTS = Pattern.compile("\\b(?:localparam|parameter)\\b([^;]*)");
    private static final Pattern DECLARED_RANGE = Pattern.compile("^[^=\\[]*\\[\\s*(\\d+)\\s*:\\s*(\\d+)\\s*]");
    private static final Pattern ASSIGNMENT = Pattern.compile(
            "([A-Za-z_]\\w*)\\s*=\\s*([0-9]*\\s*'\\s*[sS]?[bBoOdDhH]\\s*[0-9a-fA-F_]+|[0-9][0-9_]*)\\s*(?=[,)]|$)");
    private static final Pattern SIZED_LITERAL = Pattern.compile(
            "([0-9]*)\\s*'\\s*[sS]?([bBoOdDhH])\\s*([0-9a-fA-F_]+)");

    /** A named constant of the source: its value and width ({@code -1}: no width written). */
    private record Constant(String name, long value, int width) {
    }

    /** An {@code enum} of the source: its type name (none for an anonymous one), members and declared variables. */
    private record EnumType(Optional<String> typeName, List<Constant> members, Set<String> variables) {
    }

    private StateNames() {
    }

    /**
     * The name of each state, in the order of {@code codes} (the codes of the cell's {@code STATE_TABLE}, each
     * {@code width} bits): {@link #find found} in what the user wrote, else {@code S0}, {@code S1}… numbered in code
     * order.
     */
    public static List<String> names(YosysCell fsm, List<String> sourceTexts, int width, List<Long> codes) {
        return find(fsm, sourceTexts, width, codes).orElseGet(() -> numbered(codes));
    }

    /** The names the user gave the states (see the class comment), in the order of {@code codes}; empty when none. */
    public static Optional<List<String>> find(YosysCell fsm, List<String> sourceTexts, int width, List<Long> codes) {
        Objects.requireNonNull(fsm, "fsm");
        Optional<List<String>> fromAttributes = fromAttributes(fsm, width, codes);
        if (fromAttributes.isPresent()) {
            return fromAttributes;
        }
        String source = COMMENTS.matcher(String.join("\n", sourceTexts)).replaceAll(" ");
        Optional<List<String>> fromEnums = fromEnums(enums(source), registerName(fsm), codes);
        if (fromEnums.isPresent()) {
            return fromEnums;
        }
        List<Constant> constants = constants(source);
        List<Constant> ofTheStateWidth = constants.stream().filter(constant -> constant.width() == width).toList();
        Optional<List<String>> sized = uniqueNames(ofTheStateWidth, codes);
        return sized.isPresent() ? sized : uniqueNames(constants, codes);
    }

    /** {@code S0}, {@code S1}… by each code's rank among {@code codes}: the names when none is {@link #find found}. */
    static List<String> numbered(List<Long> codes) {
        List<Long> sorted = codes.stream().sorted().toList();
        return codes.stream().map(code -> NUMBERED_PREFIX + sorted.indexOf(code)).toList();
    }

    private static Optional<List<String>> fromAttributes(YosysCell fsm, int width, List<Long> codes) {
        List<Constant> members = new ArrayList<>();
        for (long code : codes) {
            String name = fsm.attributes().get(ENUM_ATTRIBUTE_PREFIX + binary(code, width));
            if (name == null) {
                return Optional.empty();
            }
            members.add(new Constant(withoutEscape(name), code, width));
        }
        return uniqueNames(members, codes);
    }

    private static Optional<List<String>> fromEnums(List<EnumType> enums, String register, List<Long> codes) {
        for (EnumType type : enums) {
            if (type.variables().contains(register)) {
                Optional<List<String>> names = uniqueNames(type.members(), codes);
                if (names.isPresent()) {
                    return names;
                }
            }
        }
        List<List<String>> candidates = new ArrayList<>();
        for (EnumType type : enums) {
            uniqueNames(type.members(), codes).ifPresent(candidates::add);
        }
        return candidates.size() == 1 ? Optional.of(candidates.getFirst()) : Optional.empty();
    }

    /** The one name of each code among {@code constants}; empty when a code has none or several, or names repeat. */
    private static Optional<List<String>> uniqueNames(List<Constant> constants, List<Long> codes) {
        List<String> names = new ArrayList<>();
        for (long code : codes) {
            List<String> matching = constants.stream().filter(constant -> constant.value() == code)
                    .map(Constant::name).distinct().toList();
            if (matching.size() != 1) {
                return Optional.empty();
            }
            names.add(matching.getFirst());
        }
        return new HashSet<>(names).size() == names.size() ? Optional.of(List.copyOf(names)) : Optional.empty();
    }

    /** Every {@code enum} of {@code source} with the variables declared of its type (or with it, when anonymous). */
    private static List<EnumType> enums(String source) {
        List<EnumType> enums = new ArrayList<>();
        Matcher matcher = ENUM.matcher(source);
        while (matcher.find()) {
            Optional<List<Constant>> members = members(matcher.group(2));
            if (members.isEmpty()) {
                continue;
            }
            boolean typedef = matcher.group(1) != null;
            Optional<String> typeName = typedef ? firstIdentifier(matcher.group(3)) : Optional.empty();
            Set<String> variables = typeName.map(name -> variablesOfType(source, name))
                    .orElseGet(() -> declarators(matcher.group(3)));
            enums.add(new EnumType(typeName, members.get(), variables));
        }
        return enums;
    }

    /** The members of an enum body: {@code A, B = 2'b10, C} is A = 0, B = 2, C = 3; empty when a value is unread. */
    private static Optional<List<Constant>> members(String body) {
        List<Constant> members = new ArrayList<>();
        long next = 0;
        for (String member : body.split(",")) {
            Matcher matcher = ENUM_MEMBER.matcher(member);
            if (!matcher.matches()) {
                return Optional.empty();
            }
            if (matcher.group(2) != null) {
                OptionalLong value = literal(matcher.group(2).strip()).stream().mapToLong(Constant::value)
                        .findFirst();
                if (value.isEmpty()) {
                    return Optional.empty();
                }
                next = value.getAsLong();
            }
            members.add(new Constant(matcher.group(1), next, -1));
            next++;
        }
        return Optional.of(members);
    }

    /** The variables of {@code source} declared with the type {@code typeName}: {@code t a, b;} gives a and b. */
    private static Set<String> variablesOfType(String source, String typeName) {
        Set<String> variables = new HashSet<>();
        Matcher matcher = Pattern.compile("\\b" + Pattern.quote(typeName) + "\\b\\s+([^;]*);").matcher(source);
        while (matcher.find()) {
            variables.addAll(declarators(matcher.group(1)));
        }
        return variables;
    }

    /** The names of a declarator list: {@code a, b = S0, c [3]} gives a, b and c. */
    private static Set<String> declarators(String list) {
        Set<String> names = new HashSet<>();
        for (String declarator : list.split(",")) {
            firstIdentifier(declarator).ifPresent(names::add);
        }
        return names;
    }

    private static Optional<String> firstIdentifier(String text) {
        Matcher matcher = IDENTIFIER.matcher(text);
        return matcher.find() ? Optional.of(matcher.group()) : Optional.empty();
    }

    /** Every {@code localparam} / {@code parameter} constant of {@code source} with a number for a value. */
    private static List<Constant> constants(String source) {
        List<Constant> constants = new ArrayList<>();
        Matcher declaration = CONSTANTS.matcher(source);
        while (declaration.find()) {
            String text = declaration.group(1);
            Matcher range = DECLARED_RANGE.matcher(text);
            int declaredWidth = range.find()
                    ? Math.abs(Integer.parseInt(range.group(1)) - Integer.parseInt(range.group(2))) + 1 : -1;
            Matcher assignment = ASSIGNMENT.matcher(text);
            while (assignment.find()) {
                String name = assignment.group(1);
                literal(assignment.group(2)).ifPresent(value -> constants.add(new Constant(name, value.value(),
                        value.width() >= 0 ? value.width() : declaredWidth)));
            }
        }
        return constants;
    }

    /** A Verilog number ({@code 2'd1}, {@code 'b10}, {@code 3}) as a nameless constant; empty when not a number. */
    private static Optional<Constant> literal(String text) {
        Matcher sized = SIZED_LITERAL.matcher(text);
        if (sized.matches()) {
            int radix = switch (Character.toLowerCase(sized.group(2).charAt(0))) {
                case 'b' -> 2;
                case 'o' -> 8;
                case 'h' -> 16;
                default -> 10;
            };
            int width = sized.group(1).isEmpty() ? -1 : Integer.parseInt(sized.group(1));
            return parsed(sized.group(3), radix, width);
        }
        return text.matches("[0-9][0-9_]*") ? parsed(text, 10, -1) : Optional.empty();
    }

    private static Optional<Constant> parsed(String digits, int radix, int width) {
        try {
            return Optional.of(new Constant("", Long.parseLong(digits.replace("_", ""), radix), width));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    /** The register the cell is about: {@code \state}, or {@code \control.state} after flatten, is {@code state}. */
    static String registerName(YosysCell fsm) {
        String name = withoutEscape(fsm.parameters().getOrDefault("NAME", ""));
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static String withoutEscape(String name) {
        return name.startsWith("\\") ? name.substring(1) : name;
    }

    /** {@code value} as {@code width} binary digits, most significant first, as Yosys names the attributes. */
    private static String binary(long value, int width) {
        StringBuilder bits = new StringBuilder();
        for (int bit = width - 1; bit >= 0; bit--) {
            bits.append((value >> bit & 1) == 1 ? '1' : '0');
        }
        return bits.toString();
    }
}
