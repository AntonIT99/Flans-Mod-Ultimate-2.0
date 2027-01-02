package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.guns.EnumSpreadPattern;
import com.flansmodultimate.common.guns.FireableGun;
import com.flansmodultimate.common.guns.FiredShot;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.DynamicReference;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** What a round that carries submunitions lets go. */
class SubmunitionTest
{
    private static final IContentProvider PACK = new ContentPack("submunitions", Path.of("build", "test-packs", "submunitions"));
    private static final Vec3 FORWARD = new Vec3(0D, 0D, 1D);
    private static final Map<String, DynamicReference> REGISTERED = new HashMap<>();
    private static final GunType GUN = new LauncherType();
    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        // ContentManager reads the game and config folders as it initializes, and the loader does not set them here.
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            ContentLoadingConfig.isShowAllParsingIssuesInErrorLog();
            content = mockStatic(ContentManager.class);
        }
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, REGISTERED));
        GUN.onItemRegistration(GUN.getShortName());
    }

    @AfterAll
    static void releaseContentManager()
    {
        InfoType.getInfoTypes().values().removeIf(type -> type == GUN || type.getContentPack() == PACK);
        content.close();
    }

    @Test
    void everySubmunitionIsAnEntityOfItsOwnOnAWayOfItsOwn()
    {
        type("plainBomblet");
        try (Fixture fixture = new Fixture())
        {
            List<Bullet> released = fixture.release(fixture.bullet(type("cluster", "HasSubmunitions true", "Submunition plainBomblet", "NumSubmunitions 12", "SubmunitionSpread 20")));
            assertEquals(12, released.size());
            Set<Entity> entities = Collections.newSetFromMap(new IdentityHashMap<>());
            entities.addAll(released);
            assertEquals(12, entities.size(), "a level takes each entity only once");
            assertEquals(12, released.stream().map(Entity::getDeltaMovement).distinct().count());
        }
    }

    @Test
    void theRoundThatCarriesTheSubmunitionsDecidesHowFarTheyScatter()
    {
        type("scatteringBomblet", "SubmunitionSpread 40");
        try (Fixture fixture = new Fixture())
        {
            BulletType tight = type("tightCluster", "HasSubmunitions true", "Submunition scatteringBomblet", "NumSubmunitions 3", "SubmunitionSpread 0");
            Bullet carrier = fixture.bullet(tight);
            for (Bullet bomblet : fixture.release(carrier))
            {
                assertEquals(0F, bomblet.firedShot.getFireableGun().getSpread());
                assertEquals(1D, bomblet.getDeltaMovement().normalize().dot(carrier.velocity.normalize()), 1.0E-6D);
            }
            BulletType wide = type("wideCluster", "HasSubmunitions true", "Submunition scatteringBomblet", "NumSubmunitions 3", "SubmunitionSpread 25");
            fixture.release(fixture.bullet(wide)).forEach(bomblet -> assertEquals(25F, bomblet.firedShot.getFireableGun().getSpread()));
        }
    }

    @Test
    void submunitionsWithSubmunitionsOfTheirOwnReleaseThemToo()
    {
        type("backBlast");
        type("warhead", "HasSubmunitions true", "Submunition backBlast", "NumSubmunitions 2");
        try (Fixture fixture = new Fixture())
        {
            List<Bullet> warheads = fixture.release(fixture.bullet(type("tandem", "HasSubmunitions true", "Submunition warhead", "NumSubmunitions 2")));
            assertEquals(2, warheads.size());
            warheads.forEach(warhead -> assertEquals(2, fixture.release(warhead).size()));
        }
    }

    /** Tyrants and Plebeians' sabot shells name themselves as their submunition; released again and again, they would multiply without end. */
    @Test
    void submunitionsThatLeadBackToThemselvesAreReleasedOnlyOnce()
    {
        BulletType sabot = type("sabot", "HasSubmunitions true", "Submunition sabot", "NumSubmunitions 7");
        BulletType first = type("first", "HasSubmunitions true", "Submunition second", "NumSubmunitions 3");
        type("second", "HasSubmunitions true", "Submunition first", "NumSubmunitions 3");
        try (Fixture fixture = new Fixture())
        {
            List<Bullet> penetrators = fixture.release(fixture.bullet(sabot));
            assertEquals(7, penetrators.size());
            penetrators.forEach(penetrator -> assertEquals(0, fixture.release(penetrator).size()));
            fixture.release(fixture.bullet(first)).forEach(second -> assertEquals(0, fixture.release(second).size()));

            CompoundTag saved = new CompoundTag();
            penetrators.get(0).addAdditionalSaveData(saved);
            Bullet restored = new Bullet(EntityType.SNOWBALL, fixture.world.level);
            restored.readAdditionalSaveData(saved);
            restored.velocity = FORWARD;
            assertNotNull(restored.firedShot.getFireableGun());
            assertEquals(0, fixture.release(restored).size(), "also after the world was saved and loaded");
        }
    }

    private static BulletType type(String shortName, String... lines)
    {
        List<String> definition = new ArrayList<>(List.of(lines));
        definition.add("ShortName " + shortName);
        BulletType type = new BulletType();
        type.load(new TypeFile(shortName, EnumType.BULLET, PACK, definition));
        type.onItemRegistration(type.getOriginalShortName());
        REGISTERED.put(type.getOriginalShortName(), new DynamicReference(type.getOriginalShortName()));
        return type;
    }

    /** A registered weapon, which a saved round finds again by its name. */
    private static final class LauncherType extends GunType
    {
        @Override
        @NotNull
        public String getShortName()
        {
            return "submunitionLauncher";
        }
    }

    /** Leaves everything real but the constructor of a fired round, which needs the registered entity type. */
    private static final class Fixture implements AutoCloseable
    {
        private final EntityTestWorld world = new EntityTestWorld();
        private final MockedStatic<ShootableFactory> factory = mockStatic(ShootableFactory.class, CALLS_REAL_METHODS);
        private final List<Bullet> added = new ArrayList<>();

        private Fixture()
        {
            factory.when(() -> ShootableFactory.createShootable(any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenAnswer(call -> bullet(call.getArgument(2), call.getArgument(1), call.getArgument(4)));
            when(world.level.addFreshEntity(any())).thenAnswer(call -> added.add(call.getArgument(0)));
        }

        private Bullet bullet(BulletType type)
        {
            return bullet(type, new FireableGun(GUN, 1F, 3F, 3F, EnumSpreadPattern.CIRCLE), FORWARD);
        }

        private Bullet bullet(BulletType type, FireableGun gun, Vec3 direction)
        {
            Bullet bullet = new Bullet(EntityType.SNOWBALL, world.level);
            bullet.setShortName(type.getShortName());
            bullet.configType = type;
            bullet.firedShot = new FiredShot(gun, type, null, null, 0);
            bullet.setArrowHeading(direction, bullet.firedShot.getSpread(), 3F, bullet.firedShot.getSpreadPattern());
            return bullet;
        }

        private List<Bullet> release(Bullet carrier)
        {
            added.clear();
            carrier.deploySubmunitions(world.level);
            return List.copyOf(added);
        }

        @Override
        public void close()
        {
            factory.close();
            world.close();
        }
    }
}
