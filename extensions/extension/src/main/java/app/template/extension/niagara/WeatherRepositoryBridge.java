package app.template.extension.niagara;

/**
 * Implemented by Niagara's obfuscated weather repository through {@code addPatchInterface()},
 * which gives the extension a stable name to call.
 */
public interface WeatherRepositoryBridge {

    /** Runs Niagara's own refresh now, ignoring its refresh interval. */
    void patch_refreshNow();
}
