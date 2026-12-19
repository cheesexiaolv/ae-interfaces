package com.cheesexiaolv.aeinterfaces.blockentity;

import appeng.blockentity.misc.InterfaceBlockEntity;
import appeng.helpers.InterfaceLogic;
import appeng.menu.ISubMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuHostLocator;
import com.cheesexiaolv.aeinterfaces.init.ModBlockEntities;
import com.cheesexiaolv.aeinterfaces.init.ModBlocks;
import com.cheesexiaolv.aeinterfaces.logic.StockInterfaceLogic;
import com.cheesexiaolv.aeinterfaces.menu.StockInterfaceMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * ME 库存接口方块实体。
 */
public class StockInterfaceBlockEntity extends InterfaceBlockEntity {

    public StockInterfaceBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.STOCK_INTERFACE.get(), pos, blockState);
    }

    @Override
    protected InterfaceLogic createLogic() {
        return new StockInterfaceLogic(this.getMainNode(), this);
    }

    @Override
    public void openMenu(Player player, MenuHostLocator locator) {
        MenuOpener.open(StockInterfaceMenu.TYPE, player, locator);
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        MenuOpener.returnTo(StockInterfaceMenu.TYPE, player, subMenu.getLocator());
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(ModBlocks.STOCK_INTERFACE.get());
    }
}
