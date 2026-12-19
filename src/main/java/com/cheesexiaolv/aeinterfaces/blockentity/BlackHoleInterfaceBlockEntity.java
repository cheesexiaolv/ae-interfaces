package com.cheesexiaolv.aeinterfaces.blockentity;

import appeng.blockentity.misc.InterfaceBlockEntity;
import appeng.helpers.InterfaceLogic;
import appeng.menu.ISubMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuHostLocator;
import com.cheesexiaolv.aeinterfaces.init.ModBlockEntities;
import com.cheesexiaolv.aeinterfaces.init.ModBlocks;
import com.cheesexiaolv.aeinterfaces.logic.BlackHoleInterfaceLogic;
import com.cheesexiaolv.aeinterfaces.menu.BlackHoleInterfaceMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * ME 黑洞接口方块实体（36 格，2 页×18 格）。
 */
public class BlackHoleInterfaceBlockEntity extends InterfaceBlockEntity {

    private int page;

    public BlackHoleInterfaceBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.BLACK_HOLE_INTERFACE.get(), pos, blockState);
    }

    @Override
    protected InterfaceLogic createLogic() {
        return new BlackHoleInterfaceLogic(this.getMainNode(), this);
    }

    @Override
    public void openMenu(Player player, MenuHostLocator locator) {
        MenuOpener.open(BlackHoleInterfaceMenu.TYPE, player, locator);
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        MenuOpener.returnTo(BlackHoleInterfaceMenu.TYPE, player, subMenu.getLocator());
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(ModBlocks.BLACK_HOLE_INTERFACE.get());
    }

    public int getPage() {
        return this.page;
    }

    public void setPage(int page) {
        this.page = Math.max(0, Math.min(1, page));
    }
}
