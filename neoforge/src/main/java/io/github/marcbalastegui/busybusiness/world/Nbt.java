package io.github.marcbalastegui.busybusiness.world;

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
