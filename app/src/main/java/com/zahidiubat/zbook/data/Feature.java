package com.zahidiubat.zbook.data;

/**
 * Every switch the app has, in one place.
 *
 * <p>The settings screen, the JavaScript that is injected into Facebook's pages
 * and the network filter are all driven from this list, so adding a feature
 * means adding one row here plus the code that honours its key. The key is the
 * name the injected script reads from {@code window.zbook.flags}.
 */
public enum Feature {

    // ---- Feed clutter -----------------------------------------------------
    SPONSORED(Section.FEED, "hide_sponsored", "Sponsored posts",
            "Removes posts labelled Sponsored / Ad / Paid partnership, in any language, "
                    + "including the ones Facebook renders without a text label.",
            true),

    REELS(Section.FEED, "hide_reels", "Reels",
            "Removes the Reels shelf from the feed, the Reels tab, and bounces an opened "
                    + "reel back to the feed.",
            true),

    STORIES(Section.FEED, "hide_stories", "Stories",
            "Removes the row of stories at the top of the feed.",
            true),

    SUGGESTED(Section.FEED, "hide_suggested", "Suggested for you",
            "Removes posts Facebook inserts that are not from people you follow.",
            true),

    PYMK(Section.FEED, "hide_pymk", "People you may know",
            "Removes friend suggestion cards from the feed and search.",
            true),

    GROUPS(Section.FEED, "hide_groups", "Groups and group suggestions",
            "Removes suggested-group cards from the feed.",
            true),

    APP_PROMO(Section.FEED, "hide_app_promo", "\u201COpen app\u201D banners",
            "Removes the pills and the full-width bar that try to send you into the real "
                    + "Facebook app. The bottom one sits on top of content.",
            true),

    MARKETPLACE(Section.FEED, "hide_marketplace", "Marketplace items",
            "Removes Marketplace listings from the feed. Off by default: some people "
                    + "use Facebook for exactly this.",
            false),

    AI(Section.FEED, "hide_ai", "AI-generated posts",
            "Removes posts Facebook marks as AI content or \"AI info\".",
            true),

    WATCH(Section.FEED, "hide_watch", "Watch tab",
            "Removes Facebook's video tab, which is an autoplaying feed of its own.",
            false),

    EMPTY_FEED(Section.FEED, "empty_feed", "Leave the home feed empty",
            "The nuclear option: the feed loads and is then emptied, so the app can be used "
                    + "for messages, groups and pages only. Everything else keeps working.",
            false),

    BADGES(Section.FEED, "hide_badges", "Hide notification counts",
            "Replaces the red count bubbles in the tab bar with nothing.",
            false),

    COUNTS(Section.FEED, "hide_counts", "Hide like and comment counts",
            "Removes the reaction counters under posts, which is the part designed to be "
                    + "checked compulsively.",
            false),

    SAVE_BUTTON(Section.FEED, "save_button", "Download button on videos",
            "A small dimmed button in the top-right corner of every video, for saving it "
                    + "to the gallery. It asks before saving; a long press still opens the "
                    + "full menu.",
            true),

    // ---- Privacy ----------------------------------------------------------
    NETWORK_BLOCK(Section.PRIVACY, "net_block", "Block ad and tracker requests",
            "Cancels requests to Facebook's ad pixels and analytics endpoints before they "
                    + "leave the phone. Page content, login and messaging are not touched.",
            true),

    STRIP_TRACKERS(Section.PRIVACY, "strip_trackers", "Strip tracking from links",
            "Removes fbclid and friends from links, and unwraps the l.facebook.com / "
                    + "l.messenger.com redirect hop that reports where you came from.",
            true);

    public enum Section {
        FEED("Feed"),
        PRIVACY("Privacy");

        public final String title;

        Section(String title) {
            this.title = title;
        }
    }

    public final Section section;
    public final String key;
    public final String title;
    public final String description;
    public final boolean defaultOn;

    Feature(Section section, String key, String title, String description, boolean defaultOn) {
        this.section = section;
        this.key = key;
        this.title = title;
        this.description = description;
        this.defaultOn = defaultOn;
    }

    public static Feature byKey(String key) {
        for (Feature f : values()) {
            if (f.key.equals(key)) return f;
        }
        return null;
    }
}
