package com.flansmodultimate.common.species;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.SpeciesType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

/**
 * Decides which species counts for a living entity: that of a worn armor, else the one the player has chosen, else human.
 * Works on both sides.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Species
{
    /** How loud vanilla plays the steps on most blocks */
    private static final float STEP_VOLUME = 0.15F;

    public static BodyState of(LivingEntity entity)
    {
        BodyState worn = ofArmor(entity);
        if (worn != null)
            return worn;
        return entity instanceof Player player ? SpeciesChoices.get(player) : BodyState.HUMAN;
    }

    /** What worn armor makes of the entity, or null when none of it brings a species. Broken armor and armor that is switched off do not count. */
    @Nullable
    public static BodyState ofArmor(LivingEntity entity)
    {
        for (ItemStack worn : entity.getArmorSlots())
        {
            if (!(worn.getItem() instanceof CustomArmorItem armor))
                continue;
            BodyState state = armor.getConfigType().getBodyState();
            if (state != null && !armor.isInactive(worn, entity))
                return state;
        }
        return null;
    }

    /** Whether the species' body is the worn armor, so that nothing of the entity's own body is drawn. */
    public static boolean hidesBody(LivingEntity entity)
    {
        BodyState worn = ofArmor(entity);
        return worn != null && worn.hidesBody();
    }

    /**
     * Whether the entity is invisible, and not only its own body because a worn armor is drawn in its place. A Custom NPC
     * reports both the same way.
     */
    public static boolean isUnseen(Entity entity)
    {
        return entity.isInvisible() && (entity instanceof Player || !(entity instanceof LivingEntity living && hidesBody(living)));
    }

    /** Whether a worn piece is left undrawn because it does not fit the body. It protects all the same. */
    public static boolean hidesArmor(LivingEntity entity, ItemStack piece)
    {
        BodyState worn = ofArmor(entity);
        return worn != null && !worn.drawsOtherArmor() && !(piece.getItem() instanceof CustomArmorItem armor && armor.getConfigType() == worn.armor());
    }

    /** Whether the player can be every species that is a worn armor without carrying the armor, and in every era. */
    public static boolean hasEveryArmorBody(Player player)
    {
        return player.isCreative() || player.hasPermissions(2);
    }

    /** Plays the step the entity's species has, if it has one of its own. */
    public static boolean playStep(LivingEntity entity)
    {
        SpeciesType species = of(entity).species();
        if (species == null || species.getStepSound().isBlank())
            return false;
        return FlansMod.getSoundEvent(species.getStepSound()).map(sound ->
        {
            entity.playSound(sound.get(), STEP_VOLUME, 1F);
            return true;
        }).orElse(false);
    }

    /** Whether the entity's species has a trait. */
    public static boolean has(LivingEntity entity, Predicate<SpeciesType> trait)
    {
        SpeciesType species = of(entity).species();
        return species != null && trait.test(species);
    }
}
