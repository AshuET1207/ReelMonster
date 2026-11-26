package com.example.reelmonster.overlay;

/** Look and size of the monster for a range of counts. Tune everything here. */
public enum MonsterStage {

    //        minCount scale  body        ear         ink         eyes         mouth         cheeks
    SNACK    (0,   1.00f, 0xFF7C4DFF, 0xFF512DA8, 0xFF212121, Eyes.NORMAL, Mouth.SMILE, false),
    CHUBBY   (10,  1.22f, 0xFF9B59D6, 0xFF6C3A9E, 0xFF212121, Eyes.NORMAL, Mouth.GRIN,  true),
    TIRED    (25,  1.45f, 0xFFC2549B, 0xFF8E3A70, 0xFF212121, Eyes.TIRED,  Mouth.FLAT,  false),
    FRANTIC  (50,  1.75f, 0xFFE0524D, 0xFFA33430, 0xFF212121, Eyes.WILD,   Mouth.OPEN,  false),
    SCROLL   (100, 2.00f, 0xFF2D1B4E, 0xFF1A0F30, 0xFFFF8A80, Eyes.GLOW,   Mouth.WAVY,  false);

    public enum Eyes { NORMAL, TIRED, WILD, GLOW }

    public enum Mouth { SMILE, GRIN, FLAT, OPEN, WAVY }

    public final int minCount;
    public final float scale;
    public final int body;
    public final int ear;
    public final int ink;
    public final Eyes eyes;
    public final Mouth mouth;
    public final boolean cheeks;

    MonsterStage(int minCount, float scale, int body, int ear, int ink,
                 Eyes eyes, Mouth mouth, boolean cheeks) {
        this.minCount = minCount;
        this.scale = scale;
        this.body = body;
        this.ear = ear;
        this.ink = ink;
        this.eyes = eyes;
        this.mouth = mouth;
        this.cheeks = cheeks;
    }

    public static MonsterStage forCount(int count) {
        MonsterStage[] all = values();
        for (int i = all.length - 1; i >= 0; i--) {
            if (count >= all[i].minCount) return all[i];
        }
        return SNACK;
    }
}