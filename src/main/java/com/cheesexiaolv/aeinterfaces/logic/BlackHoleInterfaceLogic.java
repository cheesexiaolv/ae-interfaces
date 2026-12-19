package com.cheesexiaolv.aeinterfaces.logic;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import appeng.core.definitions.AEBlocks;
import appeng.helpers.InterfaceLogic;
import appeng.helpers.InterfaceLogicHost;
import appeng.helpers.externalstorage.GenericStackInv;
import com.cheesexiaolv.aeinterfaces.init.ModBlocks;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * ME 黑洞接口逻辑：36 格（2 页×18 格），每槽可存放与配置 {@value BlackHoleConfigInv#SLOT_CAPACITY} 个物品/mB，
 * 完整支持原版 ME 接口全部功能、升级卡及第三方 {@code InterfaceLogic} Mixin。
 */
public class BlackHoleInterfaceLogic extends InterfaceLogic {

    public static final int SLOT_COUNT = 36;

    public BlackHoleInterfaceLogic(IManagedGridNode gridNode, InterfaceLogicHost host) {
        super(gridNode, host, AEBlocks.INTERFACE.asItem(), SLOT_COUNT);

        int upgradeSlots = Math.max(4, this.getUpgrades().size());
        CompatInterfaceUpgradeInventory compatUpgrades = new CompatInterfaceUpgradeInventory(
                ModBlocks.BLACK_HOLE_INTERFACE.get().asItem(),
                upgradeSlots,
                () -> InterfaceLogicReflect.onUpgradesChanged(this));
        InterfaceLogicReflect.setUpgrades(this, compatUpgrades);

        BlackHoleConfigInv config = new BlackHoleConfigInv(
                null,
                GenericStackInv.Mode.CONFIG_STACKS,
                SLOT_COUNT,
                () -> InterfaceLogicReflect.onConfigRowChanged(this));
        config.useRegisteredCapacities();
        InterfaceLogicReflect.setConfig(this, config);

        BlackHoleConfigInv storage = new BlackHoleConfigInv(
                (slot, key) -> InterfaceLogicReflect.isAllowedInStorageSlot(this, slot, key),
                GenericStackInv.Mode.STORAGE,
                SLOT_COUNT,
                () -> InterfaceLogicReflect.onStorageChanged(this));
        storage.useRegisteredCapacities();
        InterfaceLogicReflect.setStorage(this, storage);
    }

    @Override
    public void addDrops(List<ItemStack> drops) {
        // 拆方块时优先将巨量缓存退回 ME 网络，避免超过 AEItemKey#addDrops 的 1000 组上限而被吞物品
        IGrid grid = this.mainNode.getGrid();
        if (grid != null && this.mainNode.isActive()) {
            MEStorage networkInv = grid.getStorageService().getInventory();
            IEnergyService energySrc = grid.getEnergyService();
            GenericStackInv storage = this.getStorage();
            for (int i = 0; i < storage.size(); i++) {
                GenericStack stack = storage.getStack(i);
                if (stack != null && stack.amount() > 0L) {
                    long inserted = StorageHelper.poweredInsert(
                            energySrc, networkInv, stack.what(), stack.amount(), this.interfaceRequestSource);
                    if (inserted > 0L) {
                        storage.extract(i, stack.what(), inserted, Actionable.MODULATE);
                    }
                }
            }
        }
        super.addDrops(drops);
    }
}
