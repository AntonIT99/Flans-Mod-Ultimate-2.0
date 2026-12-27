package com.wolffsmod.npcs.services;

import com.flansmodultimate.api.projectiles.*;
import com.wolffsmod.npcs.combat.NpcBlastSafety;
import com.wolffsmod.npcs.network.AttackWarningPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Shells a spot the player points out by looking at it and holding the sneak key. */
final class FireSupportDesk implements ServiceDesk
{
    /** Ticks a player has to point out a target. */
    private static final int POINTING_TIME = 40 * 20;
    /** Ticks the sneak key is held to confirm it. */
    private static final int CONFIRM = 20;
    private static final int MARK_INTERVAL = 4;
    private static final int SHELL_INTERVAL = 12;
    /** Blocks round the target the shells spread over, and the smallest marking drawn. */
    private static final double SCATTER = 5D;
    /** Blocks above the target the shells come from. */
    private static final double HEIGHT = 80D;
    private static final double WARNED = 96D;
    private static final double SIGHT = 512D;

    /** A player choosing a target. */
    private static final class Pointing
    {
        private final EntityNPCInterface npc;
        private final ServiceSettings settings;
        private final ServiceOffer offer;
        private final long until;
        private boolean released;
        private int held;

        private Pointing(EntityNPCInterface npc, ServiceSettings settings, ServiceOffer offer, long until)
        {
            this.npc = npc;
            this.settings = settings;
            this.offer = offer;
            this.until = until;
        }
    }

    /** Shells on their way. */
    private static final class Mission
    {
        private final EntityNPCInterface npc;
        private final UUID player;
        private final Vec3 target;
        private final ItemStack shell;
        @Nullable
        private final UUID payment;
        private int left;
        private long next;
        private boolean fired;

        @SuppressWarnings("java:S107") // One call site, and a holder for the arguments would only repeat this class.
        private Mission(EntityNPCInterface npc, UUID player, Vec3 target, ItemStack shell, int left, @Nullable UUID payment, long next)
        {
            this.npc = npc;
            this.player = player;
            this.target = target;
            this.shell = shell;
            this.left = left;
            this.payment = payment;
            this.next = next;
        }
    }

    private final Map<UUID, Pointing> pointing = new HashMap<>();
    private final List<Mission> missions = new ArrayList<>();
    /** Warnings are kept by entity id, so those of shells not fired yet count down from below any entity's. */
    private int warningId = -1;

    @Override
    public ServiceMenu menu(Visit visit)
    {
        List<ServiceMenu.Row> rows = new ArrayList<>();
        List<ServiceOffer> offers = visit.settings().getOffers();
        for (int index = 0; index < offers.size(); index++)
        {
            ServiceOffer offer = offers.get(index);
            ItemStack shell = shell(offer);
            Component name = shell.isEmpty() ? Component.literal(offer.content()) : Component.translatable("wolffsmodnpcs.service.fire_support.shells", offer.amount(), shell.getHoverName());
            Component tooltip = shell.isEmpty() ? Component.translatable(MESSAGE + "missing_shell", offer.content())
                : Component.translatable("wolffsmodnpcs.service.fire_support.call.tip", visit.settings().get(ServiceValue.RANGE), visit.settings().get(ServiceValue.DELAY));
            rows.add(visit.row(index, offer, name, tooltip, !shell.isEmpty()));
        }
        return new ServiceMenu(Component.translatable(visit.settings().getKind().key()), visit.hint(), rows);
    }

    static ItemStack shell(ServiceOffer offer)
    {
        ItemStack stack = ServicePayment.item(offer.content()).map(ItemStack::new).orElse(ItemStack.EMPTY);
        return FlansProjectiles.isProjectile(stack) && !FlansProjectiles.isGrenade(stack) ? stack : ItemStack.EMPTY;
    }

    @Override
    public void choose(Visit visit, int action)
    {
        pointing.put(visit.player().getUUID(), new Pointing(visit.npc(), visit.settings(), visit.settings().getOffers().get(action), visit.now() + POINTING_TIME));
        visit.say("point_target");
    }

    void tick(MinecraftServer server, ServiceStore store, long now)
    {
        for (Map.Entry<UUID, Pointing> entry : List.copyOf(pointing.entrySet()))
        {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !point(store, player, entry.getValue(), now))
                pointing.remove(entry.getKey());
        }
        missions.removeIf(mission -> !fire(server, store, mission, now));
    }

    /** @return whether the player is still choosing */
    private boolean point(ServiceStore store, ServerPlayer player, Pointing choice, long now)
    {
        EntityNPCInterface npc = choice.npc;
        if (!player.isAlive() || player.level() != npc.level() || !npc.isAlive() || npc.isKilled() || npc.isRemoved() || now > choice.until)
        {
            NpcServices.say(npc, player, "pointing_over");
            return false;
        }
        Vec3 spot = sighted(player).orElse(null);
        String refusal = refusal(npc, choice.settings, spot);
        if (!player.isShiftKeyDown())
            choice.released = true;
        // Whoever opened the menu sneaking has to let go first, or the first glance would already call the shells.
        choice.held = choice.released && player.isShiftKeyDown() && refusal == null ? choice.held + 1 : 0;
        if (spot != null && refusal == null && now % MARK_INTERVAL == 0L)
            mark(player, spot);
        if (now % MARK_INTERVAL == 0L)
            player.displayClientMessage(refusal == null ? Component.translatable(MESSAGE + "target", (int) player.position().distanceTo(Objects.requireNonNull(spot)))
                : Component.translatable(MESSAGE + refusal), true);
        if (choice.held < CONFIRM || spot == null)
            return true;
        call(store, player, choice, spot, now);
        return false;
    }

    private static Optional<Vec3> sighted(ServerPlayer player)
    {
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(SIGHT)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        return hit.getType() == HitResult.Type.BLOCK ? Optional.of(hit.getLocation()) : Optional.empty();
    }

    /** @return the message saying why this is no target, or null for a good one */
    @Nullable
    private static String refusal(EntityNPCInterface npc, ServiceSettings settings, @Nullable Vec3 spot)
    {
        if (spot == null)
            return "no_target";
        double distance = Math.sqrt(npc.distanceToSqr(spot));
        if (distance > settings.get(ServiceValue.RANGE))
            return "target_far";
        return distance < settings.get(ServiceValue.MIN_DISTANCE) ? "target_near" : null;
    }

    private static void mark(ServerPlayer player, Vec3 spot)
    {
        for (int step = 0; step < 16; step++)
        {
            double angle = Math.PI * 2D * step / 16D;
            player.serverLevel().sendParticles(player, ParticleTypes.FLAME, true, spot.x + Math.cos(angle) * SCATTER, spot.y + 0.3D, spot.z + Math.sin(angle) * SCATTER, 1, 0D, 0D, 0D, 0D);
        }
        player.serverLevel().sendParticles(player, ParticleTypes.FLAME, true, spot.x, spot.y + 0.3D, spot.z, 4, 0D, 0.5D, 0D, 0.01D);
    }

    private void call(ServiceStore store, ServerPlayer player, Pointing choice, Vec3 spot, long now)
    {
        ServiceOffer offer = choice.offer;
        ItemStack shell = shell(offer);
        if (shell.isEmpty() || store.wait(choice.npc.getUUID(), player.getUUID(), now) > 0L)
            return;
        if (!ServicePayment.take(player, offer.priceItem(), offer.priceCount()))
        {
            NpcServices.say(choice.npc, player, "cannot_pay", ServicePayment.text(offer.priceItem(), offer.priceCount()));
            return;
        }
        UUID payment = player.getAbilities().instabuild ? null : store.hold(player.getUUID(), offer.priceItem(), offer.priceCount());
        int delay = choice.settings.get(ServiceValue.DELAY) * 20;
        store.startCooldown(choice.npc.getUUID(), player.getUUID(), now, choice.settings.get(ServiceValue.COOLDOWN));
        missions.add(new Mission(choice.npc, player.getUUID(), spot, shell, offer.amount(), payment, now + delay));
        warn(player.serverLevel(), spot, (float) (SCATTER + NpcBlastSafety.reach(shell)), delay);
        NpcServices.say(choice.npc, player, "fire_called", choice.settings.get(ServiceValue.DELAY));
    }

    private void warn(ServerLevel level, Vec3 spot, float radius, int ticks)
    {
        AttackWarningPacket packet = new AttackWarningPacket(warningId--, spot, radius, ticks);
        if (warningId == Integer.MIN_VALUE)
            warningId = -1;
        for (ServerPlayer player : level.players())
        {
            if (player.distanceToSqr(spot) < WARNED * WARNED)
                NpcNetwork.sendTo(player, packet);
        }
        level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 6F, 0.5F);
    }

    /** @return whether shells are still to come */
    private static boolean fire(MinecraftServer server, ServiceStore store, Mission mission, long now)
    {
        if (!mission.npc.isAlive() || mission.npc.isKilled() || mission.npc.isRemoved())
        {
            if (!mission.fired)
            {
                store.refund(mission.payment);
                NpcServices.say(mission.npc, server.getPlayerList().getPlayer(mission.player), "fire_cancelled");
            }
            return false;
        }
        if (now < mission.next)
            return true;
        mission.next = now + SHELL_INTERVAL;
        mission.left--;
        if (launch(mission))
        {
            mission.fired = true;
            store.spend(mission.payment);
            return mission.left > 0;
        }
        if (!mission.fired)
            store.refund(mission.payment);
        return false;
    }

    private static boolean launch(Mission mission)
    {
        ServerLevel level = (ServerLevel) mission.npc.level();
        double angle = level.random.nextDouble() * Math.PI * 2D;
        double offset = Math.sqrt(level.random.nextDouble()) * SCATTER;
        double y = Math.min(mission.target.y + HEIGHT, level.getMaxBuildHeight() + 32D);
        Vec3 origin = new Vec3(mission.target.x + Math.cos(angle) * offset, y, mission.target.z + Math.sin(angle) * offset);
        return FlansProjectiles.prepare(mission.npc, mission.shell.copy(), ItemStack.EMPTY, null, null, false, new ProjectileParameters(0, false, 0F, 0F, 1F))
            .map(shot -> !shot.launch(origin, new Vec3(0D, -1D, 0D), false).isEmpty()).orElse(false);
    }

    void clear()
    {
        pointing.clear();
        missions.clear();
    }
}
