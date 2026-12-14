package com.toprakeker.unstableweapons.menu;

import com.toprakeker.unstableweapons.common.menu.Click;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * A vanilla 9xN chest screen (any client can show it) backed by a server-side inventory, where nothing ever moves:
 * every slot action (pickup, shift-click, number keys, drop, drag, double-click collect, creative clone) is dropped
 * before vanilla handles it, and plain / shift left / right clicks on a menu slot are passed to {@link Menus}. The
 * network handler then sees no change on the server and sends the client's predicted stacks back to the real ones.
 */
public final class MenuScreenHandler extends GenericContainerScreenHandler {

    private final int menuSize;

    MenuScreenHandler(int syncId, PlayerInventory playerInv, SimpleInventory inv, int rows) {
        super(type(rows), syncId, playerInv, inv, rows);
        this.menuSize = rows * 9;
    }

    static ScreenHandlerType<GenericContainerScreenHandler> type(int rows) {
        return switch (rows) {
            case 1 -> ScreenHandlerType.GENERIC_9X1;
            case 2 -> ScreenHandlerType.GENERIC_9X2;
            case 3 -> ScreenHandlerType.GENERIC_9X3;
            case 4 -> ScreenHandlerType.GENERIC_9X4;
            case 5 -> ScreenHandlerType.GENERIC_9X5;
            default -> ScreenHandlerType.GENERIC_9X6;
        };
    }

    public int menuSize() {
        return menuSize;
    }

    @Override
    public void onSlotClick(int slot, int button, SlotActionType action, PlayerEntity player) {
        if (!(player instanceof ServerPlayerEntity sp)) return;
        if (slot < 0 || slot >= menuSize) return; // own inventory, outside the window, drag start/end: ignored
        Click c = switch (action) {
            case PICKUP -> Click.of(0, button);
            case QUICK_MOVE -> Click.of(1, button);
            default -> Click.OTHER;
        };
        Menus.clicked(sp, this, slot, c);
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canInsertIntoSlot(ItemStack stack, Slot slot) {
        return false;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return true;
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        if (player instanceof ServerPlayerEntity sp) Menus.closed(sp, this);
    }
}
