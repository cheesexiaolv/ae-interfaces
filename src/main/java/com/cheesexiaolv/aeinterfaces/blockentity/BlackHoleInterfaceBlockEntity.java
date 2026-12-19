package com.cheesexiaolv.aeinterfaces.blockentity;

import appeng.blockentity.misc.InterfaceBlockEntity;
import appeng.helpers.InterfaceLogic;
import com.cheesexiaolv.aeinterfaces.init.ModBlockEntities;
import com.cheesexiaolv.aeinterfaces.init.ModBlocks;
import com.cheesexiaolv.aeinterfaces.logic.BlackHoleInterfaceLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * ME 黑洞接口方块实体。复用原版 {@link InterfaceBlockEntity} 的菜单与网络能力，保证与原版界面/Mixin 兼容。
 */
public class BlackHoleInterfaceBlockEntity extends InterfaceBlockEntity {

    public BlackHoleInterfaceBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.BLACK_HOLE_INTERFACE.get(), pos, blockState);
    }

    @Override
    protected InterfaceLogic createLogic() {
        return new BlackHoleInterfaceLogic(this.getMainNode(), this);
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(ModBlocks.BLACK_HOLE_INTERFACE.get());
    }
}
