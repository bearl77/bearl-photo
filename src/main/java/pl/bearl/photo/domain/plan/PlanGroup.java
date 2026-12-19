package pl.bearl.photo.domain.plan;

/** Grupy pozycji planu, w kolejności z makiety E4. */
public enum PlanGroup {
    COPY_RAW(Section.COPY),
    COPY_JPG(Section.COPY),
    THUMBNAILS(Section.COPY),
    DELETE_MARKED(Section.DELETE),
    DELETE_UNKEPT(Section.DELETE),
    DELETE_ARCHIVED(Section.DELETE);

    /** Część planu: kopiowanie do archiwum albo usunięcia z karty (zakładki w E4). */
    public enum Section { COPY, DELETE }

    private final Section section;

    PlanGroup(Section section) {
        this.section = section;
    }

    public Section section() {
        return section;
    }

    /** Grupa, do której należy pozycja. */
    public static PlanGroup of(PlanItem item) {
        return switch (item) {
            case PlanItem.CopyFile copy -> copy.folder() == PlanItem.ArchiveFolder.RAW ? COPY_RAW : COPY_JPG;
            case PlanItem.WriteThumbnail thumbnail -> THUMBNAILS;
            case PlanItem.DeleteFromCard delete -> switch (delete.reason()) {
                case MARKED -> DELETE_MARKED;
                case UNKEPT_VERSION -> DELETE_UNKEPT;
                case ARCHIVED -> DELETE_ARCHIVED;
            };
        };
    }
}
