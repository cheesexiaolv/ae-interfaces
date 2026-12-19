package com.cheesexiaolv.aeinterfaces.logic;

import appeng.api.stacks.AEKey;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.helpers.InterfaceLogic;
import appeng.helpers.MultiCraftingTracker;
import appeng.util.ConfigInventory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 集中反射访问 {@link InterfaceLogic} 的私有字段与回调方法（1.21.1 官方名，非混淆）。
 *
 * <p>保留父类 {@code InterfaceLogic} 实例与原版调用链不动，从而天然兼容
 * 原版以及第三方针对 {@code InterfaceLogic} / {@code AEBlocks.INTERFACE} 的 Mixin 与升级卡。
 */
public final class InterfaceLogicReflect {

    private static final Field F_CONFIG;
    private static final Field F_STORAGE;
    private static final Field F_UPGRADES;
    private static final Field F_CRAFTING_TRACKER;
    private static final Method M_ON_CONFIG_ROW_CHANGED;
    private static final Method M_ON_STORAGE_CHANGED;
    private static final Method M_ON_UPGRADES_CHANGED;
    private static final Method M_IS_ALLOWED_IN_STORAGE_SLOT;

    static {
        try {
            F_CONFIG = InterfaceLogic.class.getDeclaredField("config");
            F_CONFIG.setAccessible(true);
            F_STORAGE = InterfaceLogic.class.getDeclaredField("storage");
            F_STORAGE.setAccessible(true);
            F_UPGRADES = InterfaceLogic.class.getDeclaredField("upgrades");
            F_UPGRADES.setAccessible(true);
            F_CRAFTING_TRACKER = InterfaceLogic.class.getDeclaredField("craftingTracker");
            F_CRAFTING_TRACKER.setAccessible(true);

            M_ON_CONFIG_ROW_CHANGED = InterfaceLogic.class.getDeclaredMethod("onConfigRowChanged");
            M_ON_CONFIG_ROW_CHANGED.setAccessible(true);
            M_ON_STORAGE_CHANGED = InterfaceLogic.class.getDeclaredMethod("onStorageChanged");
            M_ON_STORAGE_CHANGED.setAccessible(true);
            M_ON_UPGRADES_CHANGED = InterfaceLogic.class.getDeclaredMethod("onUpgradesChanged");
            M_ON_UPGRADES_CHANGED.setAccessible(true);
            M_IS_ALLOWED_IN_STORAGE_SLOT = InterfaceLogic.class.getDeclaredMethod("isAllowedInStorageSlot", int.class, AEKey.class);
            M_IS_ALLOWED_IN_STORAGE_SLOT.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to initialize InterfaceLogic reflection helpers", e);
        }
    }

    private InterfaceLogicReflect() {
    }

    public static void setConfig(InterfaceLogic logic, ConfigInventory config) {
        try {
            F_CONFIG.set(logic, config);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to set InterfaceLogic.config", e);
        }
    }

    public static void setStorage(InterfaceLogic logic, ConfigInventory storage) {
        try {
            F_STORAGE.set(logic, storage);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to set InterfaceLogic.storage", e);
        }
    }

    public static void setUpgrades(InterfaceLogic logic, IUpgradeInventory upgrades) {
        try {
            F_UPGRADES.set(logic, upgrades);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to set InterfaceLogic.upgrades", e);
        }
    }

    public static MultiCraftingTracker getCraftingTracker(InterfaceLogic logic) {
        try {
            return (MultiCraftingTracker) F_CRAFTING_TRACKER.get(logic);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to read InterfaceLogic.craftingTracker", e);
        }
    }

    public static void onConfigRowChanged(InterfaceLogic logic) {
        try {
            M_ON_CONFIG_ROW_CHANGED.invoke(logic);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to invoke InterfaceLogic.onConfigRowChanged", e);
        }
    }

    public static void onStorageChanged(InterfaceLogic logic) {
        try {
            M_ON_STORAGE_CHANGED.invoke(logic);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to invoke InterfaceLogic.onStorageChanged", e);
        }
    }

    public static void onUpgradesChanged(InterfaceLogic logic) {
        try {
            M_ON_UPGRADES_CHANGED.invoke(logic);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to invoke InterfaceLogic.onUpgradesChanged", e);
        }
    }

    public static boolean isAllowedInStorageSlot(InterfaceLogic logic, int slot, AEKey key) {
        try {
            return (boolean) M_IS_ALLOWED_IN_STORAGE_SLOT.invoke(logic, slot, key);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to invoke InterfaceLogic.isAllowedInStorageSlot", e);
        }
    }
}
