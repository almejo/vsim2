package cl.almejo.vsim.ui.i18n;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Every user-visible text. Use literal keys with {@link #text}/{@link #format} (MessagesTest checks them)
 * and the helpers below for keys built from data.
 */
public final class Messages {

    /** Between a command description's key and its argument ({@link #commandDescription}). */
    private static final char ARGUMENT_SEPARATOR = '|';

    public static final Locale SPANISH = Locale.forLanguageTag("es");

    private static final Logger LOGGER = LoggerFactory.getLogger(Messages.class);
    private static final String BUNDLE_NAME = "i18n.messages";

    private static volatile ResourceBundle current = bundle(chooseLocale(Locale.getDefault()));

    private Messages() {
    }

    /** English when the preferred language is English, Spanish otherwise. */
    public static Locale chooseLocale(Locale preferred) {
        return Locale.ENGLISH.getLanguage().equals(preferred.getLanguage()) ? Locale.ENGLISH : SPANISH;
    }

    public static void initialize(Locale preferred) {
        current = bundle(chooseLocale(preferred));
    }

    public static Locale locale() {
        return current.getLocale();
    }

    public static ResourceBundle bundle(Locale locale) {
        return ResourceBundle.getBundle(BUNDLE_NAME, locale,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }

    public static String text(String key) {
        try {
            return current.getString(key);
        } catch (MissingResourceException exception) {
            LOGGER.warn("Missing message key {}", key);
            return "!" + key + "!";
        }
    }

    /** The text of {@code key}, or empty when the bundle has none (a key that is optional by design). */
    public static Optional<String> find(String key) {
        return current.containsKey(key) ? Optional.of(current.getString(key)) : Optional.empty();
    }

    public static String format(String key, Object... arguments) {
        return new MessageFormat(text(key), locale()).format(arguments);
    }

    public static String componentName(String typeId) {
        return textOr("component." + typeId, typeId);
    }

    /**
     * Visible name of a part of {@code typeId} with {@code parameters}: an AND with «Negar salida» is a «NAND»
     * ({@link StandardComponentTypes#nameId}).
     */
    public static String componentName(String typeId, Map<String, Object> parameters) {
        return componentName(StandardComponentTypes.nameId(typeId, parameters));
    }

    /** Visible name of a type: the definition name for a user component, the bundle name otherwise. */
    public static String componentName(ComponentType type) {
        return SubcircuitTypes.definitionOf(type).map(ComponentDefinition::name)
                .orElseGet(() -> componentName(type.id()));
    }

    /**
     * Visible name of a part of {@code type} with {@code parameters}: the definition name for a user component,
     * «NAND» for an AND with «Negar salida».
     */
    public static String componentName(ComponentType type, Map<String, Object> parameters) {
        return SubcircuitTypes.definitionOf(type).map(ComponentDefinition::name)
                .orElseGet(() -> componentName(type.id(), parameters));
    }

    /**
     * {@code name} of an unlabeled part told apart from its siblings: a parameterizable gate adds its input count
     * («AND de 3 entradas»), anything else stays as {@code name}. The tree and Problemas both use it.
     */
    public static String distinguishedName(String name, Map<String, Object> parameters) {
        if (parameters.get(StandardComponentTypes.GATE_INPUTS) instanceof Integer inputCount) {
            return format("component.withInputs", name, inputCount);
        }
        return name;
    }

    public static String categoryName(ComponentCategory category) {
        return textOr("category." + category.name(), category.name());
    }

    /** The name of the second palette level {@code subcategory} («Game Boy»). */
    public static String subcategoryName(ComponentSubcategory subcategory) {
        return textOr("subcategory." + subcategory.name(), subcategory.name());
    }

    public static String parameterName(String parameterName) {
        return textOr("parameter." + parameterName, parameterName);
    }

    /**
     * The label of {@code parameterName} on a part of {@code typeId}: {@code parameter.<typeId>.<name>} when the part
     * has a word of its own for it (the pixel screen's «Ancho» is in pixels, not bits), the shared one otherwise.
     */
    public static String parameterName(String typeId, String parameterName) {
        return find("parameter." + typeId + "." + parameterName).orElseGet(() -> parameterName(parameterName));
    }

    /** The tooltip of {@code parameterName} on a part of {@code typeId}; empty when its name says it all. */
    public static Optional<String> parameterTip(String typeId, String parameterName) {
        return find("parameter." + typeId + "." + parameterName + ".tip");
    }

    /** Why {@code parameterName} of a part of {@code typeId} cannot be changed now: the tooltip of its disabled row. */
    public static Optional<String> parameterDisabledReason(String typeId, String parameterName) {
        return find("parameter." + typeId + "." + parameterName + ".disabled");
    }

    /**
     * The header of a group of parameters in the inspector («Pantalla», «Aspecto»): {@code parameter.group.<group>}.
     */
    public static String groupName(String group) {
        return textOr("parameter.group." + group, group);
    }

    public static String choiceName(String parameterName, String value) {
        return textOr("choice." + parameterName + "." + value, value);
    }

    /**
     * A command description that fills its key's {0} with {@code argument} («quitar 3 canales»), read back by
     * {@link #commandName}.
     */
    public static String commandDescription(String commandKey, Object argument) {
        return commandKey + ARGUMENT_SEPARATOR + argument;
    }

    /**
     * Name of a core command description such as "command.move", or of one made by {@link #commandDescription}. An
     * unknown key reads as the description itself.
     */
    public static String commandName(String description) {
        int separator = description.indexOf(ARGUMENT_SEPARATOR);
        if (separator < 0) {
            return textOr(description, description);
        }
        String key = description.substring(0, separator);
        return current.containsKey(key) ? format(key, description.substring(separator + 1)) : description;
    }

    public static String readError(CircuitFormatException exception) {
        return readError(exception.reason(), exception.detail());
    }

    public static String readError(CircuitFormatException.Reason reason, String detail) {
        return format("error.read." + reason.name(), detail);
    }

    private static String textOr(String key, String fallback) {
        return current.containsKey(key) ? current.getString(key) : fallback;
    }
}
