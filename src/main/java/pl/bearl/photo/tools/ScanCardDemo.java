package pl.bearl.photo.tools;

import java.nio.file.Path;
import java.time.ZoneId;
import java.util.List;
import pl.bearl.photo.app.port.CardScanner;
import pl.bearl.photo.domain.Card;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.infra.FileSystemCardScanner;
import pl.bearl.photo.infra.MountRoots;

/**
 * Program w konsoli do ręcznego sprawdzenia skanera na prawdziwej karcie.
 * Tylko czyta: niczego nie kopiuje ani nie usuwa.
 *
 * <pre>./mvnw -q compile javafx:run -Dmain.class=pl.bearl.photo/pl.bearl.photo.tools.ScanCardDemo</pre>
 *
 * <p>Opcjonalny argument to katalog, w którym szukać kart zamiast miejsc
 * systemowych (np. katalog z kopią karty na dysku).
 */
public final class ScanCardDemo {

    private ScanCardDemo() {
    }

    public static void main(String[] args) {
        MountRoots roots = args.length > 0
                ? new MountRoots(List.of(Path.of(args[0])), List.of())
                : MountRoots.forCurrentSystem();
        CardScanner scanner = new FileSystemCardScanner(roots, ZoneId.systemDefault());

        var cards = scanner.findCards();
        if (cards.isEmpty()) {
            System.out.println("Nie znaleziono nośnika z folderem DCIM.");
            return;
        }
        for (Card card : cards) {
            System.out.printf("Karta %s (%s)%n", card.label(), card.root());
            for (CardFolder folder : scanner.listFolders(card)) {
                System.out.printf("  %-10s %5d zdjęć%n", folder.name(), folder.photoCount());
            }
        }
    }
}
