package com.flansmodultimate.common.item;

import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.damage.MutableDamageContext;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Armor with {@code ProtectsAlone}, such as a droid worn as a single piece beside other armor. */
class SoleProtectionTest
{
    private final ArmorType droidType = mock(ArmorType.class);
    private final CustomArmorItem droid = mock(CustomArmorItem.class);
    private final ItemStack droidStack = worn(droid, droidType, 0.5, 0.8);
    private final ArmorType plateType = mock(ArmorType.class);
    private final ItemStack plateStack = worn(mock(CustomArmorItem.class), plateType, 0.34, 0.4);
    private final LivingEntity wearer = mock(LivingEntity.class);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void wear()
    {
        when(wearer.getArmorSlots()).thenReturn(List.of(plateStack, droidStack));
    }

    @Test
    void theKeyIsReadAndOffByDefault()
    {
        assertTrue(armor("Type Head", "ProtectsAlone True").isProtectsAlone());
        assertFalse(armor("Type Head").isProtectsAlone());
    }

    @Test
    void withoutTheKeyEveryPieceCounts()
    {
        assertTrue(SoleProtection.protects(plateStack, wearer));
        assertEquals(0F, shotDamage(), 1E-4F);
        assertEquals(1.6F, explosionDamage(), 1E-4F);
    }

    @Test
    void onlyThePieceThatProtectsAloneCounts()
    {
        when(droidType.isProtectsAlone()).thenReturn(true);

        assertTrue(SoleProtection.protects(droidStack, wearer));
        assertFalse(SoleProtection.protects(plateStack, wearer));
        assertEquals(2F, shotDamage(), 1E-4F);
        assertEquals(5F, explosionDamage(), 1E-4F);
    }

    @Test
    void severalPiecesWithTheKeyCountTogether()
    {
        when(droidType.isProtectsAlone()).thenReturn(true);
        when(plateType.isProtectsAlone()).thenReturn(true);

        assertTrue(SoleProtection.protects(droidStack, wearer));
        assertTrue(SoleProtection.protects(plateStack, wearer));
    }

    @Test
    void aBrokenPieceLeavesTheProtectionToTheOthers()
    {
        when(droidType.isProtectsAlone()).thenReturn(true);
        when(droid.isInactive(any(), any())).thenReturn(true);

        assertFalse(SoleProtection.protects(droidStack, wearer));
        assertTrue(SoleProtection.protects(plateStack, wearer));
    }

    /** What is left of a shot of 10 damage, which passes both steps of the Flan defense. */
    private float shotDamage()
    {
        Hit hit = new Hit(wearer, 10F);
        CustomArmorItem.applyOldArmorRatioSystem(hit, wearer);
        CustomArmorItem.applyArmorBulletDefense(hit, wearer);
        return hit.amount;
    }

    private float explosionDamage()
    {
        Hit hit = new Hit(wearer, 10F);
        CustomArmorItem.applyOldArmorRatioSystem(hit, wearer);
        return hit.amount;
    }

    private static ItemStack worn(CustomArmorItem item, ArmorType type, double defence, double bulletDefence)
    {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getItem()).thenReturn(item);
        when(item.getConfigType()).thenReturn(type);
        when(type.getDefence()).thenReturn(defence);
        when(type.getBulletDefence()).thenReturn(bulletDefence);
        return stack;
    }

    private static ArmorType armor(String... lines)
    {
        ArmorType type = new ArmorType();
        type.load(new TypeFile("droid", EnumType.ARMOR, new ContentPack("test", Path.of("build", "test-packs", "sole-protection")), List.of(lines)));
        return type;
    }

    private static final class Hit implements MutableDamageContext
    {
        private final LivingEntity entity;
        private float amount;

        private Hit(LivingEntity entity, float amount)
        {
            this.entity = entity;
            this.amount = amount;
        }

        @Override
        public LivingEntity entity()
        {
            return entity;
        }

        @Override
        public DamageSource source()
        {
            return null;
        }

        @Override
        public float amount()
        {
            return amount;
        }

        @Override
        public void setAmount(float amount)
        {
            this.amount = amount;
        }

        @Override
        public void cancel()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isCanceled()
        {
            return false;
        }
    }
}
