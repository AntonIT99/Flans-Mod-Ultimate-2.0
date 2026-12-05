package com.wolffsmod.npcs.gametest;

import com.flansmodultimate.common.entity.AAGun;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.guns.FiredShot;
import com.flansmodultimate.common.item.AAGunItem;
import com.flansmodultimate.common.item.DriveableItem;
import com.flansmodultimate.common.raytracing.MovingBlockImpulse;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.ShootableType;
import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Explosions, vehicle weight and tie-downs on Sable structures. The run loads Sable only with {@code -PwithSable};
 * without it every test here passes without doing anything.
 * <p>
 * The scenes are built in force-loaded chunks at the world origin rather than at the test's own position. The test
 * server places tests at random, millions of blocks out, where Sable's single-precision physics moves in steps of a
 * quarter block or more and resting contact stops being reproducible.
 */
@SuppressWarnings("java:S2187") // Minecraft discovers @GameTest methods; these are not JUnit tests.
@GameTestHolder("flansmodultimate")
@PrefixGameTestTemplate(false)
public class SableDeckGameTests
{
    private static final Logger LOG = LogUtils.getLogger();
    /** Ground level of the scene: the first air block above the flat world's surface. */
    private static final BlockPos SCENE = new BlockPos(8, -60, 8);
    private static final int FORCED_CHUNKS = 4;
    /** Height above the ground at which decks are dropped, out of a blast's reach of it. */
    private static final int DROP = 40;
    private static final String CHARGE = "44_SatchelCharge";
    private static final String TANK = "44_M4Sherman";
    private static final String SHELL = "ShellNATO120mmDM53LKE";
    private static final String DECK_GUN = "Skyshield";
    private static final int ROUNDS = 20;
    /** Offset of the undisturbed deck, well beyond the charge's reach. */
    private static final int CONTROL_Z = 30;

    /** A blast pushes a deck it cannot break, away from itself. */
    @GameTest(template = "npc_empty", batch = "sable_blast_push", timeoutTicks = 200)
    public static void blastPushesAnUnbreakableDeckAway(GameTestHelper helper)
    {
        blast(helper, Blocks.OBSIDIAN, (before, after, lift) ->
        {
            helper.assertTrue(after.mass() == before, "Obsidian must survive the blast, mass went from " + before + " to " + after.mass());
            helper.assertTrue(lift > 0.1D, "A blast below the deck must push it up against its fall, lift was " + lift);
        });
    }

    /** A blast breaks the blocks of a deck it can break, and pushes what is left. */
    @GameTest(template = "npc_empty", batch = "sable_blast_break", timeoutTicks = 200)
    public static void blastBreaksAPlankDeck(GameTestHelper helper)
    {
        blast(helper, Blocks.OAK_PLANKS, (before, after, lift) ->
        {
            helper.assertTrue(after.mass() < before, "Planks must break, mass stayed at " + after.mass());
            helper.assertTrue(lift > 0.1D, "A blast below the deck must push it up against its fall, lift was " + lift);
        });
    }

    /** Rounds stopped by a deck hand it their momentum. */
    @GameTest(template = "npc_empty", batch = "sable_shot_impact", timeoutTicks = 200)
    public static void shotsPushTheDeckTheyHit(GameTestHelper helper)
    {
        ServerLevel level = helper.getLevel();
        pair(helper, Blocks.OBSIDIAN, struck ->
        {
            FiredShot shot = shell(helper);
            for (int round = 0; shot != null && round < ROUNDS; round++)
                MovingBlockImpulse.impact(level, BlockPos.containing(struck.grid()), struck.position().add(0D, -0.5D, 0D), shot, new Vec3(0D, 1D, 0D), 1D);
        }, (before, after, lift) -> helper.assertTrue(lift > 0.05D, "Shells striking the deck from below must lift it, lift was " + lift));
    }

    /** A gun mounted on a deck pushes the deck back as it fires. */
    @GameTest(template = "npc_empty", batch = "sable_recoil", timeoutTicks = 200)
    public static void deckGunRecoilPushesItsDeck(GameTestHelper helper)
    {
        pair(helper, Blocks.OBSIDIAN, struck ->
        {
            FiredShot shot = shell(helper);
            Entity gun = deckGun(helper, struck);
            if (shot != null && gun != null)
                MovingBlockImpulse.recoil(gun, gun.position(), shot, new Vec3(0D, -1D, 0D), ROUNDS);
        }, (before, after, lift) -> helper.assertTrue(lift > 0.05D, "A deck gun firing downwards must lift its deck, lift was " + lift));
    }

    /** A gun kept in a deck's own grid is hurt by a blast in the world beside it. */
    @GameTest(template = "npc_empty", batch = "sable_deck_gun_blast", timeoutTicks = 200)
    public static void blastHurtsAGunMountedOnADeck(GameTestHelper helper)
    {
        ServerLevel level = helper.getLevel();
        AAGun[] mounted = new AAGun[1];
        int[] health = new int[1];
        pair(helper, Blocks.OBSIDIAN, struck ->
        {
            ShootableType charge = charge(helper);
            if (charge != null && deckGun(helper, struck) instanceof AAGun gun)
            {
                mounted[0] = gun;
                health[0] = gun.getHealth();
                new FlanExplosion(level, null, null, charge, struck.position().x + 3D, struck.position().y + 2.5D, struck.position().z, false);
            }
        }, (before, after, lift) ->
        {
            helper.assertTrue(mounted[0] != null, "The gun was not mounted");
            LOG.info("[SableDeck] deck gun at {} health {} -> {}", mounted[0].position(), health[0], mounted[0].getHealth());
            helper.assertTrue(mounted[0].getX() > 1.0E6D, "The gun must live in the deck's grid, stood at " + mounted[0].position());
            helper.assertTrue(mounted[0].getHealth() < health[0], "The blast must hurt the deck gun, health stayed " + health[0]);
        });
    }

    /** A tank parked on one end of a beam balanced on a single block tips that end down. */
    @GameTest(template = "npc_empty", batch = "sable_weight", timeoutTicks = 300)
    public static void tankTipsABalancedBeamTowardsItself(GameTestHelper helper)
    {
        if (!prepare(helper))
            return;
        ServerLevel level = helper.getLevel();
        for (int z = -1; z <= 1; z++)
        {
            level.setBlockAndUpdate(at(0, 0, z), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(at(0, 1, z), Blocks.STONE.defaultBlockState());
        }
        assemble(level, Blocks.OAK_PLANKS, at(-7, 2, -1), at(7, 2, 1));
        helper.runAfterDelay(60, () ->
        {
            Vec3 spawn = Vec3.atBottomCenterOf(at(-5, 3, 0)).add(0D, 0.2D, 0D);
            Driveable tank = spawn(helper, spawn);
            if (tank == null)
                return;
            helper.runAfterDelay(100, () ->
            {
                List<SableProbe.Deck> decks = SableProbe.decks(level, area());
                double tilt = decks.isEmpty() ? 0D : decks.get(0).tiltZ();
                double sunk = spawn.y - tank.getY();
                LOG.info("[SableDeck] beam tilt {} tank sank {} decks {}", tilt, sunk, decks);
                tank.discard();
                clear(level);
                helper.assertTrue(decks.size() == 1, "Expected the beam alone, found " + decks.size() + " structures");
                // Positive about z lifts the east end, so the tank's west end goes down.
                helper.assertTrue(tilt > 0.05D, "The beam must tip towards the tank, tilt was " + tilt);
                helper.assertTrue(sunk > 0.5D, "The tank must ride its end of the beam down, sank " + sunk);
                helper.succeed();
            });
        });
    }

    /** A lashed tank stays lashed, and where it stands, when its half of the deck becomes a structure of its own. */
    @GameTest(template = "npc_empty", batch = "sable_split", timeoutTicks = 300)
    public static void lashedTankFollowsItsHalfOfASplitDeck(GameTestHelper helper)
    {
        if (!prepare(helper))
            return;
        ServerLevel level = helper.getLevel();
        assemble(level, Blocks.OAK_PLANKS, at(-6, 0, -4), at(6, 0, 4));
        helper.runAfterDelay(40, () ->
        {
            Driveable tank = spawn(helper, Vec3.atBottomCenterOf(at(0, 1, 0)).add(0D, 0.2D, 0D));
            if (tank == null)
                return;
            helper.runAfterDelay(40, () ->
            {
                // A mock that joins the player list is sent Sable's login payloads and has no connection to take them.
                Player crew = helper.makeMockPlayer(GameType.SURVIVAL);
                crew.setPos(tank.getX(), tank.getY(), tank.getZ() - 3D);
                crew.setShiftKeyDown(true);
                tank.interact(crew, InteractionHand.MAIN_HAND);
                crew.discard();
                BlockPos support = tank.tieDownSupport();
                if (support == null)
                {
                    tank.discard();
                    clear(level);
                    helper.fail("Crouch and interact must lash the tank to the deck");
                    return;
                }
                Vec3 stood = tank.position();
                // The deck's grid is not turned, so a line across z parts it in two. Sable keeps the low side in the old
                // structure, so cutting west of the support puts the tank's half into the new one.
                for (int z = -12; z <= 12; z++)
                    level.setBlockAndUpdate(support.offset(-3, 0, z), Blocks.AIR.defaultBlockState());
                helper.runAfterDelay(40, () ->
                {
                    int parts = SableProbe.decks(level, area()).size();
                    BlockPos moved = tank.tieDownSupport();
                    double drift = tank.position().distanceTo(stood);
                    LOG.info("[SableDeck] split parts {} support {} -> {} drift {}", parts, support, moved, drift);
                    tank.discard();
                    clear(level);
                    helper.assertTrue(parts == 2, "The cut must leave two structures, found " + parts);
                    helper.assertTrue(moved != null, "The tank must stay lashed through the split");
                    helper.assertTrue(!support.equals(moved), "The tank's half must have become a structure of its own, support stayed " + support);
                    helper.assertTrue(drift < 0.5D, "The tank must stay where it stood, moved " + drift);
                    helper.succeed();
                });
            });
        });
    }

    private interface Verdict
    {
        /** @param lift how much less fast the deck falls than an undisturbed one dropped with it, in blocks per second */
        void check(double massBefore, SableProbe.Deck after, double lift);
    }

    /** Detonates a charge below one of two decks dropped side by side. */
    private static void blast(GameTestHelper helper, Block material, Verdict verdict)
    {
        ServerLevel level = helper.getLevel();
        pair(helper, material, struck ->
        {
            ShootableType charge = charge(helper);
            if (charge != null)
                new FlanExplosion(level, null, null, charge, struck.position().x, struck.position().y - 3.5D, struck.position().z, false);
        }, verdict);
    }

    /** Drops two decks side by side, acts on one of them a few ticks later and judges it against the other five ticks on. */
    private static void pair(GameTestHelper helper, Block material, Consumer<SableProbe.Deck> act, Verdict verdict)
    {
        if (!prepare(helper))
            return;
        ServerLevel level = helper.getLevel();
        // Wider than the charge reaches, so a breakable deck keeps its rim.
        assemble(level, material, at(-6, DROP, -6), at(6, DROP, 6));
        assemble(level, material, at(-6, DROP, CONTROL_Z - 6), at(6, DROP, CONTROL_Z + 6));
        helper.runAfterDelay(5, () ->
        {
            SableProbe.Deck struck = heaviest(SableProbe.decks(level, area()), true);
            SableProbe.Deck control = heaviest(SableProbe.decks(level, area()), false);
            if (struck == null || control == null)
            {
                clear(level);
                helper.fail("Expected two assembled decks, found " + SableProbe.decks(level, area()).size());
                return;
            }
            double mass = struck.mass();
            act.accept(struck);
            helper.runAfterDelay(5, () ->
            {
                List<SableProbe.Deck> decks = SableProbe.decks(level, area());
                SableProbe.Deck after = heaviest(decks, true);
                SableProbe.Deck undisturbed = heaviest(decks, false);
                double lift = after == null || undisturbed == null ? Double.NaN : after.velocity().y - undisturbed.velocity().y;
                LOG.info("[SableDeck] {} mass {} -> {}, control {}, lift {}", material, mass, after, undisturbed, lift);
                try
                {
                    helper.assertTrue(after != null && undisturbed != null, "A deck is gone");
                    helper.assertTrue(undisturbed.mass() == mass, "The control deck must be out of reach, mass " + undisturbed.mass());
                    verdict.check(mass, after, lift);
                }
                finally
                {
                    clear(level);
                }
                helper.succeed();
            });
        });
    }

    @Nullable
    private static ShootableType charge(GameTestHelper helper)
    {
        ShootableType charge = InfoType.getInfoTypes().values().stream().filter(candidate -> candidate.getShortName().equalsIgnoreCase(CHARGE)).filter(ShootableType.class::isInstance)
            .map(ShootableType.class::cast).findFirst().orElse(null);
        if (charge == null)
            helper.fail("Missing bundled explosive " + CHARGE);
        return charge;
    }

    @Nullable
    private static FiredShot shell(GameTestHelper helper)
    {
        BulletType shell = InfoType.getInfoTypes().values().stream().filter(candidate -> candidate.getShortName().equalsIgnoreCase(SHELL)).filter(BulletType.class::isInstance)
            .map(BulletType.class::cast).findFirst().orElse(null);
        if (shell == null)
        {
            helper.fail("Missing bundled shell " + SHELL);
            return null;
        }
        FiredShot shot = new FiredShot(null, shell, null, null, 0);
        LOG.info("[SableDeck] shell {} g at {} blocks per tick", shot.getProjectileMass(), shot.getMuzzleVelocity());
        return shot;
    }

    /** Mounts an anti-aircraft gun in the deck's own grid, one block above its middle, as placing one on a deck does. */
    @Nullable
    private static Entity deckGun(GameTestHelper helper, SableProbe.Deck deck)
    {
        InfoType info = InfoType.getInfoTypes().values().stream().filter(candidate -> candidate.getShortName().equalsIgnoreCase(DECK_GUN)).findFirst().orElse(null);
        Entity gun = info != null && info.getItem() instanceof AAGunItem item ? item.spawnAAGun(helper.getLevel(), deck.grid().x, deck.grid().y + 0.5D, deck.grid().z, null) : null;
        if (gun == null)
            helper.fail("Could not mount bundled gun " + DECK_GUN);
        return gun;
    }

    /** The heaviest deck on the struck side of the scene, or on the control side. */
    private static SableProbe.Deck heaviest(List<SableProbe.Deck> decks, boolean struck)
    {
        double divide = SCENE.getZ() + CONTROL_Z / 2D;
        return decks.stream().filter(deck -> struck == deck.position().z < divide).max((a, b) -> Double.compare(a.mass(), b.mass())).orElse(null);
    }

    /** Whether Sable is loaded; the scene's chunks are then loaded and cleared of what an earlier run left. */
    private static boolean prepare(GameTestHelper helper)
    {
        if (!ModList.get().isLoaded("sable"))
        {
            helper.succeed();
            return false;
        }
        ServerLevel level = helper.getLevel();
        forceChunks(level, true);
        clear(level);
        forceChunks(level, true);
        return true;
    }

    private static void forceChunks(ServerLevel level, boolean forced)
    {
        int cx = SCENE.getX() >> 4;
        int cz = SCENE.getZ() >> 4;
        for (int x = -FORCED_CHUNKS; x <= FORCED_CHUNKS; x++)
            for (int z = -FORCED_CHUNKS; z <= FORCED_CHUNKS; z++)
                level.setChunkForced(cx + x, cz + z, forced);
    }

    private static BlockPos at(int x, int y, int z)
    {
        return SCENE.offset(x, y, z);
    }

    private static AABB area()
    {
        return new AABB(SCENE).inflate(56D, 120D, 56D);
    }

    private static void assemble(ServerLevel level, Block material, BlockPos from, BlockPos to)
    {
        BlockPos.betweenClosed(from, to).forEach(pos -> level.setBlockAndUpdate(pos, material.defaultBlockState()));
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput(),
            String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d", from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
    }

    private static Driveable spawn(GameTestHelper helper, Vec3 position)
    {
        InfoType info = InfoType.getInfoTypes().values().stream().filter(candidate -> candidate.getShortName().equalsIgnoreCase(TANK)).findFirst().orElse(null);
        Driveable driveable = info != null && info.getItem() instanceof DriveableItem<?, ?> item ? item.spawnDriveable(helper.getLevel(), position.x, position.y, position.z, 0F, null, null) : null;
        if (driveable == null)
        {
            clear(helper.getLevel());
            helper.fail("Could not place bundled driveable " + TANK + " at " + position);
        }
        return driveable;
    }

    /** Structures, vehicles and scene blocks outlive a batch unless removed, and every batch here uses the same spot. */
    private static void clear(ServerLevel level)
    {
        SableProbe.clear(level, area());
        level.getEntitiesOfClass(Driveable.class, area()).forEach(Driveable::discard);
        for (BlockPos pos : BlockPos.betweenClosed(at(-9, 0, -9), at(9, 5, CONTROL_Z + 9)))
            if (!level.isEmptyBlock(pos))
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        forceChunks(level, false);
    }
}
