package pl.bearl.photo.ui.cardselection;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.CardScanner;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.domain.Card;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;

/**
 * Stan i akcje ekranu E2 (kroki 1 i 2): lista kart, foldery wybranej karty,
 * wybór folderu i przejście dalej. Jeśli w wybranym folderze leży dokładnie
 * jeden plik planu, przed przejściem dalej pyta, czy go wczytać.
 *
 * <p>Model widoku nie zna kontrolek. Widok tylko wiąże się z jego
 * właściwościami i wywołuje jego metody.
 */
public final class CardSelectionViewModel {

    private final CardScanner scanner;
    private final BackgroundTasks tasks;
    private final Consumer<CardFolder> onFolderChosen;
    private final PlanStore plans;
    private final Consumer<Path> onLoadPlan;

    private final ObservableList<Card> cards = FXCollections.observableArrayList();
    /** Widok tylko do odczytu trzymany w polu: słuchacze dodani do niego żyją tak długo jak model. */
    private final ObservableList<Card> cardsView = FXCollections.unmodifiableObservableList(cards);
    private final ObservableList<CardFolder> folders = FXCollections.observableArrayList();
    /** Widok tylko do odczytu trzymany w polu: słuchacze dodani do niego żyją tak długo jak model. */
    private final ObservableList<CardFolder> foldersView = FXCollections.unmodifiableObservableList(folders);
    private final ObjectProperty<Card> selectedCard = new SimpleObjectProperty<>();
    private final ObjectProperty<CardFolder> selectedFolder = new SimpleObjectProperty<>();
    private final BooleanProperty busy = new SimpleBooleanProperty();
    private final LocalizedText status = new LocalizedText();
    private final ObjectProperty<Path> planOffer = new SimpleObjectProperty<>();
    private CardFolder offeredFor;
    private final BooleanBinding canContinue;

    public CardSelectionViewModel(CardScanner scanner, BackgroundTasks tasks, Consumer<CardFolder> onFolderChosen,
                                  PlanStore plans, Consumer<Path> onLoadPlan) {
        this.scanner = Objects.requireNonNull(scanner);
        this.tasks = Objects.requireNonNull(tasks);
        this.onFolderChosen = Objects.requireNonNull(onFolderChosen);
        this.plans = Objects.requireNonNull(plans);
        this.onLoadPlan = Objects.requireNonNull(onLoadPlan);
        this.canContinue = selectedFolder.isNotNull().and(busy.not());

        selectedCard.addListener((obs, oldCard, newCard) -> loadFolders(newCard));
        selectedFolder.addListener((obs, oldFolder, newFolder) -> updateFolderStatus(newFolder));
    }

    /** Szuka kart od nowa. Jeśli jest dokładnie jedna, od razu ją wybiera. */
    public void refresh() {
        selectedCard.set(null);
        cards.clear();
        startWork(() -> Messages.get("cardSelection.searching"));
        tasks.run(scanner::findCards, this::showCards, this::showError);
    }

    /**
     * Przechodzi dalej z wybranym folderem. Najpierw szuka w nim planów: przy dokładnie
     * jednym pyta, czy go wczytać; przy braku, kilku albo błędzie odczytu przechodzi od razu.
     */
    public void next() {
        if (!canContinue.get() || planOffer.get() != null) {
            return;
        }
        CardFolder folder = selectedFolder.get();
        busy.set(true);
        tasks.run(() -> plans.findIn(folder.path()), found -> {
            busy.set(false);
            if (found.size() == 1) {
                offeredFor = folder;
                planOffer.set(found.getFirst());
            } else {
                onFolderChosen.accept(folder);
            }
        }, error -> {
            busy.set(false);
            onFolderChosen.accept(folder);
        });
    }

    /** „Wczytaj plan”: wznowienie z pliku znalezionego w folderze karty. */
    public void loadOfferedPlan() {
        Path file = planOffer.get();
        if (file != null) {
            planOffer.set(null);
            onLoadPlan.accept(file);
        }
    }

    /** „Nie, nowe zgrywanie”: plan zostaje na karcie, dalej jak zwykle. */
    public void declinePlanOffer() {
        if (planOffer.get() != null) {
            planOffer.set(null);
            onFolderChosen.accept(offeredFor);
        }
    }

    private void showCards(List<Card> found) {
        busy.set(false);
        cards.setAll(found);
        if (found.isEmpty()) {
            status.setLocalized(() -> Messages.get("cardSelection.noCards"));
        } else if (found.size() == 1) {
            selectedCard.set(found.getFirst());
        } else {
            status.setLocalized(() -> Messages.get("cardSelection.chooseCard"));
        }
    }

    private void loadFolders(Card card) {
        selectedFolder.set(null);
        folders.clear();
        if (card == null) {
            return;
        }
        startWork(() -> Messages.get("cardSelection.readingFolders", card.label()));
        tasks.run(() -> scanner.listFolders(card), found -> showFolders(card, found), this::showError);
    }

    private void showFolders(Card card, List<CardFolder> found) {
        if (!card.equals(selectedCard.get())) {
            return; // użytkownik zdążył wybrać inną kartę
        }
        busy.set(false);
        folders.setAll(found);
        status.setLocalized(() -> Messages.get("cardSelection.chooseFolder"));
    }

    private void updateFolderStatus(CardFolder folder) {
        if (folder != null) {
            status.setLocalized(() -> Messages.get("cardSelection.ready",
                    folder.path(), Formats.photos(folder.photoCount()), Formats.size(folder.totalSize())));
        }
    }

    private void startWork(Supplier<String> message) {
        busy.set(true);
        status.setLocalized(message);
    }

    private void showError(Throwable error) {
        busy.set(false);
        status.setLocalized(() -> Messages.get("cardSelection.error", Messages.text(UserText.from(error))));
    }

    public ObservableList<Card> cards() {
        return cardsView;
    }

    public ObservableList<CardFolder> folders() {
        return foldersView;
    }

    public ObjectProperty<Card> selectedCardProperty() {
        return selectedCard;
    }

    public ObjectProperty<CardFolder> selectedFolderProperty() {
        return selectedFolder;
    }

    /** Plik planu znaleziony w wybranym folderze, gdy czeka na odpowiedź; inaczej {@code null}. */
    public ReadOnlyObjectProperty<Path> planOfferProperty() {
        return planOffer;
    }

    /** Treść pytania o wczytanie planu z folderu karty. */
    public String planOfferText() {
        Path file = planOffer.get();
        return file == null ? "" : Messages.get("cardSelection.planOffer.text",
                file.getParent().getFileName().toString(), file.getFileName().toString());
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return busy;
    }

    public ReadOnlyStringProperty statusProperty() {
        return status;
    }

    /** Czy można przejść dalej: folder jest wybrany i nic nie wczytuje się w tle. */
    public BooleanBinding canContinueProperty() {
        return canContinue;
    }
}
