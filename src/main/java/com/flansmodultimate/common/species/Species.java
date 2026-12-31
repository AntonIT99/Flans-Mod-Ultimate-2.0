package com.flansmodultimate.common.species;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.species.ISpeciesEntity;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.SpeciesType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Decides which species counts for a living entity: that of a worn armor, else the one of the player or soldier, else human.
 * Works on both sides.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Species
{
    /** How loud vanilla plays the steps on most blocks */
    private static final float STEP_VOLUME = 0.15F;
    private static final int MAX_RESOLVED = 1024;
    private static final Map<String, BodyState> RESOLVED = new ConcurrentHashMap<>();

    public static BodyState of(LivingEntity entity)
    {
        BodyState worn = ofArmor(entity);
        if (worn != null)
            return worn;
        if (entity instanceof Player player)
            return SpeciesChoices.get(player);
        if (entity instanceof ISpeciesEntity addon)
        {
            String own = addon.flansmodultimateSpecies();
            return own.isEmpty() ? BodyState.HUMAN : resolve(own);
        }
        return entity instanceof ISpeciesSource source ? source.flansmodultimateOwnSpecies() : BodyState.HUMAN;
    }

    /** What a species written as text makes of whoever has it. Asked for many times a tick, so the answers are kept. */
    private static BodyState resolve(String text)
    {
        BodyState known = RESOLVED.get(text);
        if (known != null)
            return known;
        BodyState state = SpeciesChoice.parse(text).resolve();
        if (RESOLVED.size() >= MAX_RESOLVED)
            RESOLVED.clear();
        RESOLVED.put(text, state);
        return state;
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

    /** Whether the species' body is the worn armor or a model of another shape, so that nothing of the entity's own body is drawn. */
    public static boolean hidesBody(LivingEntity entity)
    {
        return of(entity).hidesBody();
    }

    /**
     * Whether the entity is invisible, and not only its own body because that of its species is drawn in its place. A Custom NPC
     * reports both the same way.
     */
    public static boolean isUnseen(Entity entity)
    {
        return entity.isInvisible() && (entity instanceof Player || !(entity instanceof LivingEntity living && hidesBody(living)));
    }

    /** Whether the piece worn in a slot is left undrawn because it does not fit the body. It protects all the same. */
    public static boolean hidesArmor(LivingEntity entity, EquipmentSlot slot, ItemStack piece)
    {
        BodyState state = of(entity);
        if (state.species() == null)
            return false;
        // The armor that makes the species always fits, unless the species has a shape no armor is made for.
        boolean own = state.armor() != null && piece.getItem() instanceof CustomArmorItem armor && armor.getConfigType() == state.armor();
        if (own && !state.species().isFreeBody())
            return false;
        return !own && !state.drawsOtherArmor() || state.species().getArmorFit().hides(slot, piece) && !hasModelFor(piece, state.species());
    }

    /** Whether an armor brings a model for a species, and so fits a body that others do not. */
    private static boolean hasModelFor(ItemStack piece, SpeciesType species)
    {
        return piece.getItem() instanceof CustomArmorItem armor && armor.getConfigType().getSpeciesModel(species) != null;
    }

    /** Whether the player can be every species that is a worn armor in every era: in creative mode or with the give command. */
    public static boolean ignoresEras(Player player)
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
