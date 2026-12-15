package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.Targeting;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

/**
 * Vanilla rod mode: one vanilla bobber per player, one-use rods.
 * <ul>
 *   <li>CAST weapons (nuke, stab, wolf, stasis; Tovek Orbital Strike): the vanilla cast happens, the crosshair
 *   block is captured and the weapon fires rod.delay later; the moment it fires the rod is removed with the
 *   vanilla break effect (reeling in before that breaks it too, the strike still lands).</li>
 *   <li>REEL weapons (wither cannon): the first click casts; the click that reels in fires at the block in the
 *   crosshair (withercannon aimRange) and breaks the rod.</li>
 *   <li>A rod whose uuid already fired (burned, also dupes of it) just breaks. Infinite rods never break.</li>
 * </ul>
 */
public final class VanillaRodMode implements RodMode {

    public static final String ID = "vanilla";

    private final Set<String> scheduled = new HashSet<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public ActionResult onUse(RodUse u) {
        ServerPlayerEntity player = u.player();
        MinecraftServer server = u.world().getServer();
        ArsenalState state = ArsenalState.get(server);
        boolean infinite = RodItems.infinite(u.data());
        if (!infinite && state.isBurned(u.itemUuid())) {
            if (u.hook() != null) u.hook().discard();
            destroy(player, u.hand(), u.stack());
            return ActionResult.SUCCESS;
        }
        WeaponInfo.Trigger trigger = u.weapon().info().trigger();
        if (trigger == WeaponInfo.Trigger.REEL) return reel(u, state, infinite);
        if (trigger != WeaponInfo.Trigger.CAST) return ActionResult.PASS;

        if (scheduled.contains(u.itemUuid())) {
            // reeling in after the cast: the rod breaks in every game mode, the strike still lands
            if (u.hook() != null) u.hook().discard();
            if (!infinite) destroy(player, u.hand(), u.stack());
            else RodHandler.firedIfKept(player, u.hand(), u.itemUuid());
            return ActionResult.SUCCESS;
        }
        BlockPos target = Targeting.lookedAtBlock(player);
        if (target == null) {
            player.sendMessage(Text.literal("No block in crosshair!").formatted(Formatting.RED), true);
            return ActionResult.FAIL;
        }
        scheduled.add(u.itemUuid());
        var world = u.world();
        Weapon weapon = u.weapon();
        int delay = (int) Math.round(UnstableWeapons.get().config().global().getDouble("rod.delay") * 20) + 1;
        java.util.UUID playerId = player.getUuid();
        UnstableWeapons.get().scheduler().after(server, delay, () -> {
            scheduled.remove(u.itemUuid());
            ServerPlayerEntity shooter = server.getPlayerManager().getPlayer(playerId);
            if (!infinite) {
                state.burn(u.itemUuid());
                if (shooter != null) RodItems.breakRod(shooter, u.itemUuid()); // single use: gone the moment it fires
            }
            var weapons = UnstableWeapons.get().weapons();
            weapons.fire(weapon, new FireRequest(world, target, FireRequest.topCentre(target), shooter,
                    weapons.settingsFor(weapon, u.data()), u.data(), FireRequest.Source.ROD));
        });
        return ActionResult.PASS; // let the vanilla cast go ahead
    }

    private ActionResult reel(RodUse u, ArsenalState state, boolean infinite) {
        if (u.hook() == null) return ActionResult.PASS; // first click: vanilla cast
        var weapons = UnstableWeapons.get().weapons();
        var settings = weapons.settingsFor(u.weapon(), u.data());
        double range = settings.schema().get("aimRange") != null ? settings.getDouble("aimRange") : Targeting.RANGE;
        BlockPos target = Targeting.lookedAtBlock(u.player(), range);
        if (target == null) {
            u.player().sendMessage(Text.literal("Target too far away or sky.").formatted(Formatting.RED), true);
            return ActionResult.SUCCESS;
        }
        u.hook().discard();
        if (!infinite) {
            state.burn(u.itemUuid());
            destroy(u.player(), u.hand(), u.stack());
        }
        weapons.fire(u.weapon(), new FireRequest(u.world(), target, FireRequest.topCentre(target), u.player(), settings,
                u.data(), FireRequest.Source.ROD));
        if (infinite) RodHandler.firedIfKept(u.player(), u.hand(), u.itemUuid());
        return ActionResult.SUCCESS;
    }

    /** Breaks the item outright (creative too) with the vanilla break sound / particles. */
    public static void destroy(ServerPlayerEntity player, Hand hand, ItemStack stack) {
        Item item = stack.getItem();
        player.setStackInHand(hand, ItemStack.EMPTY);
        player.sendEquipmentBreakStatus(item, hand == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }
}
