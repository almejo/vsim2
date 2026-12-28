package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the start could not open (files of the last session that are gone, wrong command-line arguments, files that
 * cannot be read), kept while it opens the rest and told in one message over VSim's window. EDT only.
 */
final class UnopenedFiles {

    private final FileProblemDialog dialog;
    private final List<String> missingFromSession = new ArrayList<>();
    private final List<String> missingArguments = new ArrayList<>();
    private final List<FileProblem> unreadable = new ArrayList<>();

    UnopenedFiles(FileProblemDialog dialog) {
        this.dialog = dialog;
    }

    /** Files (or components, in words) the last session had and are no longer there. */
    void missingFromSession(List<String> names) {
        missingFromSession.addAll(names);
    }

    /** Command-line arguments that name no file ({@link CommandLineFiles#missing}). */
    void missingFromCommandLine(List<String> arguments) {
        missingArguments.addAll(arguments);
    }

    /** A file that is there but cannot be read. */
    void unreadable(FileProblem problem) {
        unreadable.add(problem);
    }

    /** Shows everything as one message over {@code owner}; nothing when everything opened. */
    void showOver(Optional<? extends Component> owner) {
        int count = missingFromSession.size() + missingArguments.size() + unreadable.size();
        if (count == 0) {
            return;
        }
        String message = Stream.of(listed("session.missing", missingFromSession),
                        listed("startup.arguments.missing", missingArguments),
                        unreadable.stream().map(FileProblem::message))
                .flatMap(paragraphs -> paragraphs).collect(Collectors.joining("\n\n"));
        String details = unreadable.stream().map(FileProblem::details).collect(Collectors.joining("\n\n"));
        String title = Messages.text(count == 1 ? "fileproblem.title" : "fileproblem.title.many");
        dialog.show(owner.orElse(null), title, message, details);
    }

    /** One paragraph: the text of {@code key} and {@code names} under it, one per line; none without names. */
    private static Stream<String> listed(String key, List<String> names) {
        return names.isEmpty() ? Stream.empty() : Stream.of(Messages.text(key)
                + names.stream().map(name -> "\n• " + name).collect(Collectors.joining()));
    }
}
