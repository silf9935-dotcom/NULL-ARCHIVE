package com.nullarchive;

import com.nullarchive.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Optional post-epilogue riddle at the indexed Overworld Pattern Site.
 * It records a separate discovery and never touches the main evidence index.
 */
@Mod.EventBusSubscriber(modid = NullArchive.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PatternDirectionSecretEvents {
    private static final String SECRET_FLAG = "nullarchive_pattern_site_missing_direction";

    private PatternDirectionSecretEvents() {}

    @SubscribeEvent
    public static void onNullShardSiteInteraction(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()
                || !event.getItemStack().is(ModItems.NULL_SHARD.get())
                || !Level.OVERWORLD.equals(event.getLevel().dimension())) return;

        var player = event.getEntity();
        var data = player.getPersistentData();
        if (!data.getBoolean("nullarchive_world_pattern_site_examined")
                || !data.getBoolean("nullarchive_world_convergence_recorded")
                || (data.getInt("nullarchive_pattern_site_echo_flags") & 7) != 7
                || !data.getBoolean("nullarchive_pattern_site_afterimage_seen")
                || !data.getString("nullarchive_world_pattern_dimension")
                        .equals(event.getLevel().dimension().location().toString())) return;

        BlockPos site = new BlockPos(data.getInt("nullarchive_world_pattern_x"),
                data.getInt("nullarchive_world_pattern_y"), data.getInt("nullarchive_world_pattern_z"));
        if (event.getPos().distSqr(site) > 9.0) return;

        event.setCanceled(true);
        if (data.getBoolean(SECRET_FLAG)) {
            player.displayClientMessage(Component.literal(
                    "MISSING DIRECTION // The north imprint has already been indexed. The shard remains quiet."), false);
            return;
        }

        BlockPos standing = player.blockPosition();
        long dx = (long) standing.getX() - site.getX();
        long dz = (long) standing.getZ() - site.getZ();
        long distanceSquared = dx * dx + dz * dz;
        if (distanceSquared < 9L || distanceSquared > 64L
                || Math.abs(standing.getY() - site.getY()) > 6) {
            player.displayClientMessage(Component.literal(
                    "MISSING DIRECTION // Stand three to eight blocks from the indexed center, within six vertical blocks, and listen again."), false);
            return;
        }

        // The three recorded anchors are west, south, and east. The unoccupied
        // cardinal sector is north; diagonal approaches are deliberately rejected.
        if (dz >= 0L || Math.abs(dz) <= Math.abs(dx)) {
            player.displayClientMessage(Component.literal(
                    "MISSING DIRECTION // The shard catches a weak return, but this approach repeats an indexed direction. Try the remaining side of the site."), false);
            event.getLevel().playSound(null, site, SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.BLOCKS, 0.25F, 0.45F);
            return;
        }

        // Persist before feedback so duplicate interactions cannot award the record twice.
        data.putBoolean(SECRET_FLAG, true);
        player.displayClientMessage(Component.literal(
                "PATTERN SITE // MISSING DIRECTION RECORDED. The fourth imprint points north. It was not absent; it was waiting for you to face it. OPTIONAL RECORD 01/01."), false);
        event.getLevel().playSound(null, site, SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.BLOCKS, 0.65F, 0.32F);
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.END_ROD, site.getX() + 0.5,
                    site.getY() + 1.0, site.getZ() + 0.5, 10, 0.2, 0.35, 0.2, 0.015);
            serverLevel.sendParticles(ParticleTypes.PORTAL, site.getX() + 0.5,
                    site.getY() + 0.8, site.getZ() + 0.5, 16, 0.3, 0.25, 0.3, 0.06);
        }
    }
}
