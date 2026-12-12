package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The villages and shops of one dimension, saved with the world. Villages are known by their bell; shops by
 * their counter.
 */
public final class ShopWorld extends SavedData {
    private static final String NAME = "busybusiness_shops";

    /** A village: its economy (core) and when it last lived a day. */
    public static final class VillageEntry {
        public final BlockPos bell;
        public final Village village;
        /** The Minecraft day it last lived, or -1 before its first. */
        public long lastDay = -1;
        /** Villagers not seen when the village was last counted, and how many times in a row. */
        public final Map<UUID, Integer> unseen = new HashMap<>();

        VillageEntry(BlockPos bell, Village village) {
            this.bell = bell;
            this.village = village;
        }
    }

    /** A shop: who owns it, where its counter stands and its economy (core) once a sector is chosen. */
    public static final class ShopEntry {
        public final BlockPos counter;
        public final UUID owner;
        public final String ownerName;
        /** The name the counter item had, if it was renamed in an anvil. */
        public final String customName;
        public BlockPos bell;
        public Shop shop;
        public PageData lastPage;
        /** Ticks the owner spent at the counter since the last day was lived. */
        public int presenceTicks;

        ShopEntry(BlockPos counter, UUID owner, String ownerName, String customName) {
            this.counter = counter;
            this.owner = owner;
            this.ownerName = ownerName;
            this.customName = customName;
        }

        public String displayName() {
            return customName != null ? customName : ownerName;
        }
    }

    final Map<BlockPos, VillageEntry> villages = new LinkedHashMap<>();
    final Map<BlockPos, ShopEntry> shops = new LinkedHashMap<>();

    public static ShopWorld get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(ShopWorld::new, (tag, registries) -> load(tag)), NAME);
    }

    public Map<BlockPos, VillageEntry> villages() { return villages; }
    public Map<BlockPos, ShopEntry> shops() { return shops; }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag vs = new ListTag();
        for (VillageEntry v : villages.values()) {
            CompoundTag t = new CompoundTag();
            t.putLong("bell", v.bell.asLong());
            t.putLong("lastDay", v.lastDay);
            t.put("state", Nbt.village(v.village.snapshot()));
            CompoundTag unseen = new CompoundTag();
            v.unseen.forEach((id, n) -> unseen.putInt(id.toString(), n));
            t.put("unseen", unseen);
            vs.add(t);
        }
        tag.put("villages", vs);
        ListTag ss = new ListTag();
        for (ShopEntry s : shops.values()) {
            CompoundTag t = new CompoundTag();
            t.putLong("counter", s.counter.asLong());
            t.putUUID("owner", s.owner);
            t.putString("ownerName", s.ownerName);
            if (s.customName != null) t.putString("customName", s.customName);
            if (s.bell != null) t.putLong("bell", s.bell.asLong());
            if (s.shop != null) t.put("shop", Nbt.shop(s.shop.snapshot()));
            if (s.lastPage != null) t.put("lastPage", s.lastPage.save());
            t.putInt("presence", s.presenceTicks);
            ss.add(t);
        }
        tag.put("shops", ss);
        return tag;
    }

    private static ShopWorld load(CompoundTag tag) {
        ShopWorld w = new ShopWorld();
        for (Tag x : tag.getList("villages", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            BlockPos bell = BlockPos.of(t.getLong("bell"));
            VillageEntry v = new VillageEntry(bell, Village.restore(Nbt.village(t.getCompound("state")),
                    BusyBusiness.CATALOG, BusyBusiness.TUNING));
            v.lastDay = t.getLong("lastDay");
            CompoundTag unseen = t.getCompound("unseen");
            for (String k : unseen.getAllKeys()) v.unseen.put(UUID.fromString(k), unseen.getInt(k));
            w.villages.put(bell, v);
        }
        for (Tag x : tag.getList("shops", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            ShopEntry s = new ShopEntry(BlockPos.of(t.getLong("counter")), t.getUUID("owner"),
                    t.getString("ownerName"), t.contains("customName") ? t.getString("customName") : null);
            if (t.contains("bell")) s.bell = BlockPos.of(t.getLong("bell"));
            if (t.contains("shop")) s.shop = Shop.restore(Nbt.shop(t.getCompound("shop")));
            if (t.contains("lastPage")) s.lastPage = PageData.load(t.getCompound("lastPage"));
            s.presenceTicks = t.getInt("presence");
            w.shops.put(s.counter, s);
            VillageEntry v = s.bell == null ? null : w.villages.get(s.bell);
            if (v != null && s.shop != null) v.village.addShop(s.shop);
        }
        return w;
    }
}
