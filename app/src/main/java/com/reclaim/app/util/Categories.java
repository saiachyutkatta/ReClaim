package com.reclaim.app.util;

import androidx.annotation.NonNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The fixed category list used by the report form and the Explore filter. */
public final class Categories {

    public static final String OTHER = "Other";

    private static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
            "Wallet",
            "Keys",
            "Electronics",
            "ID Card",
            "Documents",
            "Bags",
            "Clothing",
            "Books",
            "Water Bottles",
            "Jewellery",
            OTHER));

    private Categories() {
        // Utility class - not instantiable.
    }

    @NonNull
    public static List<String> all() {
        return ALL;
    }

    /** True when the value is one of the fixed categories. */
    public static boolean isValid(String value) {
        return value != null && ALL.contains(value);
    }

    /** Falls back to "Other" so old rows never crash the filter. */
    @NonNull
    public static String sanitize(String value) {
        return isValid(value) ? value : OTHER;
    }
}
