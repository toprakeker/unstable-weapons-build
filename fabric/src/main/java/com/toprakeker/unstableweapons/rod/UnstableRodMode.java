package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.rod.RodBook;
import com.toprakeker.unstableweapons.common.rod.RodTarget;
import com.toprakeker.unstableweapons.common.rod.RodUses;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.NbtMaps;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.FireResult;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;

/**
 * Unstable rod mode (default): every weapon rod owns its own bobber, a player can have many rods armed at once.
 * <ul>
 *   <li>Cast (rod not armed): a vanilla cast; the bobber is tagged with the rod and detached from the player's single
 *   vanilla hook slot, so casting the next rod does not reel or discard it. The rod's target is the block the
 *   player LOOKED AT when casting (server raycast from the eye, global rod.aimRange blocks, first non-air block,
 *   chunks loaded on the way); only when nothing is hit it is where the bobber comes to rest. Saved in the
 *   {@link RodBook} entry (ArsenalState section "rods") and mirrored into the rod's item data; the bobber stays out
 *   as the visible "armed" marker.</li>
 *   <li>Use again (rod armed): the rod's weapon fires at ITS bobber (hooked entity: at that entity), the bobber goes,
 *   one use is spent; the rod breaks after its last use (durability 1-64, infinite rods never break).</li>
 *   <li>The armed target is data: it survives death, logout and restarts. The bobber entity itself is only the
 *   visible marker (vanilla bobbers are never saved and vanish when the owner lets go of every rod, dies, leaves
 *   or walks 32+ blocks away; UnstableBobberMixin lifts vanilla's "a fishing rod in hand" rule for them); it is
 *   re-spawned at the saved spot whenever the owner is back near it. /oconfig rod glow makes them glow.</li>
 * </ul>
 */
public final class UnstableRodMode implements RodMode {

    public static final String ID = "unstable";
    public static final String BOBBER_TAG = "uw_unstable_bobber";
    /** Flights longer than this freeze where the bobber is. */
    private static final int MAX_FLIGHT_TICKS = 200;
    /** The owner must be this close (blocks) for a marker bobber to be re-spawned (vanilla drops it beyond 32). */
    private static final double VISUAL_RANGE = 30.0;

    private final RodBook book = new RodBook();
    private final Map<String, FishingBobberEntity> visuals = new HashMap<>();
    private final Map<String, Integer> visualOwner = new HashMap<>();
    private final Map<String, Integer> flight = new HashMap<>();
    private MinecraftServer server;
    private int ticks;

    @Override
    public String id() {
        return ID;
    }

    public RodBook book() {
        return book;
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onServerStarted(MinecraftServer server) {
        this.server = server;
        visuals.clear();
        visualOwner.clear();
        flight.clear();
        int bad = book.load(NbtMaps.fromNbt(ArsenalState.get(server).section(ArsenalState.SECTION_RODS)));
        UnstableWeapons.LOG.info("unstable rods: {} armed rod(s) restored{}", book.size(), bad > 0 ? ", " + bad + " unreadable skipped" : "");
    }

    @Override
    public void onServerStopping(MinecraftServer server) {
        save();
        for (FishingBobberEntity b : visuals.values()) if (!b.isRemoved()) b.discard();
        visuals.clear();
        this.server = null;
    }

    private void save() {
        if (server == null) return;
        ArsenalState state = ArsenalState.get(server);
        NbtMaps.replace(state.section(ArsenalState.SECTION_RODS), book.toMap());
        state.markDirty();
    }

    // ------------------------------------------------------------------ clicks

    @Override
    public ActionResult onUse(RodUse u) {
        if (server == null) server = u.world().getServer();
        ServerPlayerEntity player = u.player();
        ArsenalState state = ArsenalState.get(server);
        String rodId = u.itemUuid();
        boolean infinite = RodItems.infinite(u.data());
        if (!infinite && (state.isBurned(rodId) || book.usesLeft(rodId, RodItems.uses(u.data())) <= 0)) {
            // used up (also a dupe of a used-up rod): it just breaks
            disarmQuietly(rodId);
            VanillaRodMode.destroy(player, u.hand(), u.stack());
            return ActionResult.SUCCESS;
        }
        ArmedRod armed = book.get(rodId);
        if (armed == null) armed = fromItem(u, player);
        if (armed != null) {
            fire(armed, player, u.stack(), u.hand());
            RodHandler.firedIfKept(player, u.hand(), rodId);
            return ActionResult.SUCCESS;
        }
        return cast(u, player);
    }

    /** Fallback when the server lost the entry but the rod still carries its bobber position. */
    private ArmedRod fromItem(RodUse u, ServerPlayerEntity player) {
        NbtCompound d = u.data();
        if (Nbt.string(d, ArsenalIds.ITEM_BOBBER_DIM).isEmpty()) return null;
        ArmedRod r = book.arm(u.itemUuid(), player.getUuidAsString(), player.getName().getString(), u.weapon().id(),
                Nbt.string(d, ArsenalIds.ITEM_BOBBER_DIM, "minecraft:overworld"), Nbt.decimal(d, ArsenalIds.ITEM_BOBBER_X, 0),
                Nbt.decimal(d, ArsenalIds.ITEM_BOBBER_Y, 0), Nbt.decimal(d, ArsenalIds.ITEM_BOBBER_Z, 0));
        if (Nbt.integer(d, ArsenalIds.ITEM_AIM_Y).isPresent()) {
            r.aim(Nbt.string(d, ArsenalIds.ITEM_AIM_DIM, r.dim()), new int[] {Nbt.integer(d, ArsenalIds.ITEM_AIM_X, 0),
                    Nbt.integer(d, ArsenalIds.ITEM_AIM_Y, 0), Nbt.integer(d, ArsenalIds.ITEM_AIM_Z, 0)});
        }
        r.land();
        return r;
    }

    private ActionResult cast(RodUse u, ServerPlayerEntity player) {
        int[] aim = lookedAt(player, u.world()); // before the cast: where the player looks right now
        FishingBobberEntity prev = player.fishHook;
        if (prev != null) {
            // our other rods' bobbers stay out; a plain rod's bobber goes (one vanilla bobber per player)
            if (!prev.getCommandTags().contains(BOBBER_TAG)) prev.discard();
            player.fishHook = null;
        }
        ActionResult r = Entities.use(Items.FISHING_ROD, u.world(), player, u.hand()); // vanilla cast: sound, stats, lure/luck
        FishingBobberEntity hook = player.fishHook;
        if (hook == null) return r;
        player.fishHook = null; // detached: the next cast (any rod) starts a fresh bobber
        mark(hook);
        ArmedRod a = book.arm(u.itemUuid(), player.getUuidAsString(), player.getName().getString(), u.weapon().id(),
                dimId(u.world()), hook.getX(), hook.getY(), hook.getZ());
        a.aim(dimId(u.world()), aim);
        if (aim != null) {
            ItemData.edit(u.stack(), d -> RodUnstableData.putAim(d, a));
            UnstableWeapons.LOG.info("unstable rod {} ({}) aimed at {} {} {} by {}", a.id(), a.weapon(), aim[0], aim[1], aim[2],
                    player.getName().getString());
        }
        visuals.put(a.id(), hook);
        visualOwner.put(a.id(), player.getId());
        flight.put(a.id(), 0);
        save();
        return ActionResult.SUCCESS;
    }

    /** Most chunks one cast may load while looking for its target (each far unloaded chunk is a sync load). */
    private static final int MAX_CHUNK_LOADS = 24;

    /** The block the player looks at (eye ray, first non-air block within rod.aimRange), or null. */
    static int[] lookedAt(ServerPlayerEntity player, ServerWorld world) {
        var g = UnstableWeapons.get().config().global();
        int range = g.schema().get("rod.aimRange") != null ? g.getInt("rod.aimRange") : 512;
        if (range <= 0) return null;
        Vec3d eye = player.getEyePos();
        Vec3d dir = player.getRotationVec(1.0f);
        java.util.Set<Long> ready = new java.util.HashSet<>();
        int[] loads = {0};
        BlockPos.Mutable m = new BlockPos.Mutable();
        return com.toprakeker.unstableweapons.common.rod.RodAim.trace(eye.x, eye.y, eye.z, dir.x, dir.y, dir.z, range,
                world.getBottomY(), world.getTopYInclusive(), (x, y, z) -> {
                    long key = ChunkPos.toLong(x >> 4, z >> 4);
                    if (!ready.contains(key)) {
                        if (!world.isChunkLoaded(key)) {
                            if (loads[0]++ >= MAX_CHUNK_LOADS) return com.toprakeker.unstableweapons.common.rod.RodAim.Cell.UNKNOWN;
                            world.getChunk(x >> 4, z >> 4); // loads (or generates) it
                        }
                        ready.add(key);
                    }
                    return world.getBlockState(m.set(x, y, z)).isAir()
                            ? com.toprakeker.unstableweapons.common.rod.RodAim.Cell.AIR
                            : com.toprakeker.unstableweapons.common.rod.RodAim.Cell.SOLID;
                });
    }

    private static void mark(FishingBobberEntity b) {
        b.addCommandTag(BOBBER_TAG);
        b.setGlowing(glow());
    }

    /** /oconfig rod glow: armed bobbers glow (off by default, glowing shows through walls to everyone). */
    private static boolean glow() {
        var g = UnstableWeapons.get().config().global();
        return g.schema().get("rod.glow") != null && g.getBool("rod.glow");
    }

    // ------------------------------------------------------------------ firing

    /**
     * Fires an armed rod at its bobber and disarms it. {@code stack}/{@code hand} = the rod in the user's hand (uses
     * are spent, it may break); null for /orbital rods fire (no item involved).
     */
    public FireResult fire(ArmedRod armed, Entity shooter, ItemStack stack, Hand hand) {
        String rodId = armed.id();
        FishingBobberEntity vis = visuals.remove(rodId);
        visualOwner.remove(rodId);
        flight.remove(rodId);
        if (vis != null && !vis.isRemoved()) {
            follow(armed, vis);
            vis.discard();
        }
        book.disarm(rodId);
        String targetDim = armed.hasAim() && armed.aimDim() != null ? armed.aimDim() : armed.dim();
        ServerWorld world = server.getWorld(RegistryKey.of(RegistryKeys.WORLD, Identifier.of(targetDim)));
        Weapon weapon = UnstableWeapons.get().weapons().get(armed.weapon());
        ServerPlayerEntity player = shooter instanceof ServerPlayerEntity p ? p : null;
        FireResult result;
        if (world == null || weapon == null) {
            result = FireResult.fail(world == null ? "Dimension " + armed.dim() + " is not loaded" : "Unknown weapon " + armed.weapon());
        } else {
            NbtCompound data = stack != null ? ItemData.read(stack) : new NbtCompound();
            BlockPos block;
            Vec3d point;
            Entity hooked = armed.hooked() != null ? findEntity(armed.hooked()) : null;
            if (hooked != null && hooked.isAlive()) data.putString(ArsenalIds.ITEM_HOOKED, hooked.getUuidAsString());
            if (armed.hasAim()) { // the block the caster looked at (the hooked entity stays the victim of mafia / thorns)
                int[] a = armed.aimBlock();
                block = new BlockPos(a[0], a[1], a[2]);
                point = FireRequest.topCentre(block);
            } else if (hooked != null && hooked.isAlive() && hooked.getEntityWorld() == world) {
                block = hooked.getBlockPos().down();
                point = new Vec3d(hooked.getX(), hooked.getY(), hooked.getZ());
                data.putString(ArsenalIds.ITEM_HOOKED, hooked.getUuidAsString());
            } else {
                int by = RodTarget.blockY(armed.x(), armed.y(), armed.z(), world.getBottomY(),
                        (x, y, z) -> world.getBlockState(new BlockPos(x, y, z)).isAir());
                block = new BlockPos((int) Math.floor(armed.x()), by, (int) Math.floor(armed.z()));
                point = new Vec3d(armed.x(), by + 1.0, armed.z());
            }
            var weapons = UnstableWeapons.get().weapons();
            result = weapons.fire(weapon, new FireRequest(world, block, point, shooter, weapons.settingsFor(weapon, data),
                    data, FireRequest.Source.ROD));
            String name = weapon.info().displayName();
            if (stack != null && player != null) {
                spend(player, stack, hand, rodId, name, block, result);
            } else if (stack == null && armed.owner() != null) {
                // fired without the item (/orbital rods fire): the owner's rod is used up all the same
                ServerPlayerEntity owner = server.getPlayerManager().getPlayer(UUID.fromString(armed.owner()));
                ItemStack rod = RodItems.find(owner, rodId);
                if (rod != null) spendElsewhere(owner, rod, rodId);
                if (player != null) feedback(player, Text.literal(name + " fired at " + block.toShortString()).formatted(Formatting.GOLD));
            } else if (player != null) {
                feedback(player, Text.literal(name + " fired at " + block.toShortString()).formatted(Formatting.GOLD));
            }
        }
        save();
        return result;
    }

    private void spend(ServerPlayerEntity player, ItemStack stack, Hand hand, String rodId, String name, BlockPos block,
                       FireResult result) {
        NbtCompound d = ItemData.read(stack);
        boolean infinite = RodItems.infinite(d);
        RodUses.AfterFire after = RodUses.afterFire(book.usesLeft(rodId, RodItems.uses(d)), infinite);
        ItemData.edit(stack, RodUnstableData::clearBobber);
        String where = " at " + block.toShortString();
        if (after.broken()) {
            ArsenalState.get(server).burn(rodId);
            book.forgetUses(rodId);
            VanillaRodMode.destroy(player, hand, stack);
            feedback(player, Text.literal(name + " fired" + where + ", rod broke").formatted(Formatting.GOLD));
        } else {
            if (!infinite) book.setUses(rodId, after.left());
            RodItems.applyUses(stack, after.left(), infinite);
            feedback(player, Text.literal(name + " fired" + where + (infinite ? "" : ", " + after.left() + " use(s) left"))
                    .formatted(Formatting.GOLD));
        }
        if (!result.fired()) feedback(player, Text.literal(result.message()).formatted(Formatting.RED));
    }

    /** A use of a rod that is somewhere in the owner's inventory (fired by command): used up = removed at once. */
    private void spendElsewhere(ServerPlayerEntity owner, ItemStack rod, String rodId) {
        NbtCompound d = ItemData.read(rod);
        boolean infinite = RodItems.infinite(d);
        RodUses.AfterFire after = RodUses.afterFire(book.usesLeft(rodId, RodItems.uses(d)), infinite);
        ItemData.edit(rod, RodUnstableData::clearBobber);
        if (after.broken()) {
            ArsenalState.get(server).burn(rodId);
            book.forgetUses(rodId);
            RodItems.breakRod(owner, rodId);
        } else {
            if (!infinite) book.setUses(rodId, after.left());
            RodItems.applyUses(rod, after.left(), infinite);
        }
    }

    /** Removes an entry without firing (rod used up, admin clear). */
    public ArmedRod disarmQuietly(String rodId) {
        FishingBobberEntity vis = visuals.remove(rodId);
        visualOwner.remove(rodId);
        flight.remove(rodId);
        if (vis != null && !vis.isRemoved()) vis.discard();
        ArmedRod r = book.disarm(rodId);
        if (r != null) save();
        return r;
    }

    /** Admin / test: arm a rod id at a spot without an item or bobber flight. */
    public ArmedRod armVirtual(String rodId, String weapon, ServerWorld world, double x, double y, double z, ServerPlayerEntity owner) {
        ArmedRod r = book.arm(rodId, owner == null ? null : owner.getUuidAsString(), owner == null ? null : owner.getName().getString(),
                weapon, dimId(world), x, y, z);
        r.land();
        save();
        return r;
    }

    public List<ArmedRod> clear(String ownerUuid) {
        List<ArmedRod> out = new ArrayList<>();
        for (ArmedRod r : new ArrayList<>(book.all())) {
            if (ownerUuid == null || ownerUuid.equals(r.owner())) {
                disarmQuietly(r.id());
                out.add(r);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ tick: follow flights, keep markers

    @Override
    public void tick(MinecraftServer server) {
        if (this.server == null || book.size() == 0 && visuals.isEmpty()) return;
        ticks++;
        boolean dirty = false;
        for (ArmedRod r : List.copyOf(book.all())) {
            FishingBobberEntity vis = visuals.get(r.id());
            if (vis != null && vis.isRemoved()) {
                visuals.remove(r.id());
                visualOwner.remove(r.id());
                vis = null;
            }
            if (r.landed()) continue;
            if (vis == null) { // marker gone mid-flight (owner left, let go of the rod, ...): freeze here
                dirty |= landed(r);
                continue;
            }
            int t = flight.merge(r.id(), 1, Integer::sum);
            boolean rest = vis.isOnGround() || vis.isTouchingWater() || vis.getHookedEntity() != null || t >= MAX_FLIGHT_TICKS;
            Entity hooked = vis.getHookedEntity();
            if (hooked != null) r.hook(hooked.getUuidAsString());
            r.move(dimId((ServerWorld) vis.getEntityWorld()), vis.getX(), vis.getY(), vis.getZ(), false);
            if (rest) dirty |= landed(r);
        }
        if (ticks % 10 == 0) dirty |= keepMarkers();
        if (dirty) save();
    }

    private boolean landed(ArmedRod r) {
        flight.remove(r.id());
        boolean changed = r.land();
        if (!changed) return false;
        ServerPlayerEntity owner = r.owner() == null ? null : server.getPlayerManager().getPlayer(UUID.fromString(r.owner()));
        ItemStack rod = RodItems.find(owner, r.id());
        if (rod != null) ItemData.edit(rod, d -> RodUnstableData.putBobber(d, r));
        if (owner != null) {
            Weapon w = UnstableWeapons.get().weapons().get(r.weapon());
            String name = w == null ? r.weapon() : w.info().displayName();
            int[] a = r.aimBlock();
            String at = a != null ? a[0] + " " + a[1] + " " + a[2]
                    : r.blockX() + " " + (int) Math.floor(r.y()) + " " + r.blockZ();
            feedback(owner, Text.literal(name + " armed at " + at).formatted(Formatting.YELLOW));
        }
        return true;
    }

    private static void follow(ArmedRod r, FishingBobberEntity vis) {
        Entity hooked = vis.getHookedEntity();
        if (hooked != null) r.hook(hooked.getUuidAsString());
        r.move(dimId((ServerWorld) vis.getEntityWorld()), vis.getX(), vis.getY(), vis.getZ(), false);
    }

    /**
     * Re-spawns the marker bobber of every armed rod whose owner is online, alive and within 30 blocks of it
     * (UnstableBobberMixin keeps marker bobbers out even when no fishing rod is in hand).
     */
    private boolean keepMarkers() {
        boolean active = UnstableWeapons.get().rodModes().current() == this;
        for (ArmedRod r : List.copyOf(book.all())) {
            if (!r.landed()) continue; // the flying bobber is the real one
            FishingBobberEntity vis = visuals.get(r.id());
            ServerPlayerEntity owner = r.owner() == null ? null : server.getPlayerManager().getPlayer(UUID.fromString(r.owner()));
            if (vis != null) {
                boolean stale = !active || owner == null || visualOwner.getOrDefault(r.id(), -1) != owner.getId();
                if (!stale) continue; // vanilla keeps it or drops it (no rod in hand, too far); checked again later
                vis.discard();
                visuals.remove(r.id());
                visualOwner.remove(r.id());
            }
            boolean want = active && owner != null && owner.isAlive() && !owner.isRemoved()
                    && dimId(owner.getEntityWorld()).equals(r.dim())
                    && owner.squaredDistanceTo(r.x(), r.y(), r.z()) < VISUAL_RANGE * VISUAL_RANGE
                    && ((ServerWorld) owner.getEntityWorld()).isChunkLoaded(ChunkPos.toLong((int) r.blockX() >> 4, (int) r.blockZ() >> 4));
            if (want) spawnMarker(r, owner);
        }
        return false;
    }

    private void spawnMarker(ArmedRod r, ServerPlayerEntity owner) {
        ServerWorld world = (ServerWorld) owner.getEntityWorld();
        FishingBobberEntity prev = owner.fishHook;
        FishingBobberEntity b = Entities.bobber(owner, world);
        owner.fishHook = prev;
        b.refreshPositionAndAngles(r.x(), r.y(), r.z(), 0, 0);
        b.setVelocity(Vec3d.ZERO);
        mark(b);
        if (world.spawnEntity(b)) {
            owner.fishHook = prev;
            visuals.put(r.id(), b);
            visualOwner.put(r.id(), owner.getId());
        }
    }

    // ------------------------------------------------------------------ helpers

    private Entity findEntity(String uuid) {
        UUID id;
        try {
            id = UUID.fromString(uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
        for (ServerWorld w : server.getWorlds()) {
            Entity e = w.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    static String dimId(net.minecraft.world.World w) {
        return w.getRegistryKey().getValue().toString();
    }

    private void feedback(ServerPlayerEntity p, Text text) {
        if (UnstableWeapons.get().profiles().of(p).feedback()) p.sendMessage(text, true);
    }
}
