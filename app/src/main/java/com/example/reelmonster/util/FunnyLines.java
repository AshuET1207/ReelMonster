package com.example.reelmonster.util;

import com.example.reelmonster.overlay.MonsterStage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Lines the monster says. Each pool is a shuffle bag: no repeats until every line was used. */
public final class FunnyLines {

    private static final Random RNG = new Random();

    private static final class Bag {
        private final String[] lines;
        private final ArrayDeque<String> queue = new ArrayDeque<>();
        private String last;

        Bag(String... lines) {
            this.lines = lines;
        }

        String next() {
            if (queue.isEmpty()) {
                List<String> shuffled = new ArrayList<>(Arrays.asList(lines));
                Collections.shuffle(shuffled, RNG);
                if (shuffled.size() > 1 && shuffled.get(0).equals(last)) {
                    Collections.swap(shuffled, 0, shuffled.size() - 1);
                }
                queue.addAll(shuffled);
            }
            last = queue.poll();
            return last;
        }
    }

    private static final Map<MonsterStage, Bag> NORMAL = new EnumMap<>(MonsterStage.class);
    private static final Map<MonsterStage, Bag> STAGE_UP = new EnumMap<>(MonsterStage.class);
    private static final Bag POKE;

    static {
        NORMAL.put(MonsterStage.SNACK, new Bag(
                "Just one more, right?",
                "Oh, a cute one!",
                "Warming up, are we?",
                "I'm just here for the vibes.",
                "Don't mind me. Scroll away.",
                "One reel never hurt anybody."));
        NORMAL.put(MonsterStage.CHUBBY, new Bag(
                "I'm getting chubby on your dopamine.",
                "Ten already? Bold.",
                "Is it snack o'clock? Because I'm snacking.",
                "My belt just gave up.",
                "Another one? Okay, okay.",
                "This is fine. Totally fine."));
        NORMAL.put(MonsterStage.TIRED, new Bag(
                "Your thumb called, it wants a raise.",
                "Blink. You haven't in a while.",
                "Hydrate. Or at least breathe.",
                "I have dark circles now. Thanks.",
                "Remember sunlight? Me neither.",
                "Reel number... I lost count. Almost."));
        NORMAL.put(MonsterStage.FRANTIC, new Bag(
                "Touch grass. I'm serious.",
                "I'm the size of a bus now.",
                "Your neck is filing a complaint.",
                "The algorithm is feeding me!",
                "Put. The. Phone. Down.",
                "I can see sounds. Help."));
        NORMAL.put(MonsterStage.SCROLL, new Bag(
                "I have become... the scroll.",
                "We live here now.",
                "Do you even have a bedtime?",
                "Tell my family I loved reels.",
                "At this point we're roommates.",
                "The algorithm sends its regards."));

        STAGE_UP.put(MonsterStage.CHUBBY, new Bag(
                "Level up! Now with extra chub.",
                "Ten reels! I grew a little."));
        STAGE_UP.put(MonsterStage.TIRED, new Bag(
                "Okay, I'm huge and sleepy.",
                "25 reels. My eyelids weigh a ton."));
        STAGE_UP.put(MonsterStage.FRANTIC, new Bag(
                "WHAT IS HAPPENING TO ME?!",
                "50 reels. I can taste colors."));
        STAGE_UP.put(MonsterStage.SCROLL, new Bag(
                "100 reels. I am the scroll now.",
                "Behold my final form. It's just you, scrolling."));

        POKE = new Bag(
                "Hey! Personal space!",
                "Stop poking me.",
                "Boop received.",
                "Tickles!",
                "Yes? You rang?",
                "I'm working here.");
    }

    private FunnyLines() {}

    /** Speak on the first reel and then on every 5th. Stage-ups have their own lines. */
    public static boolean shouldSpeak(int count) {
        return count == 1 || (count > 0 && count % 5 == 0);
    }

    public static String forCount(int count) {
        return NORMAL.get(MonsterStage.forCount(count)).next();
    }

    /** Null for the first stage, which you never "grow into". */
    public static String stageUp(MonsterStage stage) {
        Bag b = STAGE_UP.get(stage);
        return b == null ? null : b.next();
    }

    public static String poke() {
        return POKE.next();
    }
}