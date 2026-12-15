package io.github.manhunt;

/**
 * Build-time constants for optional online services. Both values are empty
 * placeholders until real IDs are provided; the plugin silently disables the
 * matching feature while they are unset.
 */
public final class BuildInfo {

    /** Release version, mirrored in build.gradle.kts and plugin.yml. */
    public static final String VERSION = "1.0.0";

    /** bStats plugin id. 0 disables metrics. */
    public static final int BSTATS_PLUGIN_ID = 0;

    /** Update source URL. Empty disables the update check. */
    public static final String UPDATE_SOURCE = "";

    private BuildInfo() {
    }
}
