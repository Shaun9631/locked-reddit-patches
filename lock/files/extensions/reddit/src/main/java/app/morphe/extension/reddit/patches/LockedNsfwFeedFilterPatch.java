/*
 * Part of Shaun's Locked Patches, a modified build of Morphe Patches.
 * https://github.com/Shaun9631/locked-reddit-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.extension.reddit.patches;

import androidx.annotation.Nullable;

import com.reddit.domain.model.Link;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;

/**
 * Removes every post that Reddit tags NSFW from all feeds, including posts in communities
 * that are not NSFW. Reddit otherwise shows these posts blurred, and their media can still
 * be played from the feed. Also removes posts that match the words of {@link LockedBlocklist}.
 * There is no setting, this is always on.
 */
@SuppressWarnings("unused")
public final class LockedNsfwFeedFilterPatch {
    /**
     * Added to Reddit's feed element base class during patching. The class already has this method.
     */
    public interface FeedElement {
        String getLinkId();
    }

    private static final String POST_ID_PREFIX = "t3_";

    /**
     * Number of NSFW posts to remember. More than the posts of a feed that are kept loaded.
     */
    private static final int MAX_POSTS = 2000;

    /**
     * Link ids of the NSFW posts that Reddit created a post model for.
     */
    private static final Map<String, Boolean> NSFW_POSTS = Utils.createSizeRestrictedMap(MAX_POSTS, true);

    private LockedNsfwFeedFilterPatch() {
    }

    private static String getFullId(String linkId) {
        return linkId.startsWith(POST_ID_PREFIX) ? linkId : POST_ID_PREFIX + linkId;
    }

    /**
     * @return If the post, or the post it crossposts, is tagged NSFW or matches the blocklist.
     */
    private static boolean isNsfw(Link link) {
        if (isBlocked(link)) return true;
        List<Link> parents = link.getCrossPostParentList();
        if (parents != null) {
            for (Link parent : parents) {
                if (parent != null && isBlocked(parent)) return true;
            }
        }
        return false;
    }

    private static boolean isBlocked(Link link) {
        if (link.getOver18()) return true;
        if (LockedBlocklist.isEmpty()) return false;
        return LockedBlocklist.matchesName(link.getSubreddit())
                || LockedBlocklist.matchesText(link.getTitle())
                || LockedBlocklist.matchesText(link.getSelftext())
                || LockedBlocklist.matchesText(link.getLinkFlairText());
    }

    private static boolean isNsfwId(@Nullable String linkId) {
        if (linkId == null) return false;
        synchronized (NSFW_POSTS) {
            return NSFW_POSTS.containsKey(getFullId(linkId));
        }
    }

    /**
     * Injection point. Called when Reddit creates a post model.
     */
    public static void setLink(Link link) {
        try {
            if (!isNsfw(link)) return;
            String linkId = link.getKindWithId();
            if (linkId == null) return;
            synchronized (NSFW_POSTS) {
                NSFW_POSTS.put(getFullId(linkId), Boolean.TRUE);
            }
        } catch (Exception ex) {
            Logger.printException(() -> "setLink failure", ex);
        }
    }

    /**
     * Injection point. Filters the posts of old feeds.
     */
    public static List<?> filterLinks(List<?> links) {
        try {
            // A single post is the post that is opened, which the NSFW block already handles.
            if (links.size() <= 1) return links;
            List<Object> filtered = new ArrayList<>(links.size());
            for (Object item : links) {
                if (item instanceof Link link && isNsfw(link)) {
                    Logger.printDebug(() -> "Hiding NSFW post: " + link.getKindWithId());
                    continue;
                }
                filtered.add(item);
            }
            return filtered.size() == links.size() ? links : filtered;
        } catch (Exception ex) {
            Logger.printException(() -> "filterLinks failure", ex);
            return links;
        }
    }

    /**
     * Injection point. Filters the posts of modern feeds.
     */
    public static List<?> filterFeedElements(List<?> elements) {
        try {
            List<Object> filtered = new ArrayList<>(elements.size());
            for (Object element : elements) {
                if (element instanceof FeedElement feedElement && isNsfwId(feedElement.getLinkId())) {
                    Logger.printDebug(() -> "Hiding NSFW post: " + feedElement.getLinkId());
                    continue;
                }
                filtered.add(element);
            }
            return filtered.size() == elements.size() ? elements : filtered;
        } catch (Exception ex) {
            Logger.printException(() -> "filterFeedElements failure", ex);
            return elements;
        }
    }
}
