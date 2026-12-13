package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Yesterday's page of a shop, as the counter shows it until the cash book exists as an item (DESIGN.md 4.9):
 * sales, what went bad, what customers asked for and did not take, their comments and what is left.
 */
public record PageData(int day, double presence, double reputation, Map<String, Integer> sold,
                       Map<String, Long> revenue, Map<String, Integer> spoiled,
                       Map<String, Map<String, Integer>> missed, List<Comment> comments,
                       Map<String, Integer> leftover, int customers) {
    /**
     * A comment heard from customers: how they reacted to a good, how many of them, and their profession if they
     * all had the same one ("" otherwise, and in pages saved before it was kept).
     */
    public record Comment(String reaction, String goodId, int count, String professionId) {}

    public static PageData of(int day, ShopDayLedger page, double presence, double reputation) {
        Map<String, Map<String, Integer>> missed = new LinkedHashMap<>();
        page.missed().forEach((good, reasons) -> {
            Map<String, Integer> m = new LinkedHashMap<>();
            reasons.forEach((reason, n) -> m.put(reason.name(), n));
            missed.put(good, m);
        });
        Map<String, Integer> grouped = new LinkedHashMap<>();
        Map<String, String> professions = new LinkedHashMap<>();
        page.reactions().forEach((key, n) -> {
            String k = key.reaction().name() + "|" + key.goodId();
            grouped.merge(k, n, Integer::sum);
            String p = key.professionId() == null ? "" : key.professionId();
            professions.merge(k, p, (a, b) -> a.equals(b) ? a : "");
        });
        List<Comment> comments = grouped.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(3)
                .map(e -> {
                    String[] parts = e.getKey().split("\\|", 2);
                    return new Comment(parts[0], parts[1], e.getValue(), professions.get(e.getKey()));
                }).toList();
        Map<String, Integer> leftover = new LinkedHashMap<>(page.leftover());
        leftover.values().removeIf(n -> n == 0);
        return new PageData(day, presence, reputation, page.unitsSold(), page.revenueByGood(), page.spoiled(),
                missed, comments, leftover, page.customers());
    }

    static Component goodName(String goodId) {
        ResourceLocation id = ResourceLocation.tryParse(goodId);
        return id == null ? Component.literal(goodId) : BuiltInRegistries.ITEM.get(id).getDescription();
    }

    /** The page as lines of text, translated on the player's side. */
    public List<Component> lines() {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("busybusiness.page.day", day));
        out.add(Component.translatable("busybusiness.page.presence", Math.round(presence * 100)));
        if (sold.isEmpty()) out.add(Component.translatable("busybusiness.page.nothing_sold"));
        long total = 0;
        for (var e : sold.entrySet()) {
            long money = revenue.getOrDefault(e.getKey(), 0L);
            total += money;
            out.add(Component.translatable("busybusiness.page.sold", e.getValue(), goodName(e.getKey()),
                    Money.format(money)));
        }
        out.add(Component.translatable("busybusiness.page.total", Money.format(total)));
        spoiled.forEach((good, n) -> out.add(Component.translatable("busybusiness.page.spoiled", n, goodName(good))));
        missed.forEach((good, reasons) -> reasons.forEach((reason, n) -> out.add(Component.translatable(
                "busybusiness.page.missed." + reason.toLowerCase(Locale.ROOT), n, goodName(good)))));
        for (Comment c : comments) {
            out.add(Component.translatable("busybusiness.page.comment",
                    Component.translatable("busybusiness.comment." + c.reaction().toLowerCase(Locale.ROOT),
                            goodName(c.goodId())), c.count()));
        }
        leftover.forEach((good, n) -> out.add(Component.translatable("busybusiness.page.leftover", n, goodName(good))));
        out.add(Component.translatable("busybusiness.page.reputation", Math.round(reputation)));
        return out;
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("day", day);
        t.putDouble("presence", presence);
        t.putDouble("reputation", reputation);
        t.put("sold", Nbt.ints(sold));
        t.put("revenue", Nbt.longs(revenue));
        t.put("spoiled", Nbt.ints(spoiled));
        CompoundTag m = new CompoundTag();
        missed.forEach((good, reasons) -> m.put(good, Nbt.ints(reasons)));
        t.put("missed", m);
        ListTag cs = new ListTag();
        for (Comment c : comments) {
            CompoundTag ct = new CompoundTag();
            ct.putString("reaction", c.reaction());
            ct.putString("good", c.goodId());
            ct.putInt("count", c.count());
            ct.putString("profession", c.professionId());
            cs.add(ct);
        }
        t.put("comments", cs);
        t.put("leftover", Nbt.ints(leftover));
        t.putInt("customers", customers);
        return t;
    }

    static PageData load(CompoundTag t) {
        Map<String, Map<String, Integer>> missed = new LinkedHashMap<>();
        CompoundTag m = t.getCompound("missed");
        for (String good : m.getAllKeys()) missed.put(good, Nbt.ints(m.getCompound(good)));
        List<Comment> comments = new ArrayList<>();
        for (Tag x : t.getList("comments", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            comments.add(new Comment(c.getString("reaction"), c.getString("good"), c.getInt("count"),
                    c.getString("profession")));
        }
        return new PageData(t.getInt("day"), t.getDouble("presence"), t.getDouble("reputation"),
                Nbt.ints(t.getCompound("sold")), Nbt.longs(t.getCompound("revenue")),
                Nbt.ints(t.getCompound("spoiled")), missed, comments, Nbt.ints(t.getCompound("leftover")),
                t.getInt("customers"));
    }
}
