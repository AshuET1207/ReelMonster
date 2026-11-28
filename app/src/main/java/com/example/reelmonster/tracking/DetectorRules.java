package com.example.reelmonster.tracking;

/**
 * Everything that changes when Instagram or YouTube update lives here.
 * All id / class hints are lowercase SUBSTRINGS, matched against
 * "com.pkg:id/some_name" and the class name.
 *
 * !! The hints below are UNVERIFIED placeholders. Replace them with what your
 * !! Stage 3 findings say, and re-check after every app update.
 */
public final class DetectorRules {

    private DetectorRules() {
    }

    // ---- timing ----
    public static final long SETTLE_MS = 350; // quiet time after a swipe before we look
    public static final long MAX_WAIT_MS = 800; // never wait longer than this during a burst
    public static final long MIN_GAP_MS = 700; // gesture strategy only: min time between counts
    /**
     * Coming back to the same reel within this time after leaving the app does not
     * count again.
     */
    public static final long REENTER_FORGET_MS = 60_000;

    // ---- geometry ----
    public static final int MIN_PAGER_COVER = 80; // % of screen a node must cover to count as a "page"

    // ---- limits ----
    public static final int MAX_NODES = 400;
    public static final int MAX_DEPTH = 40;

    /**
     * true = keep the verbose Stage 3 event and tree logging. Leave false when
     * testing counts.
     */
    public static final boolean DISCOVERY_LOGGING = false;

    public static final class Rule {
        public final String pkg;
        public final String label;
        /**
         * Any VISIBLE node whose id contains one of these means "we are on
         * Reels/Shorts".
         */
        public final String[] surfaceIds;
        /**
         * Ids whose text/description identify the current reel (author, caption,
         * channel).
         */
        public final String[] identityIds;
        /**
         * Any VISIBLE node whose id contains one of these means "NOT on Reels/Shorts".
         */
        public final String[] excludeIds;
        /** Class-name hints for the structural fallback (a big scrollable pager). */
        public final String[] pagerClasses;
        /**
         * If surfaceIds never match, accept a big scrollable node whose class matches
         * pagerClasses.
         */
        public final boolean structuralFallback;
        /**
         * If your logs show swipes produce ONLY content-changed events, set true. Costs
         * battery.
         */
        public final boolean contentChangeTriggers;

        public Rule(String pkg, String label, String[] surfaceIds, String[] identityIds,
                String[] excludeIds, String[] pagerClasses,
                boolean structuralFallback, boolean contentChangeTriggers) {
            this.pkg = pkg;
            this.label = label;
            this.surfaceIds = surfaceIds;
            this.identityIds = identityIds;
            this.excludeIds = excludeIds;
            this.pagerClasses = pagerClasses;
            this.structuralFallback = structuralFallback;
            this.contentChangeTriggers = contentChangeTriggers;
        }
    }

    public static final Rule INSTAGRAM = new Rule(
            "com.instagram.android", "IG",
            new String[] { "clips_viewer_view_pager", "clips_viewer_container", "clips_media_component" },
            new String[] { "clips_author_username", "clips_caption_component" },
            new String[] { "row_feed_photo_profile_name" },
            new String[] { "viewpager" },
            false,
            false);

    public static final Rule YOUTUBE = new Rule(
            "com.google.android.youtube", "YT",
            new String[] { "reel_player_page_container", "reel_recycler", "shorts_player" },
            new String[] { "reel_channel_bar", "reel_player_header_text" },
            new String[] {}, // no exclude ids until we have real ones
            new String[] { "viewpager" },
            false,
            false);

    public static Rule forPackage(String pkg) {
        if (INSTAGRAM.pkg.equals(pkg))
            return INSTAGRAM;
        if (YOUTUBE.pkg.equals(pkg))
            return YOUTUBE;
        return null;
    }
}