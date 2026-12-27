package tw.worldclockflip.app;

/** Single place for the online-update source: version.json in the
 *  public GitHub repo root. Nothing else needs to change. */
public final class Config {
    private Config() {}

    public static final String UPDATE_JSON_URL =
            "https://raw.githubusercontent.com/anson29liu/world-clock-flip/main/version.json";

    static boolean updateSourceConfigured() {
        return UPDATE_JSON_URL.startsWith("https://");
    }
}
