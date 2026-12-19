package com.cheesexiaolv.aeinterfaces.logic;

import appeng.api.inventories.InternalInventory;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEBlocks;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import appeng.util.inv.filter.IAEItemFilter;
import it.unimi.dsi.fastutil.objects.Reference2IntArrayMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;

/**
 * 兼容型 ME 接口升级槽：
 * <ul>
 *   <li>支持注册在本接口上的专属升级卡（如库存接口的反相卡）；</li>
 *   <li>同时继承一切仅注册在原版 {@link AEBlocks#INTERFACE} 上的第三方升级卡（如感应卡等 Mixin 扩展）。</li>
 * </ul>
 */
public final class CompatInterfaceUpgradeInventory extends AppEngInternalInventory
        implements InternalInventoryHost, IUpgradeInventory {

    private final Item ownMachineItem;
    @Nullable
    private final Runnable onChanged;
    @Nullable
    private Reference2IntMap<Item> installed;

    public CompatInterfaceUpgradeInventory(Item ownMachineItem, int slots, @Nullable Runnable onChanged) {
        super(null, slots, 1);
        this.ownMachineItem = ownMachineItem;
        this.onChanged = onChanged;
        this.setHost(this);
        this.setFilter(new Filter());
    }

    @Override
    public boolean isClientSide() {
        return false;
    }

    @Override
    protected boolean eventsEnabled() {
        return true;
    }

    @Override
    public ItemLike getUpgradableItem() {
        return this.ownMachineItem;
    }

    @Override
    public int getMaxInstalled(ItemLike upgradeCard) {
        return Math.max(
                Upgrades.getMaxInstallable(upgradeCard, this.ownMachineItem),
                Upgrades.getMaxInstallable(upgradeCard, AEBlocks.INTERFACE));
    }

    @Override
    public int getInstalledUpgrades(ItemLike upgradeCard) {
        if (this.installed == null) {
            this.updateUpgradeInfo();
        }
        return this.installed.getOrDefault(upgradeCard.asItem(), 0);
    }

    private void updateUpgradeInfo() {
        this.installed = new Reference2IntArrayMap<>(this.size());
        for (ItemStack is : this) {
            if (is.isEmpty()) {
                continue;
            }
            int max = this.getMaxInstalled(is.getItem());
            if (max > 0) {
                this.installed.merge(is.getItem(), 1, (a, b) -> Math.min(max, a + b));
            }
        }
    }

    @Override
    public void readFromNBT(CompoundTag data, String name, HolderLookup.Provider registries) {
        super.readFromNBT(data, name, registries);
        this.updateUpgradeInfo();
    }

    @Override
    public void saveChangedInventory(AppEngInternalInventory inv) {
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        this.installed = null;
        if (this.onChanged != null) {
            this.onChanged.run();
        }
    }

    @Override
    public void sendChangeNotification(int slot) {
        this.installed = null;
        super.sendChangeNotification(slot);
    }

    private final class Filter implements IAEItemFilter {
        @Override
        public boolean allowExtract(InternalInventory inv, int slot, int amount) {
            return true;
        }

        @Override
        public boolean allowInsert(InternalInventory inv, int slot, ItemStack itemstack) {
            Item cardItem = itemstack.getItem();
            return CompatInterfaceUpgradeInventory.this.getInstalledUpgrades(cardItem)
                    < CompatInterfaceUpgradeInventory.this.getMaxInstalled(cardItem);
        }
    }
}
