package oreexcavation.handlers;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;
import oreexcavation.core.ExcavationSettings;
import oreexcavation.core.OreExcavation;
import oreexcavation.groups.BlockBlacklist;
import oreexcavation.groups.ItemBlacklist;
import oreexcavation.network.PacketExcavation;
import oreexcavation.shapes.ExcavateShape;
import oreexcavation.utils.ToolEffectiveCheck;

/** Server side events (block break detection, drop capture, ticking the miners). */
public class EventHandler {
    public static MiningAgent captureAgent;
    public static boolean skipNext = false;
    public static boolean isExcavating = false;
    /** Jugadores que tienen la R presionada (lo avisa su computadora). */
    public static final java.util.Set<java.util.UUID> activos = new java.util.HashSet<>();

    public static void register() {
        EntityJoinLevelEvent.BUS.addListener(Priority.LOWEST, (java.util.function.Predicate<EntityJoinLevelEvent>) EventHandler::onEntitySpawn);
        BlockEvent.BreakEvent.BUS.addListener(Priority.LOWEST, (java.util.function.Predicate<BlockEvent.BreakEvent>) EventHandler::onBlockBreak);
        TickEvent.ServerTickEvent.Post.BUS.addListener(EventHandler::onTick);
        LevelEvent.Unload.BUS.addListener(EventHandler::onWorldUnload);
    }

    /** Captures the drops of excavated blocks so they can be merged. Returns true to cancel the spawn. */
    public static boolean onEntitySpawn(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !event.getEntity().isAlive() || captureAgent == null) return false;
        if (event.getEntity() instanceof ItemEntity item) {
            captureAgent.addItemDrop(item.getItem());
            return true;
        } else if (event.getEntity() instanceof ExperienceOrb orb) {
            captureAgent.addExperience(orb.getValue());
            return true;
        }
        return false;
    }

    /** Returns true to cancel the break (used to keep plants alive while harvesting with the key). */
    public static boolean onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel().isClientSide()) return false;
        BlockPos pos = event.getPos();
        BlockState state = event.getState();
        if (captureAgent != null && !captureAgent.hasMinedPosition(pos)) return false;
        if (!(event.getPlayer() instanceof ServerPlayer player)) return false;
        if (!ExcavationSettings.openHand && player.getMainHandItem().isEmpty()) return false;
        if (isToolBlacklisted(player.getMainHandItem()) || isBlockBlacklisted(state)) return false;
        if (state.isAir()) return false;
        if (!(event.getLevel() instanceof ServerLevel level)) return false;
        if (!ExcavationSettings.ignoreTools && !ToolEffectiveCheck.canHarvestBlock(level, state, pos, player)) return false;
        boolean excavando = MiningScheduler.INSTANCE.getActiveAgent(player.getUUID()) != null;

        // Con la tecla presionada: cuidar las plantas. Forge solo respeta "negar" (DENY), no la cancelación.
        boolean negar = false;
        if (captureAgent == null && activos.contains(player.getUUID())) {
            switch (Cosecha.modo(state)) {
                case CULTIVO -> {
                    if (!Cosecha.maduro(level, pos, state)) {
                        event.setResult(Result.DENY); // los brotes y los no maduros no se rompen
                        return true;
                    }
                    Cosecha.cosecharCultivo(level, pos, state, player, d -> Block.popResource(level, pos, d));
                    negar = true;
                }
                case BAYA -> {
                    if (!Cosecha.tieneBayas(state)) {
                        event.setResult(Result.DENY);
                        return true;
                    }
                    Cosecha.recogerBayas(level, pos, state, d -> Block.popResource(level, pos, d));
                    negar = true;
                }
                case BASE -> {
                    if (Cosecha.esHojaGoteo(state)) {
                        Cosecha.cosecharHojaGoteo(level, pos, player, d -> Block.popResource(level, pos, d));
                        negar = true;
                    } else {
                        negar = Cosecha.esBase(level, pos, state);
                    }
                }
                case TALLO -> {
                    event.setResult(Result.DENY);
                    return true;
                }
                default -> {
                }
            }
        }
        if (negar) event.setResult(Result.DENY);
        if (excavando) return negar;

        CompoundTag tag = new CompoundTag();
        tag.putLong("pos", pos.asLong());
        tag.putInt("stateId", Block.getId(state));
        ClipContext clip = new ClipContext(player.getEyePosition(1.0F),
                player.getEyePosition(1.0F).add(player.getLookAngle().scale(5.0)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        BlockHitResult hit = level.clip(clip);
        tag.putInt("side", hit.getType() == HitResult.Type.BLOCK
                ? hit.getDirection().getOpposite().get3DDataValue()
                : ExcavateShape.getFacing(player, state, pos).get3DDataValue());
        OreExcavation.instance.network.send(new PacketExcavation(tag), PacketDistributor.PLAYER.with(player));
        return negar;
    }

    public static void onTick(TickEvent.ServerTickEvent.Post event) {
        if (skipNext) {
            skipNext = false;
        } else {
            MiningScheduler.INSTANCE.tickAgents(event.server());
            captureAgent = null;
        }
    }

    public static void onWorldUnload(LevelEvent.Unload event) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (!event.getLevel().isClientSide() && server != null && !server.isRunning()) {
            MiningScheduler.INSTANCE.resetAll();
            captureAgent = null;
            activos.clear();
        }
    }

    public static boolean isBlockBlacklisted(BlockState state) {
        if (state == null || state.isAir()) return true;
        if (state.is(BlockTags.FIRE) || state.liquid()) return true;
        return BlockBlacklist.INSTANCE.isBanned(state) != ExcavationSettings.invertBBlacklist;
    }

    public static boolean isToolBlacklisted(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return ItemBlacklist.INSTANCE.isBanned(stack) != ExcavationSettings.invertTBlacklist;
    }
}
