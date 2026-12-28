package rx.common;

/** Member ids never reach logs or audit documents in the clear. */
public final class Redact {
    public static String memberId(String id) {
        if (id == null || id.length() <= 4) return "****";
        return "****" + id.substring(id.length() - 4);
    }

    private Redact() {}
}
