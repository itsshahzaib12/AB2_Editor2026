package com.tinytools.ab2editor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Reads and edits the decrypted save text. Everything is a no-op unless the person asked for it. */
public final class SaveEditor {
    public static final long MAX_CURRENCY = 999_999_999L;
    /** 49 is the top of the game's known token table. 50 and up is "Legendary". */
    public static final int KNOWN_TABLE_TOP = 49;
    public static final int MAX_BIRD_LEVEL = 700;
    public static final int MAX_JOURNEY = 3800;
    public static final int MAX_SPELLS = 9999;
    public static final int MAX_ENERGY = 99;
    private static final int TOKENS_PER_EXTRA_LEVEL = 70000;

    private static final int[] LEVEL_TOKENS = {0, 100, 350, 900, 1850, 3250, 4850, 6650, 8550, 10650, 12950, 15350,
            17950, 20850, 23950, 27250, 30750, 34450, 38350, 43350, 49350, 56350, 65350, 77350, 92350, 109350,
            127350, 146350, 169350, 199350, 234350, 274350, 324350, 374350, 424350, 474350, 524350, 574350,
            624350, 674350, 724350, 774350, 824350, 874350, 924350, 974350, 1024350, 1094350, 1124350, 1194350};

    /** (save name, name shown in the app) */
    public static final String[][] SPELLS = {
            {"MagicDuck", "Golden Duck"}, {"Blizzard", "Blizzard"}, {"Chili", "Hot Chili"},
            {"PigInflater", "Pig Inflater"}, {"MightyEagleCaller", "Mighty Eagle"}};

    /** A null field means "keep what the save already has". */
    public static class Request {
        public Long gems, pearls, freeTokens, express, entry, arena, arenaConsumable;
        public Integer energy, dailyEnergy, whirlSpins;
        public Integer journeyUnlock, moveToLevel, birdLevel;
        /** save spell name -> new count */
        public final Map<String, Integer> spells = new LinkedHashMap<>();
        /** bird ids to add to the player's flock if they are not there yet */
        public final Set<String> unlockBirds = new HashSet<>();
        public boolean allHats, slingshotMax;
        /** the game's costume list (game-1-costume-config.json) as text; needed for allHats / slingshotMax. */
        public String costumeConfig;
    }

    /** What the save holds now, for the screen. */
    public static class Info {
        public long gems, pearls, freeTokens, express, entry, arena, arenaConsumable;
        public int energy, dailyEnergy, whirlSpins, journeyUnlocked, position, highestBirdLevel, hatParts, upgradedSets;
        public final Set<String> birds = new HashSet<>();
        public final Map<String, Integer> spells = new LinkedHashMap<>();
        public String error;
    }

    private SaveEditor() {}

    static int tokensFor(int level) {
        if (level <= KNOWN_TABLE_TOP) return LEVEL_TOKENS[Math.max(level, 0)];
        long t = (long) LEVEL_TOKENS[KNOWN_TABLE_TOP] + (long) (level - KNOWN_TABLE_TOP) * TOKENS_PER_EXTRA_LEVEL;
        return (int) Math.min(t, Integer.MAX_VALUE - 100);
    }

    // ------------------------------------------------------------------ helpers
    private static JSONObject nested(JSONObject top, Map<String, JSONObject> cache, String key, boolean create) throws JSONException {
        JSONObject c = cache.get(key);
        if (c != null) return c;
        if (!top.has(key)) {
            if (!create) return null;
            c = new JSONObject();
        } else {
            Object raw = top.get(key);
            c = (raw instanceof String) ? new JSONObject((String) raw) : (JSONObject) raw;
        }
        cache.put(key, c);
        return c;
    }

    private static JSONArray array(JSONObject o, String key) throws JSONException {
        if (!o.has(key) || o.optJSONArray(key) == null) o.put(key, new JSONArray());
        return o.getJSONArray(key);
    }

    private static JSONObject object(JSONObject o, String key) throws JSONException {
        if (!o.has(key) || !(o.get(key) instanceof JSONObject)) o.put(key, new JSONObject());
        return o.getJSONObject(key);
    }

    private static void money(String label, Long v) {
        if (v != null && (v < 0 || v > MAX_CURRENCY)) throw new IllegalArgumentException(label + " must be 0 to " + MAX_CURRENCY);
    }

    private static void range(String label, Integer v, int lo, int hi) {
        if (v != null && (v < lo || v > hi)) throw new IllegalArgumentException(label + " must be " + lo + " to " + hi);
    }

    private static void upsertCard(JSONArray cards, String name, int level, boolean createOnly) throws JSONException {
        for (int i = 0; i < cards.length(); i++) {
            JSONObject c = cards.getJSONObject(i);
            if (name.equals(c.optString("CardTemplateName"))) {
                if (createOnly) return;
                c.put("Level", level);
                c.put("Tokens", tokensFor(level));
                return;
            }
        }
        cards.put(new JSONObject().put("CardTemplateName", name).put("Level", level).put("Tokens", tokensFor(level))
                .put("DeckNames", new JSONArray().put("DefaultDeck")));
    }

    private static String fixBird(String b) {
        return b.isEmpty() ? b : Character.toUpperCase(b.charAt(0)) + b.substring(1);   // the game list has one 'terenceBird'
    }

    /** Adds every set x bird x upgrade tier from the game's costume list. Existing parts stay. Returns how many were added. */
    static int addAllHats(JSONArray owned, String configText) throws JSONException {
        Set<String> have = new HashSet<>();
        for (int i = 0; i < owned.length(); i++) {
            JSONObject o = owned.getJSONObject(i);
            have.add(o.optString("SetId") + "|" + o.optString("BirdId") + "|" + o.optString("EvolutionTier", "Basic"));
        }
        JSONArray cfg = new JSONArray(configText);
        int added = 0;
        for (int i = 0; i < cfg.length(); i++) {
            JSONObject c = cfg.getJSONObject(i);
            String set = c.optString("CostumeId");
            JSONArray birds = c.optJSONArray("BirdLineup");
            JSONArray tiers = c.optJSONArray("EvolutionTiers");
            if (set.isEmpty() || birds == null) continue;
            int nt = tiers == null ? 1 : tiers.length();
            for (int b = 0; b < birds.length(); b++) {
                String bird = fixBird(birds.getString(b));
                for (int t = 0; t < nt; t++) {
                    String tier = tiers == null ? "Basic" : tiers.getString(t);
                    if (!have.add(set + "|" + bird + "|" + tier)) continue;
                    owned.put(new JSONObject().put("SetId", set).put("BirdId", bird).put("Amount", 1).put("EvolutionTier", tier));
                    added++;
                }
            }
        }
        return added;
    }

    /** Records every upgradeable set as fully upgraded (the slingshot grows with it). Returns how many sets were recorded. */
    static int maxSlingshot(JSONObject costumeData, String configText) throws JSONException {
        JSONObject ledger = object(costumeData, "ClaimedCostumeEvolutionUpgrades");
        JSONArray cfg = new JSONArray(configText);
        int n = 0;
        for (int i = 0; i < cfg.length(); i++) {
            JSONObject c = cfg.getJSONObject(i);
            JSONArray tiers = c.optJSONArray("EvolutionTiers");
            if (tiers == null || tiers.length() < 2 || c.optString("CostumeId").isEmpty()) continue;
            ledger.put(c.getString("CostumeId"), tiers.length() - 1);
            n++;
        }
        return n;
    }

    // ------------------------------------------------------------------ edit
    public static String apply(String text, Request r) throws JSONException {
        money("Gems", r.gems); money("Black Pearls", r.pearls); money("Bird tokens", r.freeTokens);
        money("Express tickets", r.express); money("Entry tickets", r.entry); money("Arena tickets", r.arena);
        money("Arena match tickets", r.arenaConsumable);
        range("Journey", r.journeyUnlock, 1, MAX_JOURNEY);
        range("Move to level", r.moveToLevel, 1, MAX_JOURNEY);
        range("Bird level", r.birdLevel, 1, MAX_BIRD_LEVEL);
        range("Energy", r.energy, 0, MAX_ENERGY);
        range("Daily challenge energy", r.dailyEnergy, 0, MAX_ENERGY);
        range("Black Pearl free spins", r.whirlSpins, 0, MAX_ENERGY);
        for (Map.Entry<String, Integer> e : r.spells.entrySet()) range("Spell count", e.getValue(), 0, MAX_SPELLS);
        if ((r.allHats || r.slingshotMax) && (r.costumeConfig == null || r.costumeConfig.isEmpty()))
            throw new IllegalArgumentException("The hat list is missing from the app.");

        JSONObject top = new JSONObject(text);
        Map<String, JSONObject> cache = new LinkedHashMap<>();

        // ----- wallet
        JSONObject wallet = nested(top, cache, "PD_Wallet", true);
        if (r.gems != null) wallet.put("Gems", r.gems.longValue());
        if (r.pearls != null) wallet.put("SecondaryCurrency", r.pearls.longValue());
        if (r.freeTokens != null) wallet.put("FreeBirdTokens", r.freeTokens.longValue());
        if (r.express != null) wallet.put("TOFExpressTickets", r.express.longValue());
        if (r.entry != null) wallet.put("TOFEntryTickets", r.entry.longValue());
        if (r.arena != null) wallet.put("ArenaTickets", r.arena.longValue());
        if (r.arenaConsumable != null) {
            JSONObject ar = nested(top, cache, "PD_ArenaPlayerState", true);
            ar.put("ConsumableTicketCount", r.arenaConsumable.longValue());
            ar.put("HasTicket", r.arenaConsumable > 0);
        }
        if (r.whirlSpins != null) nested(top, cache, "PD_BlackPearlWhirlData", true).put("FreeSpinCount", r.whirlSpins.intValue());

        // ----- progress
        JSONObject prog = nested(top, cache, "PD_PlayerProgress", true);
        if (r.journeyUnlock != null) {
            prog.put("LastRunUnlocked", r.journeyUnlock.intValue());
            prog.put("LastLevelUnlocked", r.journeyUnlock.intValue());
            prog.put("TotalLevelCountDuringLastSession", Math.max(prog.optInt("TotalLevelCountDuringLastSession", 0), r.journeyUnlock));
        }
        if (r.moveToLevel != null) {
            int unlocked = Math.max(prog.optInt("LastLevelUnlocked", 0), r.moveToLevel);
            prog.put("LastRunUnlocked", Math.max(prog.optInt("LastRunUnlocked", 0), unlocked));
            prog.put("LastLevelUnlocked", unlocked);
            prog.put("LevelPlayerIsAt", r.moveToLevel.intValue());
        }
        if (r.energy != null) prog.put("Energy", r.energy.intValue());
        if (r.dailyEnergy != null) prog.put("DailyChallengeEnergy", r.dailyEnergy.intValue());

        // ----- birds: unlock first (so a level change reaches them), then levels
        JSONObject core = nested(top, cache, "PD_CardSpecCollection", true);
        JSONArray coreCards = array(core, "CardSpecifications");
        JSONObject guest = nested(top, cache, "PD_GuestBirdCollection", true);
        JSONArray guestCards = array(guest, "CardSpecifications");
        int startLevel = r.birdLevel != null ? r.birdLevel : 1;
        for (String id : r.unlockBirds) {
            Birds.Bird b = Birds.find(id);
            if (b == null) throw new IllegalArgumentException("Unknown bird: " + id);
            upsertCard(b.core ? coreCards : guestCards, id, startLevel, true);
            if (b.unlockFeathers > 0) {
                JSONObject ub = nested(top, cache, "PD_UnlockBirdData", true);
                JSONObject f = object(ub, "FeathersAccumulatedByBird");
                if (f.optLong(id, 0) < b.unlockFeathers) f.put(id, b.unlockFeathers);
            }
        }
        if (r.birdLevel != null) {
            for (JSONArray list : new JSONArray[]{coreCards, guestCards})
                for (int i = 0; i < list.length(); i++) {
                    JSONObject c = list.getJSONObject(i);
                    c.put("Level", r.birdLevel.intValue());
                    c.put("Tokens", tokensFor(r.birdLevel));
                }
        }
        if (r.birdLevel != null || !r.unlockBirds.isEmpty()) {   // the game keeps the sum of all card levels
            int sum = 0;
            for (JSONArray list : new JSONArray[]{coreCards, guestCards})
                for (int i = 0; i < list.length(); i++) sum += list.getJSONObject(i).optInt("Level", 0);
            prog.put("TotalCardLevelsCountDuringLastSession", sum);
        }

        // ----- spells
        if (!r.spells.isEmpty()) {
            JSONObject sc = nested(top, cache, "PD_NewSpellCollection", true);
            JSONArray list = array(sc, "Spells");
            JSONArray unlocked = array(prog, "UnlockedSpells");
            for (Map.Entry<String, Integer> e : r.spells.entrySet()) {
                String name = e.getKey();
                JSONObject found = null;
                for (int i = 0; i < list.length(); i++) if (name.equals(list.getJSONObject(i).optString("Name"))) found = list.getJSONObject(i);
                if (found != null) found.put("Count", e.getValue().intValue());
                else list.put(new JSONObject().put("Name", name).put("Count", e.getValue().intValue()).put("LastChangeUtc", "1970-01-01T00:00:00Z"));
                boolean has = false;
                for (int i = 0; i < unlocked.length(); i++) if (name.equals(unlocked.optString(i, ""))) has = true;
                if (!has) unlocked.put(name);
            }
        }

        // ----- hats and slingshot
        if (r.allHats || r.slingshotMax) {
            JSONObject cd = nested(top, cache, "PD_CostumeData", true);
            if (r.allHats) addAllHats(array(cd, "OwnedParts"), r.costumeConfig);
            if (r.slingshotMax) maxSlingshot(cd, r.costumeConfig);
        }

        for (Map.Entry<String, JSONObject> e : cache.entrySet()) top.put(e.getKey(), e.getValue().toString());
        return top.toString();
    }

    // ------------------------------------------------------------------ read
    public static Info info(String text) {
        Info in = new Info();
        try {
            JSONObject top = new JSONObject(text);
            Map<String, JSONObject> cache = new LinkedHashMap<>();
            JSONObject w = nested(top, cache, "PD_Wallet", false);
            if (w != null) {
                in.gems = w.optLong("Gems", 0); in.pearls = w.optLong("SecondaryCurrency", 0);
                in.freeTokens = w.optLong("FreeBirdTokens", 0); in.express = w.optLong("TOFExpressTickets", 0);
                in.entry = w.optLong("TOFEntryTickets", 0); in.arena = w.optLong("ArenaTickets", 0);
            }
            JSONObject ar = nested(top, cache, "PD_ArenaPlayerState", false);
            if (ar != null) in.arenaConsumable = ar.optLong("ConsumableTicketCount", 0);
            JSONObject wh = nested(top, cache, "PD_BlackPearlWhirlData", false);
            if (wh != null) in.whirlSpins = wh.optInt("FreeSpinCount", 0);
            JSONObject p = nested(top, cache, "PD_PlayerProgress", false);
            if (p != null) {
                in.energy = p.optInt("Energy", 0); in.dailyEnergy = p.optInt("DailyChallengeEnergy", 0);
                in.journeyUnlocked = p.optInt("LastLevelUnlocked", 0); in.position = p.optInt("LevelPlayerIsAt", 0);
            }
            for (String key : new String[]{"PD_CardSpecCollection", "PD_GuestBirdCollection"}) {
                JSONObject c = nested(top, cache, key, false);
                JSONArray a = c == null ? null : c.optJSONArray("CardSpecifications");
                if (a != null) for (int i = 0; i < a.length(); i++) {
                    JSONObject card = a.getJSONObject(i);
                    in.birds.add(card.optString("CardTemplateName"));
                    in.highestBirdLevel = Math.max(in.highestBirdLevel, card.optInt("Level", 0));
                }
            }
            JSONObject cd = nested(top, cache, "PD_CostumeData", false);
            if (cd != null) {
                JSONArray op = cd.optJSONArray("OwnedParts");
                in.hatParts = op == null ? 0 : op.length();
                JSONObject led = cd.optJSONObject("ClaimedCostumeEvolutionUpgrades");
                in.upgradedSets = led == null ? 0 : led.length();
            }
            JSONObject sc = nested(top, cache, "PD_NewSpellCollection", false);
            JSONArray sa = sc == null ? null : sc.optJSONArray("Spells");
            for (String[] s : SPELLS) in.spells.put(s[0], 0);
            if (sa != null) for (int i = 0; i < sa.length(); i++) {
                JSONObject s = sa.getJSONObject(i);
                in.spells.put(s.optString("Name"), s.optInt("Count", 0));
            }
        } catch (JSONException e) {
            in.error = "Could not read the save: " + e.getMessage();
        }
        return in;
    }
}
