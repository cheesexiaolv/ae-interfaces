package com.cheesexiaolv.aeinterfaces.BlockEntities;

import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.me.InWorldGridNode;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.Init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 里程碑 1 的核心实验：**一个方块实体同时挂两个网格节点，且两者不被 AE2 合并**。
 *
 * <p>做法：
 * <ul>
 *   <li>主节点（继承自 {@link AENetworkedBlockEntity}）只暴露在 {@link #FACE_A}；</li>
 *   <li>第二个节点 {@code nodeB} 只暴露在 {@link #FACE_B}；</li>
 *   <li>{@link #getGridNode(Direction)} 按面分发——AE2 只在"相邻方块之间"建立连接，
 *       同一方块内的两个节点不会互相连接，于是形成两张独立的 {@link IGrid}。</li>
 * </ul>
 *
 * <p>验证方式：看日志里 {@code sameGrid=false}，且两个 grid 的 size 分别对应两张网的节点数。
 */
public class InterportBlockEntity extends AENetworkedBlockEntity {

    /** 面 A → 网络 A（里程碑 1 固定为北面，不随朝向旋转）。 */
    public static final Set<Direction> FACE_A = Collections.unmodifiableSet(EnumSet.of(Direction.NORTH));

    /** 面 B → 网络 B（固定为南面）。两面不重合是硬约束。 */
    public static final Set<Direction> FACE_B = Collections.unmodifiableSet(EnumSet.of(Direction.SOUTH));

    private final IManagedGridNode nodeB = GridHelper
            .createManagedNode(this, new NodeBListener())
            .setInWorldNode(true)
            .setTagName("node_b");

    /** 供 BlockEntityType.Builder 使用的构造（不要在注册阶段调用）。 */
    public InterportBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.INTERPORT.get(), pos, state);
    }

    public InterportBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ------------------------------------------------------------------ 网格节点

    /** 主节点只暴露在 A 面（基类构造期会调用一次，此时只能依赖静态常量）。 */
    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return FACE_A;
    }

    /** AE2 问"这一面能不能接网络"时，按面返回对应的节点。 */
    @Nullable
    @Override
    public IGridNode getGridNode(Direction dir) {
        if (FACE_A.contains(dir)) {
            return exposedNode(this.getMainNode(), dir);
        }
        if (FACE_B.contains(dir)) {
            return exposedNode(this.nodeB, dir);
        }
        return null;
    }

    @Nullable
    private static IGridNode exposedNode(IManagedGridNode managedNode, Direction dir) {
        IGridNode node = managedNode.getNode();
        if (node instanceof InWorldGridNode inWorldNode && inWorldNode.isExposedOnSide(dir)) {
            return node;
        }
        return null;
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    public void onReady() {
        super.onReady(); // 基类在这里创建主节点

        // 先设暴露面，再 create（ManagedGridNode 在 create 时才会把 exposedSides 应用到节点上）。
        this.nodeB.setExposedOnSides(FACE_B);
        this.nodeB.setVisualRepresentation(this.getItemFromBlockEntity());
        this.nodeB.create(this.getLevel(), this.worldPosition);

        this.logGrids("onReady");
    }

    @Override
    public void saveAdditional(CompoundTag data, HolderLookup.Provider registries) {
        super.saveAdditional(data, registries);
        this.nodeB.saveToNBT(data);
    }

    @Override
    public void loadTag(CompoundTag data, HolderLookup.Provider registries) {
        super.loadTag(data, registries);
        this.nodeB.loadFromNBT(data);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        this.nodeB.destroy();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        this.nodeB.destroy();
    }

    // ------------------------------------------------------------------ 诊断日志

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        if (reason == IGridNodeListener.State.GRID_BOOT) {
            this.logGrids("main GRID_BOOT");
        }
    }

    void onNodeBStateChanged(IGridNodeListener.State state) {
        if (state == IGridNodeListener.State.GRID_BOOT) {
            this.logGrids("nodeB GRID_BOOT");
        }
    }

    /**
     * 里程碑 1 的验收输出：两个节点是否落在**同一个** grid 上。
     * 期望 {@code sameGrid=false}，且 sizeA / sizeB 分别等于两张网各自的节点数。
     */
    private void logGrids(String why) {
        IGrid gridA = this.getMainNode().getGrid();
        IGrid gridB = this.nodeB.getGrid();
        boolean sameGrid = gridA != null && gridA == gridB;

        AeInterfaces.LOGGER.info(
                "[ae_interfaces] {} @{}: faceA(N) grid={} size={} | faceB(S) grid={} size={} | sameGrid={}",
                why, this.worldPosition,
                gridA == null ? "null" : Integer.toHexString(System.identityHashCode(gridA)),
                gridA == null ? -1 : gridA.size(),
                gridB == null ? "null" : Integer.toHexString(System.identityHashCode(gridB)),
                gridB == null ? -1 : gridB.size(),
                sameGrid);
    }

    private static final class NodeBListener implements IGridNodeListener<InterportBlockEntity> {
        @Override
        public void onSaveChanges(InterportBlockEntity owner, IGridNode node) {
            owner.saveChanges();
        }

        @Override
        public void onStateChanged(InterportBlockEntity owner, IGridNode node, State state) {
            owner.onNodeBStateChanged(state);
        }
    }
}
