/*
 * Part of Shaun's Locked Patches, a modified build of Morphe Patches.
 * https://github.com/Shaun9631/locked-reddit-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.extension.reddit.patches;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Words that hide a post. The list comes from the BLOCKLIST secret of the repository and is
 * written into this class when the patches are built (see lock/apply_lock.py).
 * Each line is one word or phrase. Lines starting with # are ignored.
 */
final class LockedBlocklist {
    /**
     * Base64 of the BLOCKLIST secret, written during the build.
     */
    private static final String ENCODED = "" /* BLOCKLIST */;

    /**
     * Match at the start of a word, so a word also matches longer words that start with it.
     */
    private static final List<Pattern> TEXT_PATTERNS = new ArrayList<>();

    /**
     * Lower case words without spaces, matched anywhere in community names.
     */
    private static final List<String> NAME_PARTS = new ArrayList<>();

    static {
        if (!ENCODED.isEmpty()) {
            String list = new String(Base64.getDecoder().decode(ENCODED), StandardCharsets.UTF_8);
            for (String line : list.split("\\R")) {
                String word = line.trim();
                if (word.isEmpty() || word.startsWith("#")) continue;
                // The words of a phrase may be separated by any spacing.
                StringBuilder regex = new StringBuilder("(?<![\\p{L}\\p{N}])");
                String[] parts = word.split("\\s+");
                for (int i = 0; i < parts.length; i++) {
                    if (i > 0) regex.append("\\s+");
                    regex.append(Pattern.quote(parts[i]));
                }
                TEXT_PATTERNS.add(Pattern.compile(regex.toString(),
                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
                String namePart = word.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
                if (!namePart.isEmpty()) NAME_PARTS.add(namePart);
            }
        }
    }

    private LockedBlocklist() {
    }

    static boolean isEmpty() {
        return TEXT_PATTERNS.isEmpty();
    }

    /**
     * @return If a title, post text or flair contains a blocked word.
     */
    static boolean matchesText(@Nullable String text) {
        if (text == null || text.isEmpty()) return false;
        for (Pattern pattern : TEXT_PATTERNS) {
            if (pattern.matcher(text).find()) return true;
        }
        return false;
    }

    /**
     * @return If a community name contains a blocked word anywhere, such as r/somethingword.
     */
    static boolean matchesName(@Nullable String name) {
        if (name == null || name.isEmpty()) return false;
        String lowerName = name.toLowerCase(Locale.ROOT);
        for (String part : NAME_PARTS) {
            if (lowerName.contains(part)) return true;
        }
        return false;
    }
}
