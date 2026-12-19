package pl.bearl.photo.ui.cardselection;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.app.port.CardScanner;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.Card;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.ui.ImmediateTasks;

class CardSelectionViewModelTest {

    private static final Card R5 = new Card(Path.of("/media/bearl/EOS_R5"), "EOS_R5", 512_000_000_000L, 302_000_000_000L);
    private static final Card R7 = new Card(Path.of("/media/bearl/EOS_R7"), "EOS_R7", 128_000_000_000L, 41_000_000_000L);
    private static final CardFolder R5_100 = new CardFolder(R5.dcim().resolve("100EOSR5"), 58, 2_900_000_000L, Optional.empty());
    private static final CardFolder R7_100 = new CardFolder(R7.dcim().resolve("100EOSR7"), 12, 600_000_000L, Optional.empty());

    private final List<CardFolder> chosen = new ArrayList<>();
    private final List<Path> loaded = new ArrayList<>();
    private List<Path> plansInFolder = List.of();

    @Test
    void singleCardIsSelectedAutomaticallyAndItsFoldersLoaded() {
        var model = model(new FakeScanner(Map.of(R5, List.of(R5_100))));

        model.refresh();

        assertThat(model.selectedCardProperty().get()).isEqualTo(R5);
        assertThat(model.folders()).containsExactly(R5_100);
        assertThat(model.canContinueProperty().get()).isFalse();
    }

    @Test
    void withTwoCardsNoneIsSelected() {
        var model = model(new FakeScanner(Map.of(R5, List.of(R5_100), R7, List.of(R7_100))));

        model.refresh();

        assertThat(model.cards()).containsExactly(R5, R7);
        assertThat(model.selectedCardProperty().get()).isNull();
        assertThat(model.folders()).isEmpty();
    }

    @Test
    void choosingFolderAllowsToContinue() {
        var model = model(new FakeScanner(Map.of(R5, List.of(R5_100))));
        model.refresh();

        model.selectedFolderProperty().set(R5_100);
        model.next();

        assertThat(chosen).containsExactly(R5_100);
        assertThat(model.statusProperty().get())
                .isEqualTo("Wybrano: " + R5_100.path() + " · 58 zdjęć · 2,9 GB");
    }

    @Test
    void changingCardClearsChosenFolder() {
        var model = model(new FakeScanner(Map.of(R5, List.of(R5_100), R7, List.of(R7_100))));
        model.refresh();
        model.selectedCardProperty().set(R5);
        model.selectedFolderProperty().set(R5_100);

        model.selectedCardProperty().set(R7);

        assertThat(model.selectedFolderProperty().get()).isNull();
        assertThat(model.folders()).containsExactly(R7_100);
        assertThat(model.canContinueProperty().get()).isFalse();
    }

    @Test
    void nextWithoutFolderDoesNothing() {
        var model = model(new FakeScanner(Map.of(R5, List.of(R5_100))));
        model.refresh();

        model.next();

        assertThat(chosen).isEmpty();
    }

    @Test
    void noCardsShowsHint() {
        var model = model(new FakeScanner(Map.of()));

        model.refresh();

        assertThat(model.statusProperty().get()).contains("Nie znaleziono karty");
    }

    @Test
    void readErrorIsShownInStatus() {
        var failing = new FakeScanner(Map.of()) {
            @Override
            public List<Card> findCards() {
                throw new IllegalStateException("karta wyjęta");
            }
        };
        var model = model(failing);

        model.refresh();

        assertThat(model.statusProperty().get()).contains("karta wyjęta");
        assertThat(model.busyProperty().get()).isFalse();
    }

    @Test
    void singlePlanInFolderIsOfferedAndCanBeLoaded() {
        Path planFile = R5_100.path().resolve("plan.bearlplan");
        plansInFolder = List.of(planFile);
        var model = model(new FakeScanner(Map.of(R5, List.of(R5_100))));
        model.refresh();
        model.selectedFolderProperty().set(R5_100);

        model.next();

        assertThat(model.planOfferProperty().get()).isEqualTo(planFile);
        assertThat(model.planOfferText()).contains("100EOSR5", "plan.bearlplan");
        assertThat(chosen).isEmpty();

        model.loadOfferedPlan();

        assertThat(loaded).containsExactly(planFile);
        assertThat(model.planOfferProperty().get()).isNull();
        assertThat(chosen).isEmpty();
    }

    @Test
    void declinedPlanContinuesWithNewImport() {
        plansInFolder = List.of(R5_100.path().resolve("plan.bearlplan"));
        var model = model(new FakeScanner(Map.of(R5, List.of(R5_100))));
        model.refresh();
        model.selectedFolderProperty().set(R5_100);
        model.next();

        model.declinePlanOffer();

        assertThat(chosen).containsExactly(R5_100);
        assertThat(loaded).isEmpty();
        assertThat(model.planOfferProperty().get()).isNull();
    }

    @Test
    void severalPlansAreNotOffered() {
        plansInFolder = List.of(R5_100.path().resolve("a.bearlplan"), R5_100.path().resolve("b.bearlplan"));
        var model = model(new FakeScanner(Map.of(R5, List.of(R5_100))));
        model.refresh();
        model.selectedFolderProperty().set(R5_100);

        model.next();

        assertThat(model.planOfferProperty().get()).isNull();
        assertThat(chosen).containsExactly(R5_100);
    }

    private CardSelectionViewModel model(CardScanner scanner) {
        PlanStore plans = new PlanStore() {
            @Override
            public void save(SavedRun run, Path file) {
                throw new UnsupportedOperationException();
            }

            @Override
            public SavedRun load(Path file) {
                throw new UnsupportedOperationException();
            }

            @Override
            public List<Path> findIn(Path folder) {
                return plansInFolder;
            }
        };
        return new CardSelectionViewModel(scanner, new ImmediateTasks(), chosen::add, plans, loaded::add);
    }

    private static class FakeScanner implements CardScanner {
        private final Map<Card, List<CardFolder>> foldersByCard;

        FakeScanner(Map<Card, List<CardFolder>> foldersByCard) {
            this.foldersByCard = foldersByCard;
        }

        @Override
        public List<Card> findCards() {
            return foldersByCard.keySet().stream().sorted((a, b) -> a.label().compareTo(b.label())).toList();
        }

        @Override
        public List<CardFolder> listFolders(Card card) {
            return foldersByCard.get(card);
        }

        @Override
        public List<PhotoFile> listPhotoFiles(CardFolder folder) {
            return List.of();
        }
    }
}
