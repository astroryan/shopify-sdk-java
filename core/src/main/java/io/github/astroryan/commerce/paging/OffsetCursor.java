package io.github.astroryan.commerce.paging;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * The cursor of an adapter whose platform pages by offset or page number inside a window, as Cafe24
 * and SHOPLINE Asia do. {@link #encode()} gives the opaque string of {@link Page#nextCursor()}.
 *
 * @param position the offset or the page number of the next page; the adapter decides which
 * @param windowStart the lower bound of the window the position counts in (a date, or the last ID
 *                    of a keyset), as the adapter wrote it; null when there is none
 * @param windowEnd the upper bound of the window; null when there is none
 */
public record OffsetCursor(long position, String windowStart, String windowEnd) {

    private static final String PREFIX = "o1";

    public OffsetCursor {
        if (position < 0) {
            throw new IllegalArgumentException("position must not be negative: " + position);
        }
        if ((windowStart != null && windowStart.isEmpty()) || (windowEnd != null && windowEnd.isEmpty())) {
            throw new IllegalArgumentException("a window bound is null or not empty");
        }
    }

    public static OffsetCursor of(long position) {
        return new OffsetCursor(position, null, null);
    }

    public String encode() {
        return PREFIX + "." + position + "." + encodePart(windowStart) + "." + encodePart(windowEnd);
    }

    /** @throws IllegalArgumentException when the string was not made by {@link #encode()} */
    public static OffsetCursor decode(String cursor) {
        String[] parts = cursor == null ? new String[0] : cursor.split("\\.", -1);
        if (parts.length != 4 || !PREFIX.equals(parts[0])) {
            throw invalid(cursor, null);
        }
        try {
            return new OffsetCursor(Long.parseLong(parts[1]), decodePart(parts[2]), decodePart(parts[3]));
        } catch (IllegalArgumentException e) {
            throw invalid(cursor, e);
        }
    }

    private static String encodePart(String part) {
        return part == null ? "" : Base64.getUrlEncoder().withoutPadding().encodeToString(part.getBytes(StandardCharsets.UTF_8));
    }

    private static String decodePart(String part) {
        return part.isEmpty() ? null : new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8);
    }

    private static IllegalArgumentException invalid(String cursor, Exception cause) {
        return new IllegalArgumentException("Not a cursor of this list: " + cursor, cause);
    }
}
