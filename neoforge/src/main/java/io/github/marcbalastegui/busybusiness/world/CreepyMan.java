package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.crime.Crime;
import io.github.marcbalastegui.busybusiness.core.crime.Justice;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.world.PageData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The creepy man (DESIGN.md 6, paso 8, decided by Marc on 17 Dec): in towns and cities, a house of reinforced wood,
 * always locked, with somebody looking out of its window who never goes out. Under a carpet a trapdoor goes down to a
 * cellar, with one of four secrets: what he has written about the neighbours, somebody the village gives up for lost,
 * a forger's workshop, or a garden of the night with a caged allay that brings him other people's things. By day he
 * sees whoever comes in; at night he sleeps.
 */
public final class CreepyMan {
    private CreepyMan() {}

    public static final String COMMAND = BusyBusiness.MOD_ID + "_folder";
    private static final String FOLDER = "busybusiness_folder";

    public enum Secret { ARCHIVE, LOST, FORGER, GARDEN }

    /** Saved as JSON; where the house stands is in {@link Town.Places}. */
    public static final class House {
        public Secret secret;
        /** Found out: he is gone, and so is his secret. */
        public boolean solved;
        /** The name of whom the village gives up for lost. */
        public String lost;
        /** What the allay has brought: units of each good, by store and good ("store|good"). */
        public Map<String, Integer> hoard = new HashMap<>();
        /** The last day the cellar was seen to. */
        public int day = -1;
    }

    /** The house: across, over the ground, and from front to back; the cellar's floor and ceiling under it. */
    static final int W = 7, H = 5, D = 7;
    private static final int FLOOR = -6, CEILING = -2;
    private static final double SEEN = 64;
    private static final int FOLDERS = 6, HOARD = 40, RESTOCK = 7;
    private static final double BRINGS = 0.5, GRATEFUL = 10, HUSH = -20, FAVOUR = 10;
    private static final long HUSH_MONEY = Money.emeralds(10);

    /** Those inside his house now, so that going in is seen once; and the entities standing, by bell. Not saved. */
    private static final Set<String> INSIDE = new HashSet<>();
    private static final Map<BlockPos, UUID> HIM = new HashMap<>(), BELOW = new HashMap<>();

    /** Whether his secret is out and he no longer lives there. */
    static boolean isGone(ServerLevel level, ShopWorld.VillageEntry v) {
        House h = ShopWorld.get(level).odd.houses.get(String.valueOf(v.bell.asLong()));
        return h == null || h.solved;
    }

    /** For trying it out ({@code /busybusiness creepy}) and the game tests: his house now, with this secret. */
    public static Optional<BlockPos> build(ServerLevel level, ShopWorld.VillageEntry v, Secret secret) {
        if (v.town.creepy != null) return Optional.empty();
        Town.site(level, v, W, D, H, List.of()).ifPresent(p -> {
            v.town.creepy = p;
            raise(level, v, p, secret);
        });
        return Optional.ofNullable(v.town.creepy).map(p -> p.spot("door", 2, 0, 0));
    }

    /** Where things are in his house, for the game tests: the window he looks out of, the trapdoor and the cellar. */
    public static BlockPos spot(ShopWorld.VillageEntry v, int a, int y, int b) { return v.town.creepy.at(a, y, b); }

    static BoundingBox box(Town.Place p) {
        if (p.design() != null) return p.box(W, H, D);
        return BoundingBox.fromCorners(p.at(0, FLOOR, 0), p.at(W - 1, H - 1, D - 1));
    }

    /** The cellar's own frame: that of the house, or in a house somebody else designed, where its "cellar" is. */
    private static Town.Place cellarOf(Town.Place p) {
        return p.design() == null ? p : new Town.Place(p.spot("cellar", 0, 0, 0), p.rotation());
    }

    // ---------------------------------------------------------------- the house

    /** Puts up his house here, with this secret (null: any). Called by the town, and by the debug command. */
    static void raise(ServerLevel level, ShopWorld.VillageEntry v, Town.Place p, Secret wanted) {
        House h = new House();
        List<Secret> may = new ArrayList<>(List.of(Secret.values()));
        Optional<String> lost = v.life.writtenOff();
        if (lost.isEmpty()) may.remove(Secret.LOST);
        h.secret = wanted != null && may.contains(wanted) ? wanted
                : may.get(new Random(v.bell.asLong() * 31 + level.getSeed()).nextInt(may.size()));
        if (h.secret == Secret.LOST) h.lost = lost.orElseThrow();
        Block wood = ModContent.REINFORCED_PLANKS.get();
        // In a house somebody else designed, only what is under the floor is made here.
        boolean designed = p.design() != null;
        Town.Place house = p;
        p = cellarOf(p);
        for (int a = 0; a < W; a++) {
            for (int b = 0; b < D; b++) {
                boolean wall = a == 0 || a == W - 1 || b == 0 || b == D - 1;
                for (int y = FLOOR; y < (designed ? 0 : H); y++) {
                    Block block = y == FLOOR ? Blocks.COBBLED_DEEPSLATE
                            : y < CEILING ? wall ? Blocks.COBBLED_DEEPSLATE : Blocks.AIR
                            : y < 0 ? wood : y < 3 ? wall ? wood : Blocks.AIR
                            : y == 3 ? wood : wall ? Blocks.AIR : Blocks.DARK_OAK_SLAB;
                    Town.set(level, p, a, y, b, block);
                }
            }
        }
        if (!designed) {
        // The window he looks out of, by the door; another at the back.
        BlockState pane = Blocks.GRAY_STAINED_GLASS_PANE.defaultBlockState();
        Town.set(level, p, 5, 1, 0, pane);
        Town.set(level, p, 4, 1, 0, pane);
        Town.set(level, p, 1, 1, D - 1, pane);
        Town.hang(level, p, 2, 0, ModContent.REINFORCED_DOOR.get());
        Town.set(level, p, 3, 2, 3, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        Town.set(level, p, 5, 0, 2, Blocks.COBWEB);
        Town.set(level, p, 1, 0, 1, Blocks.COMPOSTER);
        Town.set(level, p, 1, 2, 1, Blocks.COBWEB);
        BlockState bed = ModContent.STRAW_BED.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH);
        Town.raw(level, p, 1, 0, 4, bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        Town.raw(level, p, 1, 0, 5, bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        }
        // The way down: a ladder against the back wall, a trapdoor in the floor, and a carpet over it all.
        for (int y = FLOOR + 1; y <= CEILING; y++) {
            Town.set(level, p, 5, y, 5, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        }
        Town.raw(level, p, 5, -1, 5, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.FACING, Direction.NORTH)
                .setValue(TrapDoorBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
        for (int a = 3; a <= 5; a++) {
            for (int b = 4; b <= 5; b++) Town.raw(level, p, a, 0, b, Blocks.BROWN_CARPET.defaultBlockState());
        }
        Town.set(level, p, 3, CEILING - 1, 3, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        furnish(level, p, h.secret);
        BuildingSite.freeTrapped(level, house.box(W, H, D));
        ShopWorld.get(level).odd.houses.put(String.valueOf(v.bell.asLong()), h);
        ShopWorld.get(level).setDirty();
    }

    /** Where the barrel with what he keeps stands; and whoever he keeps. */
    static BlockPos barrel(Town.Place p) { return cellarOf(p).at(1, FLOOR + 1, 3); }

    private static BlockPos cage(Town.Place p) { return cellarOf(p).at(1, FLOOR + 1, 1); }

    private static void furnish(ServerLevel level, Town.Place p, Secret secret) {
        int y = FLOOR + 1;
        BlockState barrel = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
        Block bars = ModContent.REINFORCED_BARS.get();
        if (secret != Secret.LOST && secret != Secret.GARDEN) Town.raw(level, p, 1, y, 3, barrel);
        switch (secret) {
            case ARCHIVE -> {
                for (int b = 1; b < D - 1; b++) {
                    if (b == 3) continue;
                    for (int i = 0; i < 2; i++) Town.set(level, p, 1, y + i, b, Blocks.BOOKSHELF);
                }
                Town.set(level, p, 3, y, 1, Blocks.LECTERN);
                Town.set(level, p, 5, y, 1, Blocks.CARTOGRAPHY_TABLE);
            }
            case FORGER -> {
                Town.set(level, p, 2, y, 1, Blocks.SMITHING_TABLE);
                Town.set(level, p, 3, y, 1, Blocks.ANVIL);
                Town.set(level, p, 4, y, 1, Blocks.FLETCHING_TABLE);
                Town.set(level, p, 5, y, 1, Blocks.LOOM);
                Town.set(level, p, 1, y, 5, Blocks.BLAST_FURNACE);
            }
            case GARDEN -> {
                for (int a = 1; a < W - 1; a++) {
                    for (int b = 1; b < D - 1; b++) {
                        boolean pool = a == 3 && b == 3;
                        Town.set(level, p, a, FLOOR, b, pool ? Blocks.DARK_PRISMARINE : (a + b) % 4 == 0 ? Blocks.SHROOMLIGHT : Blocks.MYCELIUM);
                        if (!pool && (a + b) % 4 == 1 && !(a == 5 && b == 5)) {
                            Town.set(level, p, a, y, b, (a & 1) == 0 ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM);
                        }
                    }
                }
                Town.set(level, p, 3, y, 3, Blocks.WATER_CAULDRON.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
                cageBars(level, p, bars);
            }
            case LOST -> {
                cageBars(level, p, bars);
                Town.set(level, p, 4, y, 1, Blocks.HAY_BLOCK);
            }
        }
    }

    /** A corner of the cellar behind bars. */
    private static void cageBars(ServerLevel level, Town.Place p, Block bars) {
        for (int i = 1; i < CEILING - FLOOR; i++) {
            Town.set(level, p, 1, FLOOR + i, 1, Blocks.AIR);
            Town.set(level, p, 2, FLOOR + i, 1, bars);
            Town.set(level, p, 2, FLOOR + i, 2, bars);
            Town.set(level, p, 1, FLOOR + i, 2, bars);
        }
    }

    // ---------------------------------------------------------------- him

    static void tick(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            House h = world.odd.houses.get(String.valueOf(v.bell.asLong()));
            Town.Place p = v.town.creepy;
            if (h == null || p == null || v.life == null || h.solved || !Presence.ready(level, p.origin(), 1)) continue;
            if (!Oddfolk.playerNear(level, p.origin(), SEEN)) continue;
            Villager him = him(level, v, p);
            boolean feast = Feasts.isOn(level, v);
            Oddfolk.sleep(him, p.spot("bed", 1, 0, 5), Keys.isNight(level) && !feast);
            if (!him.isSleeping() && !feast) {
                BlockPos window = p.spot("window", 5, 0, 1);
                him.setPos(window.getX() + 0.5, window.getY(), window.getZ() + 0.5);
                Oddfolk.watch(level, him, 24);
            }
            below(level, v, h, p);
            int today = ShopService.today(v);
            if (h.day != today) {
                cellar(level, v, h, p, today);
                h.day = today;
                world.setDirty();
            }
            visitors(level, v, p, him);
        }
    }

    /** Ticks for one turn of his round of the room, and for one spin on himself; how often he shouts, more or less. */
    private static final int ROUND = 60, SPIN = 16, SHOUTS = 70;

    /** Every tick: the music of the feast drives him mad, and he goes round and round his house shouting (Marc, 21 Dec). */
    static void steer(ServerLevel level, ShopWorld world) {
        for (var e : HIM.entrySet()) {
            ShopWorld.VillageEntry v = world.villages.get(e.getKey());
            if (v == null || v.town.creepy == null || !(level.getEntity(e.getValue()) instanceof Villager him)
                    || him.isSleeping() || !Feasts.isOn(level, v)) continue;
            long t = level.getGameTime();
            double a = Math.PI * 2 * (t % ROUND) / ROUND;
            BlockPos middle = v.town.creepy.spot("middle", 3, 0, 3);
            him.setPos(middle.getX() + 0.5 + Math.cos(a) * 1.1, middle.getY(), middle.getZ() + 0.5 + Math.sin(a) * 1.1);
            Oddfolk.turn(him, (t % SPIN) * 360f / SPIN);
            if (level.random.nextInt(SHOUTS) != 0) continue;
            level.playSound(null, him.blockPosition(), level.random.nextBoolean() ? SoundEvents.VILLAGER_HURT : SoundEvents.VILLAGER_NO,
                    SoundSource.NEUTRAL, 2.5f, 0.45f + level.random.nextFloat() * 0.3f);
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, him.getX(), him.getY() + 2, him.getZ(), 4, 0.4, 0.2, 0.4, 0);
            for (ServerPlayer near : level.players()) {
                if (near.distanceTo(him) < 16) Oddfolk.say(near, him.getDisplayName(),
                        Component.translatable("busybusiness.creepy.feast." + level.random.nextInt(3)));
            }
        }
    }

    private static Villager him(ServerLevel level, ShopWorld.VillageEntry v, Town.Place p) {
        BlockPos at = p.spot("window", 5, 0, 1);
        Optional<Villager> there = Presence.only(level.getEntitiesOfClass(Villager.class,
                new net.minecraft.world.phys.AABB(at).inflate(16), x -> x.isAlive() && Oddfolk.is(x, "creepy")), at);
        if (there.isPresent()) {
            HIM.put(v.bell, there.get().getUUID());
            return there.get();
        }
        Villager mc = Oddfolk.stand(level, null, "creepy", Component.translatable("busybusiness.creepy.name"),
                at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        mc.getPersistentData().putLong(Oddfolk.TAG + "_bell", v.bell.asLong());
        HIM.put(v.bell, mc.getUUID());
        return mc;
    }

    /** Whom he keeps in the cellar: the one given up for lost, or the allay. */
    private static void below(ServerLevel level, ShopWorld.VillageEntry v, House h, Town.Place p) {
        if (h.secret != Secret.LOST && h.secret != Secret.GARDEN) return;
        BlockPos at = cage(p);
        Optional<Entity> there = Presence.only(level.getEntitiesOfClass(Entity.class, new net.minecraft.world.phys.AABB(at).inflate(16),
                x -> x.isAlive() && (Oddfolk.is(x, "prisoner") || Oddfolk.is(x, "allay"))), at);
        if (there.isPresent()) {
            BELOW.put(v.bell, there.get().getUUID());
            return;
        }
        Entity e;
        if (h.secret == Secret.LOST) {
            e = Oddfolk.stand(level, null, "prisoner", Component.literal(h.lost), at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        } else {
            Allay allay = EntityType.ALLAY.create(level);
            allay.setNoAi(true);
            allay.setInvulnerable(true);
            allay.getPersistentData().putString(Oddfolk.TAG, "allay");
            allay.moveTo(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 0, 0);
            level.addFreshEntity(allay);
            e = allay;
        }
        e.getPersistentData().putLong(Oddfolk.TAG + "_bell", v.bell.asLong());
        BELOW.put(v.bell, e.getUUID());
    }

    /** Going in smells; and while he is awake he sees whoever is in his house. */
    private static void visitors(ServerLevel level, ShopWorld.VillageEntry v, Town.Place p, Villager him) {
        BoundingBox all = box(p);
        for (ServerPlayer player : level.players()) {
            String key = v.bell.asLong() + "/" + player.getUUID();
            if (player.isSpectator() || !all.isInside(player.blockPosition())) {
                INSIDE.remove(key);
                INSIDE.remove(key + "/seen");
                continue;
            }
            if (INSIDE.add(key)) player.displayClientMessage(Component.translatable("busybusiness.creepy.smell"), true);
            level.sendParticles(player, ParticleTypes.MYCELIUM, false, player.getX(), player.getY() + 1, player.getZ(), 12, 1.5, 0.8, 1.5, 0);
            if (!him.isSleeping() && Crimes.counts(player) && player.blockPosition().getY() >= p.spot("window", 5, 0, 1).getY()
                    && him.hasLineOfSight(player) && INSIDE.add(key + "/seen")) {
                Oddfolk.say(player, him.getDisplayName(), Component.translatable("busybusiness.creepy.shouts"));
                level.playSound(null, him.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 2f, 0.5f);
                Crimes.caught(level, player, v, Crime.BREAK_IN);
            }
        }
    }

    /** Each day: the papers, the forger's wares, or what the allay brought in the night. */
    private static void cellar(ServerLevel level, ShopWorld.VillageEntry v, House h, Town.Place p, int today) {
        switch (h.secret) {
            case ARCHIVE -> {
                if (level.getBlockEntity(barrel(p)) instanceof BarrelBlockEntity b) {
                    // Written afresh, with what is true today; whatever else somebody left there stays.
                    for (int i = 0; i < b.getContainerSize(); i++) {
                        if (b.getItem(i).is(ModContent.FOLDER.get())) b.setItem(i, ItemStack.EMPTY);
                    }
                    List<ItemStack> papers = folders(v);
                    for (int i = 0, n = 0; i < b.getContainerSize() && n < papers.size(); i++) {
                        if (b.getItem(i).isEmpty()) b.setItem(i, papers.get(n++));
                    }
                }
            }
            case FORGER -> {
                if (level.getBlockEntity(barrel(p)) instanceof BarrelBlockEntity b && b.isEmpty()
                        && (h.day < 0 || today % RESTOCK == 0)) {
                    b.setItem(0, new ItemStack(ModContent.FAKE_SEAL.get(), 2));
                    b.setItem(1, new ItemStack(ModContent.FAKE_PASS.get()));
                    b.setItem(2, new ItemStack(ModContent.FAKE_EMERALD.get(), 16));
                    b.setItem(9, new ItemStack(Items.PAPER, 12));
                    b.setItem(10, new ItemStack(Items.INK_SAC, 4));
                }
            }
            case GARDEN -> {
                var random = level.getRandom();
                if (h.hoard.values().stream().mapToInt(i -> i).sum() >= HOARD || random.nextDouble() >= BRINGS) return;
                List<Shop> shops = v.village.shops().stream().filter(s -> v.life.stores().all().stream()
                        .anyMatch(l -> l.id().equals(s.id())) && !s.storedGoods().isEmpty()).toList();
                if (shops.isEmpty()) return;
                Shop shop = shops.get(random.nextInt(shops.size()));
                List<String> goods = shop.storedGoods().stream().filter(g -> shop.stockOf(g) > 0).sorted().toList();
                if (goods.isEmpty()) return;
                String good = goods.get(random.nextInt(goods.size()));
                int n = shop.remove(good, Math.min(shop.stockOf(good), 1 + random.nextInt(3)));
                if (n > 0) h.hoard.merge(shop.id() + "|" + good, n, Integer::sum);
            }
            case LOST -> { }
        }
    }

    // ---------------------------------------------------------------- his papers

    /** What he has written, all of it true: the thieves nobody caught first, and then the poorest and the hungry. */
    private static List<ItemStack> folders(ShopWorld.VillageEntry v) {
        List<Person> who = new ArrayList<>(v.life.people().stream().filter(p -> !p.isChild()).toList());
        who.sort(java.util.Comparator.comparing((Person p) -> !v.life.justice().isThief(p.id()))
                .thenComparing(p -> -p.hunger())
                .thenComparingLong(p -> v.village.villager(p.id()).map(x -> x.purse()).orElse(0L)));
        return who.stream().limit(FOLDERS).map(p -> folder(v, p)).toList();
    }

    private static ItemStack folder(ShopWorld.VillageEntry v, Person p) {
        ItemStack s = new ItemStack(ModContent.FOLDER.get());
        s.set(DataComponents.CUSTOM_NAME, Component.translatable("busybusiness.folder.of", p.name()));
        List<Component> lines = new ArrayList<>();
        for (Justice.Theft t : v.life.justice().unsolved(p.id()).stream().limit(4).toList()) {
            Component what = t.good() == null ? Component.literal(Money.format(t.cents()))
                    : Component.literal(t.units() + " ").append(PageData.goodName(t.good()));
            Component from = v.life.stores().all().stream().filter(l -> l.id().equals(t.shop())).findFirst()
                    .map(l -> Neighbours.nameOf(v, l)).orElse(Component.translatable("busybusiness.folder.a_shop"));
            lines.add(Component.translatable("busybusiness.folder.stole", what, from));
        }
        if (p.hunger() > 0) lines.add(Component.translatable("busybusiness.folder.hungry", p.hunger()));
        lines.add(Component.translatable("busybusiness.folder.purse",
                Money.format(v.village.villager(p.id()).map(x -> x.purse()).orElse(0L))));
        s.set(DataComponents.LORE, new ItemLore(lines));
        CompoundTag tag = new CompoundTag();
        tag.putUUID(FOLDER, p.id());
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return s;
    }

    private static Optional<UUID> about(ItemStack s) {
        if (!s.is(ModContent.FOLDER.get()) || !s.has(DataComponents.CUSTOM_DATA)) return Optional.empty();
        CompoundTag t = s.get(DataComponents.CUSTOM_DATA).copyTag();
        return t.hasUUID(FOLDER) ? Optional.of(t.getUUID(FOLDER)) : Optional.empty();
    }

    /** Showing somebody their own papers: the thief is given away, or pays for silence. */
    static boolean useFolder(ServerLevel level, ServerPlayer player, Villager mc) {
        Optional<UUID> who = about(player.getMainHandItem());
        if (who.isEmpty()) return false;
        Optional<ShopWorld.VillageEntry> v = Reputation.villageOf(level, mc.getUUID());
        if (v.isEmpty() || !who.get().equals(mc.getUUID())) {
            player.displayClientMessage(Component.translatable("busybusiness.folder.not_theirs"), true);
        } else if (!v.get().life.justice().isThief(mc.getUUID())) {
            Oddfolk.say(player, mc.getDisplayName(), Component.translatable("busybusiness.folder.clean"));
        } else {
            Oddfolk.say(player, mc.getDisplayName(), Component.translatable("busybusiness.folder.begs"));
            Oddfolk.options(player, List.of(
                    Oddfolk.option(COMMAND + " tell " + mc.getUUID(), Component.translatable("busybusiness.folder.tell"),
                            Component.translatable("busybusiness.folder.tell.hint")),
                    Oddfolk.option(COMMAND + " hush " + mc.getUUID(), Component.translatable("busybusiness.folder.hush"),
                            Component.translatable("busybusiness.folder.hush.hint"))));
        }
        return true;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND).then(Commands.argument("what", StringArgumentType.word())
                .then(Commands.argument("who", StringArgumentType.word()).executes(ctx -> settle(
                        ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "what"),
                        StringArgumentType.getString(ctx, "who"))))));
    }

    /** Public for the game tests. */
    public static int settle(ServerPlayer player, String what, String who) {
        ServerLevel level = player.serverLevel();
        ItemStack hand = player.getMainHandItem();
        UUID id = about(hand).filter(x -> x.toString().equals(who)).orElse(null);
        if (id == null || !(level.getEntity(id) instanceof Villager mc) || mc.distanceTo(player) > 8) return 0;
        ShopWorld.VillageEntry v = Reputation.villageOf(level, id).orElse(null);
        if (v == null || !v.life.justice().isThief(id)) return 0;
        if ("tell".equals(what)) {
            List<UUID> robbed = v.life.justice().unsolved(id).stream().map(Justice.Theft::shop).distinct().toList();
            Crimes.catchThief(level, player, v, mc);
            v.life.stores().all().stream().filter(s -> robbed.contains(s.id()) && s.keeper() != null)
                    .forEach(s -> v.life.standing().touch(player.getUUID(), s.keeper(), GRATEFUL));
        } else {
            int emeralds = (int) (v.village.takeFromPurse(id, HUSH_MONEY) / Money.SCALE);
            if (emeralds > 0) Oddfolk.give(player, new ItemStack(Items.EMERALD, emeralds));
            v.life.standing().touch(player.getUUID(), id, HUSH);
            player.sendSystemMessage(Component.translatable("busybusiness.folder.hushed", mc.getDisplayName(), emeralds));
        }
        hand.shrink(1);
        ShopWorld.get(level).setDirty();
        return 1;
    }

    // ---------------------------------------------------------------- talking, and the truth

    static void talk(ServerLevel level, ServerPlayer player, Entity target, String kind) {
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(target.getPersistentData().getLong(Oddfolk.TAG + "_bell")));
        House h = v == null ? null : world.odd.houses.get(String.valueOf(v.bell.asLong()));
        if (h == null || v.life == null || h.solved) return;
        switch (kind) {
            case "prisoner" -> free(level, world, v, h, player, target);
            case "allay" -> letGo(level, world, v, h, player, target);
            default -> Oddfolk.say(player, target.getDisplayName(), Component.translatable("busybusiness.creepy.says"));
        }
    }

    /** The one given up for lost goes back to the village, which learns the truth. */
    private static void free(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, House h, ServerPlayer player, Entity prisoner) {
        Oddfolk.say(player, Component.literal(h.lost), Component.translatable("busybusiness.creepy.freed"));
        Oddfolk.vanish(level, prisoner);
        UUID id = v.life.comesBack(ShopService.today(v), h.lost, new Random(level.getRandom().nextLong()));
        BlockPos out = CustomerVisits.standable(level, v.town.creepy.spot("out", 2, 0, -2));
        if (Lives.create(level, id, out == null ? v.bell.north(2) : out) == null) {
            v.moves.put(id, new Lives.Move(Lives.Move.Kind.ARRIVE, ShopService.today(v)));
        }
        for (Person p : v.life.people()) if (!p.isChild()) v.life.standing().touch(player.getUUID(), p.id(), FAVOUR);
        player.sendSystemMessage(Component.translatable("busybusiness.creepy.truth.lost", h.lost));
        solve(level, world, v, h);
    }

    /** The allay flies off, and what it brought goes back to its stores. */
    private static void letGo(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, House h, ServerPlayer player, Entity allay) {
        level.playSound(null, allay.blockPosition(), SoundEvents.ALLAY_ITEM_GIVEN, SoundSource.NEUTRAL, 2f, 1f);
        level.sendParticles(ParticleTypes.END_ROD, allay.getX(), allay.getY(), allay.getZ(), 20, 0.4, 0.4, 0.4, 0.05);
        allay.discard();
        int units = 0;
        Set<UUID> thankful = new HashSet<>();
        for (var e : h.hoard.entrySet()) {
            String[] k = e.getKey().split("\\|", 2);
            for (var s : v.life.stores().all()) {
                if (!s.id().toString().equals(k[0])) continue;
                s.shop().stock(k[1], e.getValue());
                units += e.getValue();
                if (s.keeper() != null) thankful.add(s.keeper());
            }
        }
        thankful.forEach(id -> v.life.standing().touch(player.getUUID(), id, GRATEFUL));
        h.hoard.clear();
        player.sendSystemMessage(Component.translatable("busybusiness.creepy.truth.garden", units, thankful.size()));
        solve(level, world, v, h);
    }

    /** He is gone before anybody comes for him: the house stays, empty. */
    private static void solve(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, House h) {
        h.solved = true;
        UUID him = HIM.remove(v.bell);
        if (him != null && level.getEntity(him) != null) Oddfolk.vanish(level, level.getEntity(him));
        BELOW.remove(v.bell);
        world.setDirty();
    }
}
