package cl.almejo.vsim.ui.library;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** LibraryDialogs for tests: answers from queues (an empty queue cancels) and records everything shown. */
final class FakeLibraryDialogs implements LibraryDialogs {

    final Deque<Optional<Consumer<ComponentForm>>> formAnswers = new ArrayDeque<>();
    final List<ComponentForm> forms = new ArrayList<>();
    final Deque<Optional<String>> names = new ArrayDeque<>();
    /** The answers to «Editar descripción…»; an empty queue cancels. */
    final Deque<Optional<String>> descriptions = new ArrayDeque<>();
    /** The components whose description was asked for, by name. */
    final List<String> describedNames = new ArrayList<>();
    final Deque<Optional<Path>> exportTargets = new ArrayDeque<>();
    final Deque<List<Path>> importFiles = new ArrayDeque<>();
    /** The folder each file chooser started in. */
    final List<Path> startFolders = new ArrayList<>();
    final List<Boolean> replaceOffered = new java.util.ArrayList<>();
    final Deque<ImportChoice> collisions = new ArrayDeque<>();
    final List<String> collisionNames = new ArrayList<>();
    final Deque<Boolean> confirmations = new ArrayDeque<>();
    final List<String> messages = new ArrayList<>();
    final List<String> errors = new ArrayList<>();
    final List<Path> shownInFolder = new ArrayList<>();
    /** «Crear igual» (true) or «Volver» (false) for each missing-pins warning; empty means «Crear igual». */
    final Deque<Boolean> missingPinsAnswers = new ArrayDeque<>();
    final List<String> missingPinsMessages = new ArrayList<>();

    /** The next form is edited by {@code edit} and accepted when it is valid. */
    FakeLibraryDialogs acceptForm(Consumer<ComponentForm> edit) {
        formAnswers.add(Optional.of(edit));
        return this;
    }

    FakeLibraryDialogs cancelForm() {
        formAnswers.add(Optional.empty());
        return this;
    }

    @Override
    public Optional<ComponentForm.Result> editComponent(java.awt.Component parent, ComponentForm form) {
        forms.add(form);
        Optional<Consumer<ComponentForm>> answer = formAnswers.isEmpty() ? Optional.empty() : formAnswers.removeFirst();
        if (answer.isEmpty()) {
            return Optional.empty();
        }
        answer.get().accept(form);
        return form.canAccept() ? Optional.of(form.result()) : Optional.empty();
    }

    @Override
    public Optional<String> askNewName(java.awt.Component parent, String currentName) {
        return names.isEmpty() ? Optional.empty() : names.removeFirst();
    }

    @Override
    public Optional<String> editDescription(java.awt.Component parent, String componentName, String current) {
        describedNames.add(componentName);
        return descriptions.isEmpty() ? Optional.empty() : descriptions.removeFirst();
    }

    @Override
    public Optional<Path> chooseExportFile(java.awt.Component parent, Path folder, String suggestedFileName) {
        startFolders.add(folder);
        return exportTargets.isEmpty() ? Optional.empty() : exportTargets.removeFirst();
    }

    @Override
    public List<Path> chooseImportFiles(java.awt.Component parent, Path folder) {
        startFolders.add(folder);
        return importFiles.isEmpty() ? List.of() : importFiles.removeFirst();
    }

    @Override
    public ImportChoice askImportCollision(java.awt.Component parent, String componentName, boolean canReplace) {
        collisionNames.add(componentName);
        replaceOffered.add(canReplace);
        return collisions.isEmpty() ? ImportChoice.CANCEL : collisions.removeFirst();
    }

    @Override
    public boolean confirmRemove(java.awt.Component parent, String componentName) {
        return !confirmations.isEmpty() && confirmations.removeFirst();
    }

    @Override
    public boolean confirmMissingPins(java.awt.Component parent, String message) {
        missingPinsMessages.add(message);
        return missingPinsAnswers.isEmpty() || missingPinsAnswers.removeFirst();
    }

    @Override
    public void showInFolder(java.awt.Component parent, Path file) {
        shownInFolder.add(file);
    }

    @Override
    public void showMessage(java.awt.Component parent, String message) {
        messages.add(message);
    }

    @Override
    public void showError(java.awt.Component parent, String message) {
        errors.add(message);
    }
}
