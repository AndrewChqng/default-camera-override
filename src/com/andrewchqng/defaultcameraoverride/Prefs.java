package com.andrewchqng.defaultcameraoverride;

/** Shared preference keys for Default Camera Override. */
public final class Prefs {
    public static final String PREFS_NAME = "camera_override_prefs";
    public static final String KEY_GLOBAL_BACK = "global_back_id";
    public static final String KEY_GLOBAL_FRONT = "global_front_id";
    public static final String KEY_REMAP_OPEN = "remap_open_camera";
    public static final String KEY_APP_LIST = "override_packages";
    public static final String PREFIX_APP_BACK = "app_back_";
    public static final String PREFIX_APP_FRONT = "app_front_";

    private Prefs() {}
}
