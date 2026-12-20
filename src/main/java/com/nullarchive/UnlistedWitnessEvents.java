package com.nullarchive;

import com.nullarchive.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Optional follow-up investigation of the unlisted northern witness. */
@Mod.EventBusSubscriber(modid = NullArchive.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class UnlistedWitnessEvents {
    private static final String SCANNED = "nullarchive_unlisted_witness_scanned";
    private static final String RECORDED = "nullarchive_unlisted_witness_recorded";
    private static final String COOLDOWN = "nullarchive_unlisted_witness_cooldown";

    private UnlistedWitnessEvents() {}

    private static boolean unlocked(net.minecraft.nbt.CompoundTag data) {
        // Do not interpret absent coordinates as the valid world origin (0, 0, 0).
        // The unlock flag and all three coordinate fields must come from an indexed site.
        return data.getBoolean("nullarchive_world_pattern_unlocked")
                && data.contains("nullarchive_world_pattern_x")
                && data.contains("nullarchive_world_pattern_y")
                && data.contains("nullarchive_world_pattern_z")
                && Level.OVERWORLD.location().toString().equals(
                    data.getString("nullarchive_world_pattern_dimension"))
                && data.getBoolean("nullarchive_pattern_site_missing_direction")
                && data.getBoolean("nullarchive_world_pattern_site_examined")
                && data.getBoolean("nullarchive_world_convergence_recorded")
                && (data.getInt("nullarchive_pattern_site_echo_flags") & 7) == 7
                && data.getBoolean("nullarchive_pattern_site_afterimage_seen");
    }

    private static BlockPos witnessPoint(net.minecraft.nbt.CompoundTag data) {
        return new BlockPos(data.getInt("nullarchive_world_pattern_x"),
                data.getInt("nullarchive_world_pattern_y"),
                data.getInt("nullarchive_world_pattern_z") - 6);
    }

    @SubscribeEvent
    public static void onEmfScan(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide() || !event.getItemStack().is(ModItems.EMF_READER.get())
                || !Level.OVERWORLD.equals(event.getLevel().dimension())) return;
        var player = event.getEntity();
        var data = player.getPersistentData();
        if (!unlocked(data) || data.getBoolean(RECORDED)) return;

        BlockPos target = witnessPoint(data);
        if (player.blockPosition().distSqr(target) > 64.0) return;
        // Once the player is in range with the correct tool, this investigation
        // owns the interaction even while its recalibration window is active.
        // Consume before checking the cooldown so generic item-use behavior cannot run.
        event.setCanceled(true);
        long now = event.getLevel().getGameTime();
        if (now < data.getLong(COOLDOWN)) return;

        data.putLong(COOLDOWN, now + 20L);
        if (!data.getBoolean(SCANNED)) {
            data.putBoolean(SCANNED, true);
            player.displayClientMessage(Component.literal(
                    "UNLISTED WITNESS // EMF returns a pulse with no frequency label. It is fixed six blocks north of the Pattern Site. The recorder cannot hold it."), false);
            event.getLevel().playSound(null, target, SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.4F, 0.35F);
            if (event.getLevel() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.END_ROD, target.getX() + 0.5,
                        target.getY() + 0.8, target.getZ() + 0.5, 5, 0.18, 0.25, 0.18, 0.005);
            }
        } else {
            player.displayClientMessage(Component.literal(
                    "UNLISTED WITNESS // The unlabeled pulse remains beneath the northern marker. Use the Null Shard on nearby ground to index its testimony."), true);
        }
    }

    @SubscribeEvent
    public static void onShardIndex(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || !event.getItemStack().is(ModItems.NULL_SHARD.get())
                || !Level.OVERWORLD.equals(event.getLevel().dimension())) return;
        var player = event.getEntity();
        var data = player.getPersistentData();
        if (!unlocked(data) || data.getBoolean(RECORDED) || !data.getBoolean(SCANNED)) return;
        BlockPos target = witnessPoint(data);
        if (event.getPos().distSqr(target) > 9.0 || player.blockPosition().distSqr(target) > 25.0) return;

        event.setCanceled(true);
        data.putBoolean(RECORDED, true);
        player.displayClientMessage(Component.literal(
                "THE UNLISTED WITNESS // RECORD 001 INDEXED. “I was not standing north of the site. The site was standing south of me.” OPTIONAL RECORD 02/02."), false);
        event.getLevel().playSound(null, target, SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.7F, 0.25F);
        if (event.getLevel() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.PORTAL, target.getX() + 0.5,
                    target.getY() + 0.8, target.getZ() + 0.5, 18, 0.3, 0.35, 0.3, 0.045);
            server.sendParticles(ParticleTypes.ASH, target.getX() + 0.5,
                    target.getY() + 1.0, target.getZ() + 0.5, 8, 0.15, 0.2, 0.15, 0.003);
        }
    }

    /**
     * A single delayed response rewards returning to the marker after indexing.
     * It is player-persistent, harmless, and independent of facility progression.
     */
    @SubscribeEvent
    public static void onWitnessReturn(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) return;
        Player player = event.player;
        if (!(player.level() instanceof ServerLevel level)
                || !Level.OVERWORLD.equals(level.dimension())) return;

        var data = player.getPersistentData();
        if (!data.getBoolean(RECORDED)
                || data.getBoolean("nullarchive_unlisted_witness_response_seen")
                || !unlocked(data)) return;

        BlockPos target = witnessPoint(data);
        if (player.blockPosition().distSqr(target) > 16.0) return;

        // Persist before effects so relogging or another tick cannot replay the response.
        data.putBoolean("nullarchive_unlisted_witness_response_seen", true);
        player.displayClientMessage(Component.literal(
                "THE UNLISTED WITNESS // A second voice answers from beneath the marker. The recording contains no additional words."), false);
        level.playSound(null, target, SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.AMBIENT, 0.35F, 0.18F);
        level.sendParticles(ParticleTypes.PORTAL, target.getX() + 0.5,
                target.getY() + 0.65, target.getZ() + 0.5, 10, 0.22, 0.18, 0.22, 0.012);
        level.sendParticles(ParticleTypes.ASH, target.getX() + 0.5,
                target.getY() + 0.15, target.getZ() + 0.5, 5, 0.18, 0.05, 0.18, 0.001);
    }
}
