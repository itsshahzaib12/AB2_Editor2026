package com.tinytools.ab2editor;

/** The birds in the game's save, with the names players know them by. */
public final class Birds {
    public static final class Bird {
        public final String id, name;
        public final boolean core;          // core birds live in PD_CardSpecCollection, guest birds in PD_GuestBirdCollection
        public final int unlockFeathers;    // > 0: the game also keeps an "unlock feathers" counter for this bird
        public final int color;             // dot colour in the app (ARGB)

        Bird(String id, String name, boolean core, int unlockFeathers, int color) {
            this.id = id; this.name = name; this.core = core; this.unlockFeathers = unlockFeathers; this.color = color;
        }
    }

    public static final Bird[] ALL = {
            new Bird("RedBird", "Red", true, 0, 0xFFD93025),
            new Bird("YellowBird", "Chuck", true, 0, 0xFFF2B400),
            new Bird("BlueBird", "Blues", true, 0, 0xFF3C8DEB),
            new Bird("BlackBird", "Bomb", true, 0, 0xFF2B2F36),
            new Bird("WhiteBird", "Matilda", true, 0, 0xFFE9E4DA),
            new Bird("PurpleBird", "Silver", true, 0, 0xFF7B8794),
            new Bird("TerenceBird", "Terence", true, 0, 0xFFA3262A),
            new Bird("PinkBird", "Stella", false, 0, 0xFFF48FB1),
            new Bird("GreenBird", "Hal", false, 0, 0xFF3FA34D),
            new Bird("OrangeBird", "Bubbles", false, 0, 0xFFF2780C),
            new Bird("LeonardBird", "Leonard", false, 0, 0xFF6BBF59),
            new Bird("MelodyBird", "Melody", false, 0, 0xFFF3B58A),
            new Bird("DahliaBird", "Shade (Dahlia)", false, 30000, 0xFF8E9AAF),
            new Bird("TealBird", "Fuzzy (Teal)", false, 24000, 0xFF1AA6A6),
    };

    private Birds() {}

    public static Bird find(String id) {
        for (Bird b : ALL) if (b.id.equals(id)) return b;
        return null;
    }
}
