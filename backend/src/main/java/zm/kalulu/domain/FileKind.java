package zm.kalulu.domain;

/** What an uploaded photo is for. Menu and restaurant photos are public; the rest are private. */
public enum FileKind {
    MENU(true), RESTAURANT(true), DRIVER_DOC(false), DELIVERY_PROOF(false);

    public final boolean isPublic;

    FileKind(boolean isPublic) { this.isPublic = isPublic; }
}
