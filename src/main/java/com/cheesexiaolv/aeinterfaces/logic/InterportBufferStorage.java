package com.cheesexiaolv.aeinterfaces.logic;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.LongConsumer;

/**
 * 跨网络 IO 端口的独立缓存区（参数化槽位数，v1 = 9）。
 *
 * <p>同时实现 {@link MEStorage}，以便在「拉（PULL）」模式下直接挂载给目标网络：
 * <strong>严格只出不进</strong>（{@link #insert} 恒返回 0），防止目标网反向白嫖。
 * 序列化优先使用 {@code AEKey#toTagGeneric}，读取时兼容旧存档的 {@code "item"} 字段。
 */
public final class InterportBufferStorage implements MEStorage {

    private final int size;
    private final AEKey[] keys;
    private final long[] keep;
    private final long[] cap;
    private final long[] buffered;
    private final Component description;
    private final LongConsumer onExternalExtract;

    public InterportBufferStorage(int size, Component description, LongConsumer onExternalExtract) {
        this.size = size;
        this.keys = new AEKey[size];
        this.keep = new long[size];
        this.cap = new long[size];
        this.buffered = new long[size];
        this.description = description;
        this.onExternalExtract = onExternalExtract;
    }

    public int size() {
        return this.size;
    }

    @Nullable
    public AEKey getKey(int slot) {
        return this.isValid(slot) ? this.keys[slot] : null;
    }

    public long getKeep(int slot) {
        return this.isValid(slot) ? this.keep[slot] : 0L;
    }

    public long getCap(int slot) {
        return this.isValid(slot) ? this.cap[slot] : 0L;
    }

    public long getBuffered(int slot) {
        return this.isValid(slot) ? this.buffered[slot] : 0L;
    }

    public void setKey(int slot, @Nullable AEKey key) {
        if (this.isValid(slot)) {
            this.keys[slot] = key;
        }
    }

    public void setKeep(int slot, long value) {
        if (this.isValid(slot)) {
            this.keep[slot] = Math.max(0L, value);
        }
    }

    public void setCap(int slot, long value) {
        if (this.isValid(slot)) {
            this.cap[slot] = Math.max(0L, value);
        }
    }

    public void addBuffered(int slot, long delta) {
        if (this.isValid(slot) && delta > 0L) {
            this.buffered[slot] += delta;
        }
    }

    public long consumeBuffered(int slot, long delta) {
        if (!this.isValid(slot) || delta <= 0L) {
            return 0L;
        }
        long taken = Math.min(this.buffered[slot], delta);
        this.buffered[slot] -= taken;
        return taken;
    }

    public void clearBuffered(int slot) {
        if (this.isValid(slot)) {
            this.buffered[slot] = 0L;
        }
    }

    public void clearSlot(int slot) {
        if (this.isValid(slot)) {
            this.keys[slot] = null;
            this.keep[slot] = 0L;
            this.cap[slot] = 0L;
            this.buffered[slot] = 0L;
        }
    }

    public long totalBuffered() {
        long total = 0L;
        for (int i = 0; i < this.size; i++) {
            total += this.buffered[i];
        }
        return total;
    }

    public int configuredCount() {
        int count = 0;
        for (int i = 0; i < this.size; i++) {
            if (this.keys[i] != null) {
                count++;
            }
        }
        return count;
    }

    public boolean hasAnyWork() {
        for (int i = 0; i < this.size; i++) {
            if (this.buffered[i] > 0L || (this.keys[i] != null && this.cap[i] > 0L)) {
                return true;
            }
        }
        return false;
    }

    private boolean isValid(int slot) {
        return slot >= 0 && slot < this.size;
    }

    // ---- MEStorage（拉模式下挂载给目标网，只出不进）----

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        return 0L;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        if (what == null || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long extracted = 0L;
        for (int i = 0; i < this.size && remaining > 0L; i++) {
            if (this.buffered[i] <= 0L || !what.equals(this.keys[i])) {
                continue;
            }
            long take = Math.min(this.buffered[i], remaining);
            if (mode == Actionable.MODULATE) {
                this.buffered[i] -= take;
            }
            remaining -= take;
            extracted += take;
        }
        if (extracted > 0L && mode == Actionable.MODULATE && this.onExternalExtract != null) {
            this.onExternalExtract.accept(extracted);
        }
        return extracted;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (int i = 0; i < this.size; i++) {
            if (this.keys[i] != null && this.buffered[i] > 0L) {
                out.add(this.keys[i], this.buffered[i]);
            }
        }
    }

    @Override
    public Component getDescription() {
        return this.description;
    }

    // ---- NBT 序列化 ----

    public void writeToNBT(CompoundTag data, HolderLookup.Provider registries) {
        for (int i = 0; i < this.size; i++) {
            CompoundTag slot = new CompoundTag();
            if (this.keys[i] != null) {
                slot.put("key", this.keys[i].toTagGeneric(registries));
            }
            slot.putLong("keep", this.keep[i]);
            slot.putLong("cap", this.cap[i]);
            slot.putLong("buffered", this.buffered[i]);
            data.put("slot" + i, slot);
        }
    }

    public void readFromNBT(CompoundTag data, HolderLookup.Provider registries) {
        for (int i = 0; i < this.size; i++) {
            CompoundTag slot = data.getCompound("slot" + i);
            AEKey key = null;
            if (slot.contains("key", Tag.TAG_COMPOUND)) {
                key = AEKey.fromTagGeneric(registries, slot.getCompound("key"));
            } else if (slot.contains("item", Tag.TAG_COMPOUND)) {
                // 兼容旧存档格式
                ItemStack stack = ItemStack.parseOptional(registries, slot.getCompound("item"));
                if (!stack.isEmpty()) {
                    key = AEItemKey.of(stack);
                }
            }
            this.keys[i] = key;
            this.keep[i] = Math.max(0L, slot.getLong("keep"));
            this.cap[i] = Math.max(0L, slot.getLong("cap"));
            this.buffered[i] = Math.max(0L, slot.getLong("buffered"));
        }
    }
}
