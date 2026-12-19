package com.cheesexiaolv.aeinterfaces.logic;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import appeng.api.storage.AEKeySlotFilter;
import appeng.helpers.externalstorage.GenericStackInv;
import appeng.util.ConfigInventory;
import org.jetbrains.annotations.Nullable;

/**
 * 每槽容量为 {@link Integer#MAX_VALUE}（2,147,483,647）的 {@link ConfigInventory}。
 *
 * <p>为什么取 {@code Integer.MAX_VALUE} 而不是 {@code Long.MAX_VALUE}：
 * <ul>
 *   <li>AE2 {@code InterfaceLogic#updateStorage} 会把计划量强转为 {@code (int)}；</li>
 *   <li>AE2 {@code SetStockAmountMenu} 的数量输入与同步字段是 {@code int}；</li>
 *   <li>NeoForge {@code IItemHandler#getSlotLimit} 与 {@code IFluidHandler#getTankCapacity} 均为 {@code int}。</li>
 * </ul>
 * 同时覆写 {@link #getMaxAmount(AEKey)} 忽略 {@code itemKey.getMaxStackSize()}，
 * 避免自动化识别或原版逻辑把每槽上限卡回 64。
 */
public class BlackHoleConfigInv extends ConfigInventory {

    public static final long SLOT_CAPACITY = Integer.MAX_VALUE;

    public BlackHoleConfigInv(@Nullable AEKeySlotFilter slotFilter,
                              GenericStackInv.Mode mode,
                              int size,
                              @Nullable Runnable listener) {
        super(AEKeyTypes.getAll(), slotFilter, mode, size, listener, true);
    }

    @Override
    public void useRegisteredCapacities() {
        for (AEKeyType type : AEKeyTypes.getAll()) {
            this.setCapacity(type, SLOT_CAPACITY);
        }
    }

    @Override
    public long getCapacity(AEKeyType space) {
        return SLOT_CAPACITY;
    }

    @Override
    public long getMaxAmount(AEKey key) {
        return this.getCapacity(key.getType());
    }

    @Override
    public long insert(int slot, AEKey what, long amount, Actionable mode) {
        if (what == null || amount <= 0L) {
            return 0L;
        }
        // 防止外部调用方传入 Long.MAX_VALUE 时父类 currentAmount + amount 发生 long 溢出变负
        long current = this.getKey(slot) != null && this.getKey(slot).equals(what) ? this.getAmount(slot) : 0L;
        long space = Math.max(0L, this.getMaxAmount(what) - current);
        if (space <= 0L) {
            return 0L;
        }
        return super.insert(slot, what, Math.min(amount, space), mode);
    }
}
