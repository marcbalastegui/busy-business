package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.save.CompanyState;
import io.github.marcbalastegui.busybusiness.core.save.RegistryState;
import io.github.marcbalastegui.busybusiness.core.save.ShopState;
import io.github.marcbalastegui.busybusiness.core.save.VillageState;
import io.github.marcbalastegui.busybusiness.core.save.VillagerState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Turns the core's saved states into Minecraft NBT and back. */
final class Nbt {
    private Nbt() {}

    static CompoundTag longs(Map<String, Long> map) {
        CompoundTag t = new CompoundTag();
        map.forEach(t::putLong);
        return t;
    }

    static Map<String, Long> longs(CompoundTag t) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (String k : t.getAllKeys()) out.put(k, t.getLong(k));
        return out;
    }

    static CompoundTag ints(Map<String, Integer> map) {
        CompoundTag t = new CompoundTag();
        map.forEach(t::putInt);
        return t;
    }

    static Map<String, Integer> ints(CompoundTag t) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String k : t.getAllKeys()) out.put(k, t.getInt(k));
        return out;
    }

    static CompoundTag doubles(Map<String, Double> map) {
        CompoundTag t = new CompoundTag();
        map.forEach(t::putDouble);
        return t;
    }

    static Map<String, Double> doubles(CompoundTag t) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (String k : t.getAllKeys()) out.put(k, t.getDouble(k));
        return out;
    }

    static CompoundTag villager(VillagerState v) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", v.id());
        t.putString("profession", v.professionId());
        t.putLong("purse", v.purse());
        t.put("pantry", doubles(v.pantry()));
        CompoundTag opinions = new CompoundTag();
        v.opinions().forEach((shop, o) -> opinions.putDouble(shop.toString(), o));
        t.put("opinions", opinions);
        t.putInt("daysWithoutFood", v.daysWithoutFood());
        if (v.employer() != null) t.putUUID("employer", v.employer());
        t.putBoolean("fullTime", v.fullTime());
        return t;
    }

    static VillagerState villager(CompoundTag t) {
        Map<UUID, Double> opinions = new LinkedHashMap<>();
        CompoundTag o = t.getCompound("opinions");
        for (String k : o.getAllKeys()) opinions.put(UUID.fromString(k), o.getDouble(k));
        return new VillagerState(t.getUUID("id"), t.getString("profession"), t.getLong("purse"),
                doubles(t.getCompound("pantry")), opinions, t.getInt("daysWithoutFood"),
                t.hasUUID("employer") ? t.getUUID("employer") : null, t.getBoolean("fullTime"));
    }

    static CompoundTag village(VillageState v) {
        CompoundTag t = new CompoundTag();
        t.putString("name", v.name());
        t.putInt("day", v.day());
        t.putLong("treasury", v.treasury());
        t.putLong("publicWorks", v.publicWorksSpent());
        t.putLong("luxury", v.luxurySpent());
        t.put("lonja", longs(v.lonja()));
        ListTag villagers = new ListTag();
        v.villagers().forEach(x -> villagers.add(villager(x)));
        t.put("villagers", villagers);
        return t;
    }

    static VillageState village(CompoundTag t) {
        List<VillagerState> villagers = new ArrayList<>();
        for (Tag x : t.getList("villagers", Tag.TAG_COMPOUND)) villagers.add(villager((CompoundTag) x));
        return new VillageState(t.getString("name"), t.getInt("day"), t.getLong("treasury"),
                t.getLong("publicWorks"), t.getLong("luxury"), longs(t.getCompound("lonja")), villagers);
    }

    static ListTag strings(Set<String> set) {
        ListTag l = new ListTag();
        set.forEach(x -> l.add(StringTag.valueOf(x)));
        return l;
    }

    static Set<String> strings(ListTag l) {
        Set<String> out = new HashSet<>();
        for (Tag x : l) out.add(x.getAsString());
        return out;
    }

    static CompoundTag registry(RegistryState r) {
        CompoundTag t = new CompoundTag();
        t.put("names", strings(r.names()));
        t.put("companies", strings(r.companiesByPlayerAndVillage()));
        t.put("grants", strings(r.grants()));
        return t;
    }

    static RegistryState registry(CompoundTag t) {
        return new RegistryState(strings(t.getList("names", Tag.TAG_STRING)),
                strings(t.getList("companies", Tag.TAG_STRING)), strings(t.getList("grants", Tag.TAG_STRING)));
    }

    static CompoundTag company(CompanyState c) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", c.id());
        t.putString("name", c.name());
        t.putUUID("owner", c.owner());
        t.putInt("founded", c.foundedDay());
        t.putBoolean("letter", c.hasLetter());
        ListTag licences = new ListTag();
        for (CompanyState.LicenceState l : c.licences()) {
            CompoundTag lt = new CompoundTag();
            lt.putString("sector", l.sector());
            lt.putInt("since", l.sinceDay());
            lt.putBoolean("suspended", l.suspended());
            ListTag bills = new ListTag();
            l.bills().forEach(id -> bills.add(StringTag.valueOf(id.toString())));
            lt.put("bills", bills);
            licences.add(lt);
        }
        t.put("licences", licences);
        ListTag shops = new ListTag();
        c.shops().forEach(id -> shops.add(StringTag.valueOf(id.toString())));
        t.put("shops", shops);
        t.putLong("grant", c.grant());
        t.putString("grantStatus", c.grantStatus());
        t.putInt("grantDay", c.grantDay());
        t.putInt("openDays", c.openDays());
        if (c.grantReturn() != null) t.putUUID("grantReturn", c.grantReturn());
        return t;
    }

    static CompanyState company(CompoundTag t) {
        List<CompanyState.LicenceState> licences = new ArrayList<>();
        for (Tag x : t.getList("licences", Tag.TAG_COMPOUND)) {
            CompoundTag l = (CompoundTag) x;
            List<UUID> bills = new ArrayList<>();
            for (Tag b : l.getList("bills", Tag.TAG_STRING)) bills.add(UUID.fromString(b.getAsString()));
            licences.add(new CompanyState.LicenceState(l.getString("sector"), l.getInt("since"),
                    l.getBoolean("suspended"), bills));
        }
        List<UUID> shops = new ArrayList<>();
        for (Tag x : t.getList("shops", Tag.TAG_STRING)) shops.add(UUID.fromString(x.getAsString()));
        return new CompanyState(t.getUUID("id"), t.getString("name"), t.getUUID("owner"), t.getInt("founded"),
                t.getBoolean("letter"), licences, shops, t.getLong("grant"), t.getString("grantStatus"),
                t.getInt("grantDay"), t.getInt("openDays"), t.hasUUID("grantReturn") ? t.getUUID("grantReturn") : null);
    }

    /**
     * The bank, the defaulters' register and the town hall are saved as JSON text inside the world's data: they are
     * big nested records, and Gson (which comes with Minecraft) writes and reads records as they are.
     */
    static final com.google.gson.Gson GSON = new com.google.gson.Gson();

    static String json(Object state) {
        return GSON.toJson(state);
    }

    static <T> T json(String text, Class<T> type) {
        return GSON.fromJson(text, type);
    }

    /**
     * A text of any length. An NBT string holds at most 65535 bytes, and a long game's cash books or bank pass that
     * (the world then fails to save): a long text is cut into pieces in a list. Up to 20000 characters a piece, as a
     * character can take 3 bytes.
     */
    static void putText(net.minecraft.nbt.CompoundTag tag, String key, String text) {
        final int piece = 20000;
        if (text.length() <= piece) {
            tag.putString(key, text);
            return;
        }
        net.minecraft.nbt.ListTag parts = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < text.length(); i += piece) {
            int end = Math.min(text.length(), i + piece);
            // Never split a surrogate pair (characters outside the basic plane).
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) end--;
            parts.add(net.minecraft.nbt.StringTag.valueOf(text.substring(i, end)));
            i = end - piece;
        }
        tag.put(key, parts);
    }

    /** Reads a text written by {@link #putText}, whole or in pieces (older worlds have it whole). */
    static String getText(net.minecraft.nbt.CompoundTag tag, String key) {
        if (tag.contains(key, net.minecraft.nbt.Tag.TAG_LIST)) {
            StringBuilder out = new StringBuilder();
            for (net.minecraft.nbt.Tag part : tag.getList(key, net.minecraft.nbt.Tag.TAG_STRING)) {
                out.append(part.getAsString());
            }
            return out.toString();
        }
        return tag.getString(key);
    }

    static CompoundTag shop(ShopState s) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", s.id());
        t.putString("name", s.name());
        t.putString("sector", s.sector());
        ListTag sectors = new ListTag();
        s.sectors().forEach(x -> sectors.add(StringTag.valueOf(x)));
        t.put("sectors", sectors);
        t.putInt("shopDay", s.shopDay());
        t.put("prices", longs(s.prices()));
        t.putLong("till", s.till());
        ListTag batches = new ListTag();
        for (ShopState.Batch b : s.batches()) {
            CompoundTag bt = new CompoundTag();
            bt.putString("good", b.goodId());
            bt.putInt("day", b.arrivalDay());
            bt.putInt("units", b.units());
            batches.add(bt);
        }
        t.put("batches", batches);
        t.putBoolean("holidays", s.closedForHolidays());
        t.putBoolean("staffed", s.staffed());
        t.putDouble("reach", s.reach());
        t.putBoolean("premises", s.premises());
        return t;
    }

    static ShopState shop(CompoundTag t) {
        Set<String> sectors = new HashSet<>();
        for (Tag x : t.getList("sectors", Tag.TAG_STRING)) sectors.add(x.getAsString());
        List<ShopState.Batch> batches = new ArrayList<>();
        for (Tag x : t.getList("batches", Tag.TAG_COMPOUND)) {
            CompoundTag b = (CompoundTag) x;
            batches.add(new ShopState.Batch(b.getString("good"), b.getInt("day"), b.getInt("units")));
        }
        return new ShopState(t.getUUID("id"), t.getString("name"), t.getString("sector"), sectors,
                t.getInt("shopDay"), longs(t.getCompound("prices")), t.getLong("till"), batches,
                t.getBoolean("holidays"), t.getBoolean("staffed"), t.getDouble("reach"), t.getBoolean("premises"));
    }
}
