package pl.bearl.photo.ui.plan;

import pl.bearl.photo.domain.plan.PlanItem;

/** Wiersz listy w E4: nagłówek grupy albo pozycja planu. */
public sealed interface PlanRow {

    /** Nagłówek grupy, np. „RAW” i „12 plików · 553,2 MB”. */
    record Header(String title, String info) implements PlanRow {
    }

    /**
     * Pozycja planu.
     *
     * @param detail   co się stanie z plikiem, np. „kopiuj do RAW”
     * @param included czy pozycja jest w planie (wyłączona jest pokazywana przekreślona)
     */
    record Entry(PlanItem item, String detail, boolean included) implements PlanRow {
    }
}
