package com.cheesexiaolv.aeinterfaces.BlockEntities;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import appeng.api.util.INetworkToolAware;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.me.InWorldGridNode;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.Init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 里程碑 1：**一个方块实体同时挂两个网格节点，且两者不被 AE2 合并**。
 *
 * <p>两个连接面跟随方块朝向（{@code HORIZONTAL_FACING}）：
 * 正面 {@code facing} = 网络 A → 主节点；背面 = 网络 B → {@code nodeB}。
 *
 * <p>AE2 只用"相邻方块之间"的连接（{@code InWorldGridNode.findInWorldConnections}：
 * 向 {@code direction} 找邻居，再问邻居 {@code direction.getOpposite()} 面的节点），
 * 所以同一方块内的两个节点永远不会被连成一张网。
 *
 * <p>验证：日志里 {@code sameGrid=false}，且 {@code getGridNode} 被 AE2 询问的记录出现。
 */
public class InterportBlockEntity extends AENetworkedBlockEntity implements INetworkToolAware {

    /** 朝向不可用时的兜底（只在极端时序下会用到）。 */
    private static final Direction DEFAULT_FACING = Direction.NORTH;

    private final IManagedGridNode nodeB = GridHelper
            .createManagedNode(this, NodeBListener.INSTANCE)
            .setInWorldNode(true)
            // 消耗 1 频道：B 侧网络为这个端口让出 1 个频道
            .setFlags(GridFlags.REQUIRE_CHANNEL)
            .setTagName("node_b");

    /** 诊断用：AE2 到底有没有来问过我们，问的哪一面。 */
    private static final AtomicInteger QUERY_LOG_BUDGET = new AtomicInteger(24);

    public InterportBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.INTERPORT.get(), pos, state);
    }

    public InterportBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ------------------------------------------------------------------ 朝向

    /** 网络 A 的连接面 = 方块正面。 */
    private Direction sideA() {
        BlockState state = this.getBlockState();
        if (state != null && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        return DEFAULT_FACING;
    }

    /** 网络 B 的连接面 = 背面（与 A 面必定不重合）。 */
    private Direction sideB() {
        return this.sideA().getOpposite();
    }

    // ------------------------------------------------------------------ 网格节点

    /** 主节点（A 侧）：同样消耗 1 频道。 */
    @Override
    protected IManagedGridNode createMainNode() {
        return GridHelper.createManagedNode(this, NodeAListener.INSTANCE)
                .setFlags(GridFlags.REQUIRE_CHANNEL);
    }

    /** 主节点只用 A 面（基类构造期会调用一次；此时只依赖方块状态，不碰实例字段）。 */
    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.of(this.sideA());
    }

    /** AE2 问"这一面能不能接网络"：按面返回对应节点，其余面一律 null（不接）。 */
    @Nullable
    @Override
    public IGridNode getGridNode(Direction dir) {
        boolean isA = dir == this.sideA();
        boolean isB = dir == this.sideB();
        IGridNode node = isA ? exposedNode(this.getMainNode(), dir)
                : isB ? exposedNode(this.nodeB, dir)
                : null;

        if (QUERY_LOG_BUDGET.getAndDecrement() > 0) {
            AeInterfaces.LOGGER.info(
                    "[ae_interfaces] getGridNode({}) @{} -> {} (A={} B={} node={})",
                    dir, this.worldPosition, isA ? "A" : isB ? "B" : "none",
                    this.sideA(), this.sideB(), node == null ? "null" : "ok");
        }
        return node;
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
        // 先按当前朝向重设暴露面，再让基类 create（create 时才把 exposedSides 应用到节点）。
        this.getMainNode().setExposedOnSides(EnumSet.of(this.sideA()));
        super.onReady();

        this.nodeB.setExposedOnSides(EnumSet.of(this.sideB()));
        this.nodeB.setVisualRepresentation(this.getItemFromBlockEntity());
        this.nodeB.create(this.getLevel(), this.worldPosition);

        AeInterfaces.LOGGER.info(
                "[ae_interfaces] ready @{}: A={} B={} mainNode={} nodeB={}",
                this.worldPosition, this.sideA(), this.sideB(),
                this.getMainNode().getNode() == null ? "null" : "created",
                this.nodeB.getNode() == null ? "null" : "created");
        this.logGrids("onReady");
    }

    /** 扳手旋转方块后，两个节点都要跟着换面。 */
    @Override
    protected void onOrientationChanged(BlockOrientation orientation) {
        super.onOrientationChanged(orientation); // 基类会把主节点重设成新的 A 面
        if (this.nodeB.getNode() != null) {
            this.nodeB.setExposedOnSides(EnumSet.of(this.sideB()));
        }
        this.logGrids("orientationChanged");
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

    // ------------------------------------------------------------------ 状态查询（给玩家看的）

    /**
     * 一次可读的网络状态：两个连接面各自是否联网、各自网络里有多少节点、两者是否被合并。
     * 这是玩家自查"我的方块到底连上没有"的正式入口（聊天栏 / 网络工具都用它）。
     */
    public Component describeNetwork() {
        IGrid gridA = this.getMainNode().getGrid();
        IGrid gridB = this.nodeB.getGrid();
        boolean sameGrid = gridA != null && gridA == gridB;

        String a = gridA == null ? "未联网" : "在线(" + gridA.size() + " 个节点)";
        String b = gridB == null ? "未联网" : "在线(" + gridB.size() + " 个节点)";

        return Component.literal("[AE 接口] 正面 " + this.sideA() + " = 网络 A：" + a
                + "；背面 " + this.sideB() + " = 网络 B：" + b
                + "；两网是否合并：" + (sameGrid ? "是（异常！）" : "否"));
    }

    /**
     * Jade 用：把两侧状态写进服务端下发的 CompoundTag（客户端只读它，不碰 grid）。
     * 键名与 {@code integration.InterportTooltipProvider} 的读取端必须一致。
     */
    public void writeTooltipData(CompoundTag tag) {
        IGrid gridA = this.getMainNode().getGrid();
        IGrid gridB = this.nodeB.getGrid();

        tag.putString("sideA", this.sideA().getName());
        tag.putString("sideB", this.sideB().getName());
        tag.putBoolean("aOnline", gridA != null);
        tag.putBoolean("bOnline", gridB != null);
        tag.putInt("aSize", gridA == null ? 0 : gridA.size());
        tag.putInt("bSize", gridB == null ? 0 : gridB.size());
        tag.putBoolean("aActive", this.getMainNode().isActive());
        tag.putBoolean("bActive", this.nodeB.isActive());
        tag.putBoolean("same", gridA != null && gridA == gridB);
    }

    /** AE2 网络工具（Network Tool）右键时，把状态打到聊天栏，而不是打开默认的网络元数据界面。 */
    @Override
    public boolean showNetworkInfo(UseOnContext context) {
        if (context.getLevel().isClientSide()) {
            return true;
        }
        Player player = context.getPlayer();
        if (player != null) {
            player.displayClientMessage(this.describeNetwork(), false);
        }
        return true;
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

    /** 里程碑 1 的验收输出：两个节点是否落在**同一个** grid 上（期望 false）。 */
    private void logGrids(String why) {
        IGrid gridA = this.getMainNode().getGrid();
        IGrid gridB = this.nodeB.getGrid();
        boolean sameGrid = gridA != null && gridA == gridB;

        AeInterfaces.LOGGER.info(
                "[ae_interfaces] {} @{}: A({}) grid={} size={} | B({}) grid={} size={} | sameGrid={}",
                why, this.worldPosition,
                this.sideA(),
                gridA == null ? "null" : Integer.toHexString(System.identityHashCode(gridA)),
                gridA == null ? -1 : gridA.size(),
                this.sideB(),
                gridB == null ? "null" : Integer.toHexString(System.identityHashCode(gridB)),
                gridB == null ? -1 : gridB.size(),
                sameGrid);
    }

    /** 主节点监听：只多一个"世界里连线变了"的日志，其余行为与 AE2 默认一致。 */
    private static final class NodeAListener implements IGridNodeListener<InterportBlockEntity> {
        static final NodeAListener INSTANCE = new NodeAListener();

        @Override
        public void onSaveChanges(InterportBlockEntity owner, IGridNode node) {
            owner.saveChanges();
        }

        @Override
        public void onInWorldConnectionChanged(InterportBlockEntity owner, IGridNode node) {
            AeInterfaces.LOGGER.info("[ae_interfaces] nodeA connection changed @{}", owner.worldPosition);
        }

        @Override
        public void onStateChanged(InterportBlockEntity owner, IGridNode node, State state) {
            owner.onMainNodeStateChanged(state);
        }
    }

    private static final class NodeBListener implements IGridNodeListener<InterportBlockEntity> {
        static final NodeBListener INSTANCE = new NodeBListener();

        @Override
        public void onSaveChanges(InterportBlockEntity owner, IGridNode node) {
            owner.saveChanges();
        }

        @Override
        public void onInWorldConnectionChanged(InterportBlockEntity owner, IGridNode node) {
            AeInterfaces.LOGGER.info("[ae_interfaces] nodeB connection changed @{}", owner.worldPosition);
        }

        @Override
        public void onStateChanged(InterportBlockEntity owner, IGridNode node, State state) {
            owner.onNodeBStateChanged(state);
        }
    }
}
