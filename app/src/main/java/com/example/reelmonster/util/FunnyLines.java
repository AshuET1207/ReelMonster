package com.example.reelmonster.util;

import java.util.Random;

public final class FunnyLines {

    private static final Random RNG = new Random();

    private static final String[] TIER_1 = {
            "Just one more, right?", "Oh, a cute one!", "Warming up, are we?"};
    private static final String[] TIER_10 = {
            "I'm getting chubby on your dopamine.", "Ten already? Bold."};
    private static final String[] TIER_25 = {
            "Your thumb called, it wants a raise.", "Blink. You haven't in a while."};
    private static final String[] TIER_50 = {
            "Touch grass. I'm serious.", "I'm the size of a bus now."};
    private static final String[] TIER_100 = {
            "I have become... the scroll.", "We live here now."};

    private FunnyLines() {}

    public static String pick(int count) {
        String[] pool;
        if (count >= 100) pool = TIER_100;
        else if (count >= 50) pool = TIER_50;
        else if (count >= 25) pool = TIER_25;
        else if (count >= 10) pool = TIER_10;
        else pool = TIER_1;
        return pool[RNG.nextInt(pool.length)];
    }
}