package com.flansmodultimate.common.species;

import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.SpeciesType;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

/**
 * What a living entity is at the moment. Everything that depends on the species asks {@link Species#of} for this.
 *
 * @param species
 *            the species, or null for a human and for any entity without one
 * @param skin
 *            name of the skin of the species, or an empty string for none
 * @param body
 *            its size and hit boxes
 * @param armor
 *            the worn armor that makes the entity this species, or null
 * @param look
 *            what they chose about their look within the species
 */
public record BodyState(@Nullable SpeciesType species, String skin, SpeciesBody body, @Nullable ArmorType armor, SpeciesLook look)
{
    public static final BodyState HUMAN = new BodyState(null, StringUtils.EMPTY, SpeciesBody.STANDARD, null);

    public BodyState(@Nullable SpeciesType species, String skin, SpeciesBody body, @Nullable ArmorType armor)
    {
        this(species, skin, body, armor, SpeciesLook.DEFAULT);
    }

    /** Whether they picked a player skin in place of one of the species. */
    public boolean hasTexture()
    {
        return !look.texture().isEmpty();
    }

    /** Whether the skin of the species is made for the narrow arms of the slim player model. The entity's own skin keeps the arms it was made for. */
    public boolean hasSlimArms()
    {
        return hasSkin() && look.female() && species.isFemaleSlim();
    }

    /** Whether the body is that of a woman, drawn with the skin the entity has anyway. */
    public boolean isFemaleInOwnSkin()
    {
        return look.female() && isInOwnSkin();
    }

    /** Whether the entity is a human of a look of its own, who is drawn with the skin the entity has anyway or a picked one. */
    public boolean isInOwnSkin()
    {
        return species != null && species == SpeciesType.human() && skin.isEmpty();
    }

    /** Whether the species gives the player model a skin, so that the entity's own one is not seen. */
    public boolean hasSkin()
    {
        return species != null && species.isHumanoidBody() && (hasTexture() || (species == SpeciesType.human() ? !skin.isEmpty() : !species.getSkinNames().isEmpty()));
    }

    /** Whether the entity is a human, whatever they look like. */
    public boolean isHuman()
    {
        return species == null || species == SpeciesType.human();
    }

    /** Whether the entity's own body is not drawn, because the worn armor or a model of another shape is the body. */
    public boolean hidesBody()
    {
        return species != null && (species.isFreeBody() || armor != null && species.isArmorBody());
    }

    /** How much larger the entity is drawn than it is otherwise. Models of another shape and armor that is a body have their size already. */
    public float drawnScale()
    {
        return species != null && species.isHumanoidBody() ? body.bodyScale() : 1F;
    }

    /** Whether armor other than the piece that makes the species is drawn. */
    public boolean drawsOtherArmor()
    {
        return armor == null || armor.isDrawOtherArmor();
    }
}
