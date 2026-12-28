package com.nullarchive;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import com.nullarchive.registry.ModItems;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Slow-burn overworld horror. Events are deliberately rare and cosmetic:
 * this first layer never edits terrain, damages players, or deletes builds.
 */
@Mod.EventBusSubscriber(modid = NullArchive.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WorldAnomalyEvents {
    private static final String PLAY_TIME = "nullarchive_world_ticks";
    private static final String NEXT_EVENT = "nullarchive_world_event_next";

    private WorldAnomalyEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) return;
        Player player = event.player;
        if (!(player.level() instanceof ServerLevel level) || player.isSpectator()
                || !level.dimension().equals(Level.OVERWORLD)) return;

        var data = player.getPersistentData();
        if (data.getBoolean("nullarchive_world_signal_active")
                && level.dimension().location().toString().equals(data.getString("nullarchive_world_signal_dimension"))
                && level.getGameTime() >= data.getLong("nullarchive_world_signal_expires")) {
            data.putBoolean("nullarchive_world_signal_active", false);
            data.putBoolean("nullarchive_world_signal_scanned", false);
        }
        // A localized footstep residue has one final, optional close-range response.
        // It is deliberately separate from Field Recorder capture: the trace remains active
        // and can still be preserved normally after the player examines its exact location.
        boolean activeFootsteps = data.getBoolean("nullarchive_world_signal_active")
                && data.getBoolean("nullarchive_world_signal_scanned")
                && data.getInt("nullarchive_world_signal_type") == 0
                && data.contains("nullarchive_world_signal_x")
                && data.contains("nullarchive_world_signal_y")
                && data.contains("nullarchive_world_signal_z")
                && level.dimension().location().toString().equals(
                        data.getString("nullarchive_world_signal_dimension"))
                && level.getGameTime() < data.getLong("nullarchive_world_signal_expires")
                && !data.getBoolean("nullarchive_footsteps_response_seen");
        if (activeFootsteps) {
            BlockPos footsteps = new BlockPos(data.getInt("nullarchive_world_signal_x"),
                    data.getInt("nullarchive_world_signal_y"), data.getInt("nullarchive_world_signal_z"));
            if (player.blockPosition().distSqr(footsteps) <= 4.0) {
                // Persist first: a relog or a second tick must not replay the response.
                data.putBoolean("nullarchive_footsteps_response_seen", true);
                level.playSound(null, footsteps, SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.AMBIENT, 0.3F, 0.22F);
                level.sendParticles(ParticleTypes.ASH, footsteps.getX() + 0.5,
                        footsteps.getY() + 0.12, footsteps.getZ() + 0.5, 7,
                        0.16, 0.035, 0.16, 0.001);
                level.sendParticles(ParticleTypes.PORTAL, footsteps.getX() + 0.5,
                        footsteps.getY() + 0.65, footsteps.getZ() + 0.5, 6,
                        0.12, 0.16, 0.12, 0.008);
                player.displayClientMessage(Component.literal(
                        "FOOTSTEP RESIDUE // You found the last print. It points toward the place where you were standing."), false);
            }
        }

        // The completed local-echo sequence leaves one final, harmless afterimage.
        // Trigger it only when the player deliberately returns to the indexed site.
        if (data.getBoolean("nullarchive_world_pattern_unlocked")
                && data.contains("nullarchive_world_pattern_x")
                && data.contains("nullarchive_world_pattern_y")
                && data.contains("nullarchive_world_pattern_z")
                && data.getBoolean("nullarchive_world_pattern_site_examined")
                && data.getBoolean("nullarchive_world_convergence_recorded")
                && (data.getInt("nullarchive_pattern_site_echo_flags") & 7) == 7
                && !data.getBoolean("nullarchive_pattern_site_afterimage_seen")
                && level.dimension().location().toString().equals(
                        data.getString("nullarchive_world_pattern_dimension"))) {
            BlockPos site = new BlockPos(data.getInt("nullarchive_world_pattern_x"),
                    data.getInt("nullarchive_world_pattern_y"), data.getInt("nullarchive_world_pattern_z"));
            if (player.blockPosition().distSqr(site) <= 64.0) {
                // Set the flag before emitting effects so a relog or another tick cannot replay it.
                data.putBoolean("nullarchive_pattern_site_afterimage_seen", true);
                data.putLong("nullarchive_pattern_site_afterimage_until", level.getGameTime() + 40L);
                data.putLong("nullarchive_pattern_site_afterimage_next", level.getGameTime() + 5L);
                level.sendParticles(ParticleTypes.END_ROD, site.getX() + 0.5, site.getY() + 1.0,
                        site.getZ() + 0.5, 14, 0.35, 0.45, 0.35, 0.015);
                level.sendParticles(ParticleTypes.PORTAL, site.getX() + 0.5, site.getY() + 0.8,
                        site.getZ() + 0.5, 20, 0.45, 0.35, 0.45, 0.08);
                level.playSound(null, site, SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.AMBIENT, 0.45F, 0.28F);
                player.displayClientMessage(Component.literal(
                        "PATTERN SITE // The three echoes fall silent. A fourth tone remains beneath the ground. "
                                + "It does not answer the recorder."), false);
            }
        }

        // Continue the short afterimage independently of the facility event system.
        long afterimageUntil = data.getLong("nullarchive_pattern_site_afterimage_until");
        if (afterimageUntil > 0L) {
            // The one-shot cue may already have fired when a save is edited or partially
            // restored. Never let a missing coordinate silently turn the particle tail
            // into a false effect at the world origin.
            boolean indexedSitePresent = data.getBoolean("nullarchive_world_pattern_unlocked")
                    && data.contains("nullarchive_world_pattern_x")
                    && data.contains("nullarchive_world_pattern_y")
                    && data.contains("nullarchive_world_pattern_z");
            if (!indexedSitePresent || level.getGameTime() >= afterimageUntil) {
                data.putLong("nullarchive_pattern_site_afterimage_until", 0L);
            } else {
                BlockPos site = new BlockPos(data.getInt("nullarchive_world_pattern_x"),
                        data.getInt("nullarchive_world_pattern_y"), data.getInt("nullarchive_world_pattern_z"));
                boolean sameDimension = level.dimension().location().toString().equals(
                        data.getString("nullarchive_world_pattern_dimension"));
                if (sameDimension && player.blockPosition().distSqr(site) <= 256.0
                        && level.getGameTime() >= data.getLong("nullarchive_pattern_site_afterimage_next")) {
                    level.sendParticles(ParticleTypes.PORTAL, site.getX() + 0.5, site.getY() + 0.8,
                            site.getZ() + 0.5, 5, 0.3, 0.25, 0.3, 0.035);
                    data.putLong("nullarchive_pattern_site_afterimage_next", level.getGameTime() + 5L);
                }
            }
        }

        // Sleeping is a deliberate quiet interval: do not advance anomaly exposure or
        // roll a new encounter while the player is in bed. Active residue expiry above
        // still uses world time, so sleeping cannot extend a signal's lifetime.
        if (player.isSleeping()) return;

        long played = data.getLong(PLAY_TIME) + 1L;
        data.putLong(PLAY_TIME, played);

        // Let the player settle into an ordinary world before the first anomaly.
        if (played < 2400L) return;
        long now = level.getGameTime();
        // Do not overwrite an active residue, especially a player-triggered Field Convergence.
        // The player must have the full 30-second window to localize and record it.
        if (data.getBoolean("nullarchive_world_signal_active")) return;
        if (now < data.getLong(NEXT_EVENT)) return;
        if (player.getRandom().nextInt(12000) != 0) return;

        int tier = played < 12000L ? 0 : played < 36000L ? 1 : 2;
        triggerEvent(player, level, tier);
        data.putLong(NEXT_EVENT, now + 2400L + player.getRandom().nextInt(3600));
    }

    /**
     * The Null Shard can preserve the final footprint after the player has heard
     * its close-range response. This optional record does not consume the shard
     * or interfere with the active Field Recorder residue.
     */
    @SubscribeEvent
    public static void onFootstepResidueIndex(PlayerInteractEvent.RightClickBlock event) {
        // RightClickBlock fires once per hand. Only the main-hand attempt owns this
        // interaction so an off-hand shard cannot create a second path or feedback.
        if (event.getHand() != InteractionHand.MAIN_HAND
                || event.getLevel().isClientSide()
                || !event.getItemStack().is(ModItems.NULL_SHARD.get())
                || !Level.OVERWORLD.equals(event.getLevel().dimension())) return;

        Player player = event.getEntity();
        var data = player.getPersistentData();
        if (!data.getBoolean("nullarchive_world_signal_active")
                || !data.getBoolean("nullarchive_world_signal_scanned")
                || data.getInt("nullarchive_world_signal_type") != 0
                || !data.contains("nullarchive_world_signal_x")
                || !data.contains("nullarchive_world_signal_y")
                || !data.contains("nullarchive_world_signal_z")
                || !data.getBoolean("nullarchive_footsteps_response_seen")
                || data.getBoolean("nullarchive_footsteps_recorded")
                || !Level.OVERWORLD.location().toString().equals(
                        data.getString("nullarchive_world_signal_dimension"))
                || event.getLevel().getGameTime() >= data.getLong("nullarchive_world_signal_expires")) return;

        BlockPos residue = new BlockPos(data.getInt("nullarchive_world_signal_x"),
                data.getInt("nullarchive_world_signal_y"), data.getInt("nullarchive_world_signal_z"));
        if (event.getPos().distSqr(residue) > 9.0
                || player.blockPosition().distSqr(residue) > 25.0) return;

        event.setCanceled(true);
        // Persist before feedback; retries and relogs cannot duplicate the record.
        data.putBoolean("nullarchive_footsteps_recorded", true);
        player.displayClientMessage(Component.literal(
                "FOOTSTEP RESIDUE // RECORD 001 — THE LAST PRINT INDEXED. The mark faces inward."), false);
        event.getLevel().playSound(null, residue, SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.55F, 0.3F);
        if (event.getLevel() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ASH, residue.getX() + 0.5,
                    residue.getY() + 0.08, residue.getZ() + 0.5, 10, 0.18, 0.025, 0.18, 0.001);
            server.sendParticles(ParticleTypes.PORTAL, residue.getX() + 0.5,
                    residue.getY() + 0.7, residue.getZ() + 0.5, 14, 0.22, 0.25, 0.22, 0.025);
        }
    }

    private static void triggerEvent(Player player, ServerLevel level, int tier) {
        int event = player.getRandom().nextInt(tier == 0 ? 2 : 5);
        float yaw = player.getYRot() * ((float) Math.PI / 180.0F);
        Vec3 behind = player.position().add(Math.sin(yaw) * 5.0, 0.0, -Math.cos(yaw) * 5.0);
        Vec3 side = player.position().add(Math.cos(yaw) * 6.0, 0.0, Math.sin(yaw) * 6.0);
        Vec3 signalPosition = switch (event) {
            case 0 -> behind;
            case 1, 2 -> side;
            default -> player.position();
        };
        BlockPos signalBlock = BlockPos.containing(signalPosition.x, signalPosition.y, signalPosition.z);
        var data = player.getPersistentData();
        data.putBoolean("nullarchive_world_signal_active", true);
        data.putBoolean("nullarchive_world_signal_scanned", false);
        data.putInt("nullarchive_world_signal_x", signalBlock.getX());
        data.putInt("nullarchive_world_signal_y", signalBlock.getY());
        data.putInt("nullarchive_world_signal_z", signalBlock.getZ());
        data.putString("nullarchive_world_signal_dimension", level.dimension().location().toString());
        data.putLong("nullarchive_world_signal_expires", level.getGameTime() + 600L);
        data.putInt("nullarchive_world_signal_type", event);
        if (event == 0) {
            // The close-range response belongs to this residue, not to the player forever.
            // A later footstep event must be able to produce its own response; the separate
            // recorded flag remains one-shot for the optional journal entry.
            data.putBoolean("nullarchive_footsteps_response_seen", false);
        }

        switch (event) {
            case 0 -> {
                level.playSound(null, behind.x, behind.y, behind.z,
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 0.35F, 0.45F);
                player.displayClientMessage(Component.literal("SIGNAL // You hear footsteps behind you. When you turn, they stop."), true);
            }
            case 1 -> {
                level.playSound(null, side.x, side.y + 2.0, side.z,
                        SoundEvents.NOTE_BLOCK_BIT, SoundSource.AMBIENT, 0.28F, 0.35F);
                player.displayClientMessage(Component.literal("WORLD // A sound came from somewhere that should be empty."), true);
            }
            case 2 -> {
                level.sendParticles(ParticleTypes.SMOKE, side.x, side.y + 1.0, side.z,
                        7, 0.25, 0.55, 0.25, 0.01);
                level.sendParticles(ParticleTypes.PORTAL, side.x, side.y + 1.0, side.z,
                        5, 0.2, 0.45, 0.2, 0.02);
                player.displayClientMessage(Component.literal("ANOMALY // Something stood between the trees. You blinked. It was gone."), true);
            }
            case 3 -> {
                level.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
                        SoundSource.AMBIENT, 0.22F, 0.55F);
                player.displayClientMessage(Component.literal("ARCHIVE // Your world has been recorded."), true);
            }
            default -> {
                level.sendParticles(ParticleTypes.ASH, player.getX(), player.getY() + 2.0, player.getZ(),
                        18, 0.8, 0.5, 0.8, 0.005);
                player.displayClientMessage(Component.literal("NULL // The air briefly fills with something like static."), true);
            }
        }
    }
}
