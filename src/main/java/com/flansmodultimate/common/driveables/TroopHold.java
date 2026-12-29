package com.flansmodultimate.common.driveables;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.bot.FlanBot;
import com.flansmodultimate.common.types.BotType;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;

/**
 * The Labjac fork's troop transport. A driveable with a {@code troopCapacity} has as many hidden, shielded hold seats, after its
 * authored seats, at its {@code DeploymentPoint}. The hold comes full of {@code troopType} soldiers, kept as a count until the
 * driver deploys them. Any soldier that boards takes a hold seat itself and comes out as it went in. The driver holds the
 * deploy key to put the troops out one by one at the deployment point, and the recall key to take the soldiers waiting there
 * back aboard. One per driveable; its order is server side and transient.
 */
public final class TroopHold
{
    /** Most soldiers one hold takes. */
    public static final int MAX_CAPACITY = 32;
    /** The fork's search range of an evil machine without {@code evilRange}, in blocks. */
    public static final int DEFAULT_EVIL_RANGE = 188;
    /** Ticks between two soldiers getting out or in, as in the fork. */
    public static final int ORDER_INTERVAL = 5;
    /** How far from the deployment point soldiers are taken back aboard, in blocks. */
    public static final double BOARDING_REACH = 4D;
    /** Most deployed soldiers one player may have at once, as in the fork. */
    public static final int MAX_DEPLOYED_PER_PLAYER = 10;
    /** Range of the deploy and recall sounds, in blocks, as in the fork. */
    private static final double SOUND_RANGE = 25D;

    /** Rules by which other mods let their entities board a player's hold, such as an NPC following that player. */
    private static final List<BiPredicate<LivingEntity, Player>> BOARDING_RULES = new CopyOnWriteArrayList<>();

    /** What the driver is having the troops do. */
    public enum Order
    {
        NONE,
        DEPLOY,
        RECALL
    }

    private Order order = Order.NONE;
    @Nullable
    private UUID orderedBy;
    /** The last player who drove, whom soldiers escaping a burning driveable follow. */
    @Nullable
    private UUID lastDriver;
    private int cooldown;
    private boolean openedDoor;

    /** Lets entities a rule accepts board the hold of a driveable the given player drives, besides that player's own soldiers. */
    public static void registerBoardingRule(BiPredicate<LivingEntity, Player> rule)
    {
        BOARDING_RULES.add(rule);
    }

    /** @return how many soldiers fit beside those aboard: the stock still counted plus the riders of hold seats */
    public static int freeRoom(int capacity, int stock, int riders)
    {
        return Math.max(0, capacity - Math.max(0, stock) - Math.max(0, riders));
    }

    /** @return the soldiers aboard: the stock still counted plus the riders of hold seats */
    public static int aboard(Driveable driveable)
    {
        DriveableData data = driveable.getDriveableData();
        return (data == null ? 0 : data.getStockTroops()) + countRiders(driveable);
    }

    /** @return how many more soldiers fit in the hold beside the stock and the riders */
    public static int freeRoom(Driveable driveable)
    {
        DriveableType type = driveable.getConfigType();
        DriveableData data = driveable.getDriveableData();
        return type == null || data == null ? 0 : freeRoom(type.getTroopCapacity(), data.getStockTroops(), countRiders(driveable));
    }

    /** @return whether one more soldier fits in the hold */
    public static boolean hasRoom(Driveable driveable)
    {
        return freeRoom(driveable) > 0;
    }

    /** The driver presses or releases the deploy or recall key. Server side. */
    public void setOrder(Player driver, Order requested, boolean held)
    {
        if (held)
        {
            order = requested;
            orderedBy = driver.getUUID();
            cooldown = 0;
        }
        else if (order == requested)
            order = Order.NONE;
    }

    /** Puts out or takes aboard one soldier every few ticks while the driver holds a key. Server side. */
    public void tick(Driveable driveable)
    {
        DriveableType type = driveable.getConfigType();
        if (type == null || type.getTroopCapacity() <= 0)
            return;
        Player driver = driveable.getControllingEntity() instanceof Player player ? player : null;
        if (driver != null)
            lastDriver = driver.getUUID();
        if (order != Order.NONE && (driver == null || !driver.getUUID().equals(orderedBy)))
            order = Order.NONE;
        updateDoor(driveable);
        if (order == Order.NONE || driver == null)
            return;
        if (cooldown > 0)
        {
            --cooldown;
            return;
        }
        boolean moved = order == Order.DEPLOY ? deployOne(driveable, type, driver) : recallOne(driveable, type, driver);
        if (moved)
            cooldown = ORDER_INTERVAL;
    }

    /** The doors stand open while troops get out or in, and close again after, as in the fork. */
    private void updateDoor(Driveable driveable)
    {
        if (order != Order.NONE && !driveable.isDoorOpen())
        {
            driveable.setDoorOpen(true);
            openedDoor = true;
        }
        else if (order == Order.NONE && openedDoor)
        {
            driveable.setDoorOpen(false);
            openedDoor = false;
        }
    }

    /** @return whether one more soldier gets out of a burning driveable: the last one aboard dies with it, as in the fork */
    static boolean mayEscape(int aboard)
    {
        return aboard > 1;
    }

    /**
     * One soldier gets out of a burning driveable, whatever its driver ordered. The stock's soldiers follow the last player who
     * drove it, or its owner, and stay aboard while neither is in the level.
     */
    public void escapeOne(Driveable driveable, @Nullable UUID owner)
    {
        DriveableType type = driveable.getConfigType();
        if (type == null || type.getTroopCapacity() <= 0 || !mayEscape(aboard(driveable)) || putOutRider(driveable, type))
            return;
        UUID leader = lastDriver == null ? owner : lastDriver;
        Player player = leader == null ? null : driveable.level().getPlayerByUUID(leader);
        if (player != null && driveable.level() instanceof ServerLevel level)
            deployFromStock(driveable, type, player, level);
    }

    /** A soldier riding in the hold gets out first; then one of the stock, as a new soldier of the hold's bot type. */
    private static boolean deployOne(Driveable driveable, DriveableType type, Player driver)
    {
        if (putOutRider(driveable, type))
            return true;
        DriveableData data = driveable.getDriveableData();
        if (data == null || data.getStockTroops() <= 0 || BotType.getBotType(type.getTroopType()) == null || !(driveable.level() instanceof ServerLevel level))
            return false;
        if (countDeployed(level, driver) >= MAX_DEPLOYED_PER_PLAYER)
        {
            driver.displayClientMessage(Component.translatable("message.flansmodultimate.troops.too_many", MAX_DEPLOYED_PER_PLAYER), true);
            return false;
        }
        return deployFromStock(driveable, type, driver, level);
    }

    private static boolean putOutRider(Driveable driveable, DriveableType type)
    {
        for (int index = type.getFirstTroopHoldSeat(); index < type.getSeats().size(); index++)
        {
            Seat seat = driveable.getSeat(index);
            if (seat != null && seat.getFirstPassenger() instanceof LivingEntity rider)
            {
                rider.stopRiding();
                playSound(driveable, type.getDeployTroopSound());
                return true;
            }
        }
        return false;
    }

    private static boolean deployFromStock(Driveable driveable, DriveableType type, Player driver, ServerLevel level)
    {
        DriveableData data = driveable.getDriveableData();
        BotType botType = BotType.getBotType(type.getTroopType());
        if (data == null || data.getStockTroops() <= 0 || botType == null)
            return false;
        FlanBot soldier = FlanBot.place(level, botType, deploymentPoint(driveable, type), driver);
        if (soldier == null)
            return false;
        data.setStockTroops(data.getStockTroops() - 1);
        playSound(driveable, type.getDeployTroopSound());
        return true;
    }

    /** The nearest soldier waiting at the deployment point that may board takes a free hold seat. */
    private static boolean recallOne(Driveable driveable, DriveableType type, Player driver)
    {
        Seat seat = freeSeat(driveable, type);
        if (seat == null || !hasRoom(driveable))
            return false;
        Vec3 point = deploymentPoint(driveable, type);
        AABB reach = new AABB(point, point).inflate(BOARDING_REACH);
        LivingEntity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : driveable.level().getEntitiesOfClass(LivingEntity.class, reach, entity -> mayBoard(entity, driver)))
        {
            double distance = candidate.distanceToSqr(point);
            if (distance < nearestDistance)
            {
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        if (nearest == null || !nearest.startRiding(seat))
            return false;
        playSound(driveable, type.getRemountTroopSound());
        return true;
    }

    /** The player's own soldiers, and whatever a registered rule lets board for that player. */
    static boolean mayBoard(LivingEntity entity, Player driver)
    {
        if (!entity.isAlive() || entity.isPassenger() || entity instanceof Player)
            return false;
        if (entity instanceof FlanBot bot && bot.isOwnedBy(driver))
            return true;
        return BOARDING_RULES.stream().anyMatch(rule -> rule.test(entity, driver));
    }

    @Nullable
    private static Seat freeSeat(Driveable driveable, DriveableType type)
    {
        for (int index = type.getFirstTroopHoldSeat(); index < type.getSeats().size(); index++)
        {
            Seat seat = driveable.getSeat(index);
            if (seat != null && seat.isAlive() && seat.getPassengers().isEmpty())
                return seat;
        }
        return null;
    }

    private static int countRiders(Driveable driveable)
    {
        DriveableType type = driveable.getConfigType();
        if (type == null)
            return 0;
        int riders = 0;
        for (int index = type.getFirstTroopHoldSeat(); index < type.getSeats().size(); index++)
        {
            Seat seat = driveable.getSeat(index);
            if (seat != null && !seat.getPassengers().isEmpty())
                ++riders;
        }
        return riders;
    }

    /** @return how many soldiers fight for the player on foot */
    public static int countDeployed(ServerLevel level, Player driver)
    {
        int count = 0;
        for (FlanBot bot : level.getEntities(FlansModEntities.botEntity.get(), entity -> entity.isAlive() && entity.isOwnedBy(driver)))
        {
            if (!bot.isPassenger())
                ++count;
        }
        return count;
    }

    private static Vec3 deploymentPoint(Driveable driveable, DriveableType type)
    {
        return type.getTroopCapacity() > 0 ? driveable.getSeatWorldPosition(type.getFirstTroopHoldSeat()) : driveable.position();
    }

    private static void playSound(Driveable driveable, String sound)
    {
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(driveable, SOUND_RANGE, sound, false);
    }
}
