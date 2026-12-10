package com.velora.backend.service.booking;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns a booking's free-text address into one of a short list of city names the Reports page groups by. Anything
 * it does not recognise is left null (the report shows "Unknown"). The same list, in the same order, is used by
 * the V40 backfill, so old and new bookings agree. First city with a matching alias wins.
 */
public final class CityResolver {

    private static final Map<String, List<String>> CITIES = new LinkedHashMap<>();

    static {
        CITIES.put("Bengaluru", List.of("bengaluru", "bangalore", "bengalooru"));
        CITIES.put("Mumbai", List.of("navi mumbai", "mumbai", "bombay", "thane"));
        CITIES.put("Delhi NCR", List.of("new delhi", "delhi", "noida", "gurgaon", "gurugram", "ghaziabad", "faridabad"));
        CITIES.put("Pune", List.of("pune", "pimpri", "chinchwad"));
        CITIES.put("Hyderabad", List.of("hyderabad", "secunderabad"));
        CITIES.put("Chennai", List.of("chennai", "madras"));
        CITIES.put("Kolkata", List.of("kolkata", "calcutta"));
        CITIES.put("Ahmedabad", List.of("ahmedabad"));
        CITIES.put("Jaipur", List.of("jaipur"));
        CITIES.put("Lucknow", List.of("lucknow"));
        CITIES.put("Chandigarh", List.of("chandigarh", "mohali", "panchkula"));
        CITIES.put("Kochi", List.of("kochi", "cochin", "ernakulam"));
        CITIES.put("Indore", List.of("indore"));
    }

    private CityResolver() {
    }

    /** The canonical city for {@code explicit} if given and known (or kept as typed if unknown), else derived from {@code location}. */
    public static String resolve(String explicit, String location) {
        String given = explicit == null ? null : explicit.trim();
        if (given != null && !given.isEmpty()) {
            String known = match(given);
            return known != null ? known : (given.length() > 80 ? given.substring(0, 80) : given);
        }
        return location == null ? null : match(location);
    }

    static String match(String text) {
        String haystack = text.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, List<String>> city : CITIES.entrySet()) {
            for (String alias : city.getValue()) {
                if (haystack.contains(alias)) {
                    return city.getKey();
                }
            }
        }
        return null;
    }
}
