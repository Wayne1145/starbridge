package dev.starbridge.block;

import dev.starbridge.Starbridge;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public final class ShipCoreBlock extends BaseEntityBlock {
    public ShipCoreBlock() { super(Properties.copy(Blocks.IRON_BLOCK).strength(4, 12)); }
    @Override public void appendHoverText(ItemStack stack, @Nullable net.minecraft.world.level.BlockGetter world,
            java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flags) {
        super.appendHoverText(stack, world, lines, flags);
        lines.add(Component.translatable("orbit.starbridge.crew.bridge_hint", Component.keybind("key.use")));
    }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ShipCoreBlockEntity(pos, state); }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (placer instanceof Player player && level.getBlockEntity(pos) instanceof ShipCoreBlockEntity core) core.setOwner(player.getUUID());
    }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof ShipCoreBlockEntity core)) return InteractionResult.PASS;
        core.register();
        // Any crew member aboard may fix a drive fault, not only the owner.
        if (player instanceof ServerPlayer crewMember && dev.starbridge.orbit.OrbitModule.repairFault(core, crewMember, player.getItemInHand(hand))) {
            player.displayClientMessage(Component.translatable("orbit.starbridge.repaired"), true);
            return InteractionResult.CONSUME;
        }
        if (!core.authorized(player)) {
            if (player instanceof ServerPlayer crew && dev.starbridge.orbit.CrewWatch.open(crew, core))
                return InteractionResult.CONSUME;
            player.displayClientMessage(Component.translatable("message.starbridge.not_owner"), true);
            return InteractionResult.CONSUME;
        }
        CompoundTag data = player.getPersistentData();
        data.putUUID("starbridge:selected_core", core.id());
        if (player instanceof ServerPlayer pilot && player.getItemInHand(hand).is(dev.starbridge.voyage.VoyageModule.SLATE.get())) {
            dev.starbridge.voyage.NavigationSlate.open(pilot);
            return InteractionResult.CONSUME;
        }
        if (player instanceof ServerPlayer pilot) {
            var held = player.getItemInHand(hand);
            Component notice = Component.empty();
            var proof = core.learnFromCarried(held, player.getAbilities().instabuild);
            if (proof == ShipCoreBlockEntity.Proof.LEARNED) notice = Component.translatable("nav.starbridge.learned",core.navigationTier());
            else if (proof == ShipCoreBlockEntity.Proof.BOUND) notice = Component.translatable("nav.starbridge.proof.bound");
            // The drive takes power only from a generator or cable (FE, or RF through Retrofit).
            else if (net.minecraftforge.common.ForgeHooks.getBurnTime(held, null) > 0)
                notice = Component.translatable("nav.starbridge.charge_by_power", core.energy());
            if (notice.getString().isEmpty()) dev.starbridge.voyage.VoyageNetwork.open(pilot,core);
            else dev.starbridge.voyage.VoyageNetwork.open(pilot,core,notice);
        }
        return InteractionResult.CONSUME;
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, Starbridge.SHIP_CORE_ENTITY.get(), ShipCoreBlockEntity::tick);
    }
}
