package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.apocalyse.common.util.ApocalypseGunHelper;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.BotType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * What a {@link FlanBot} is: a soldier of a content pack's own bot type, or of any player class. Clients know a class only
 * by its name and skin, which is all they draw.
 */
public sealed interface BotProfile
{
    /** The skin index of a class without skins. */
    int NO_SKIN = -1;

    /** Whether it fights for itself instead of for whoever placed it. */
    boolean isHostile();

    double maxHealth();

    double movementSpeed();

    double knockbackResistance();

    float armorRating();

    float armorCoverage();

    float intelligence();

    Component displayName();

    /** @return the skin the content pack gives it, or null for none; client only */
    @Nullable
    ResourceLocation skin();

    ItemStack armour(EquipmentSlot slot);

    /** What it is: a species with a skin, or one that is a worn armor, which {@link #armour} puts on. */
    SpeciesChoice species();

    /** Hands the soldier its weapons and ammunition. */
    void equip(BotWeapons weapons, RandomSource random);

    /** Whether two soldiers never fight each other, whoever placed them. */
    boolean isComrade(BotProfile other);

    void save(CompoundTag tag);

    /** @return the saved profile, or null when its content is no longer loaded */
    @Nullable
    static BotProfile load(CompoundTag tag)
    {
        PlayerClass playerClass = PlayerClass.getPlayerClass(tag.getString(OfClass.NBT_CLASS));
        if (playerClass != null)
            return new OfClass(playerClass, Team.getTeam(tag.getString(OfClass.NBT_TEAM)), tag.getString(OfClass.NBT_UNIFORM), BotSkill.byId(tag.getString(OfClass.NBT_SKILL)),
                tag.contains(OfClass.NBT_SKIN) ? tag.getInt(OfClass.NBT_SKIN) : NO_SKIN, tag.getBoolean(OfClass.NBT_INDEPENDENT));
        BotType type = BotType.getBotType(tag.getString(OfType.NBT_TYPE));
        return type == null ? null : new OfType(type);
    }

    /** A soldier of a content pack's {@code bots} folder. */
    record OfType(BotType type) implements BotProfile
    {
        /** The Labjac Edition's own key. */
        private static final String NBT_TYPE = "Type";

        @Override
        public boolean isHostile()
        {
            return type.isHostile();
        }

        @Override
        public double maxHealth()
        {
            return type.getMaxHealth();
        }

        @Override
        public double movementSpeed()
        {
            return type.getMovementSpeed();
        }

        @Override
        public double knockbackResistance()
        {
            return type.getKnockbackResistance();
        }

        @Override
        public float armorRating()
        {
            return type.getArmorRating();
        }

        @Override
        public float armorCoverage()
        {
            return type.getArmorCoverage();
        }

        @Override
        public float intelligence()
        {
            return type.getIntelligence();
        }

        @Override
        public Component displayName()
        {
            return type.getNameComponent();
        }

        @Override
        @Nullable
        public ResourceLocation skin()
        {
            return type.getSkinOverrideTexture();
        }

        @Override
        public ItemStack armour(EquipmentSlot slot)
        {
            return type.getArmour(slot);
        }

        @Override
        public SpeciesChoice species()
        {
            return type.getSpecies();
        }

        @Override
        public void equip(BotWeapons weapons, RandomSource random)
        {
            type.rollWeapon(random).flatMap(weapon -> ApocalypseGunHelper.loadGun(weapon, random, true)).ifPresent(stack -> weapons.equipRolled(stack, random));
        }

        /** Soldiers of one type spare each other, and so do hostile ones. */
        @Override
        public boolean isComrade(BotProfile other)
        {
            return other instanceof OfType soldier && (soldier.type.getShortName().equals(type.getShortName()) || soldier.isHostile() && isHostile());
        }

        @Override
        public void save(CompoundTag tag)
        {
            tag.putString(NBT_TYPE, type.getShortName());
        }
    }

    /**
     * A soldier wearing and carrying what a player class gives its players. Class abilities and horses stay with the players.
     *
     * @param team
     *            the team it belongs to, in the uniform set it is issued, or null for none
     * @param uniform
     *            the uniform of the class it wears, with its species; blank for the class's only one
     * @param skin
     *            the index of its skin among those of the class, or {@link #NO_SKIN}
     * @param independent
     *            whether it fights for its own team rather than for whoever placed it
     */
    record OfClass(PlayerClass playerClass, @Nullable Team team, String uniform, BotSkill skill, int skinIndex, boolean independent) implements BotProfile
    {
        private static final String NBT_CLASS = "PlayerClass";
        private static final String NBT_TEAM = "Team";
        private static final String NBT_UNIFORM = "Uniform";
        private static final String NBT_SKILL = "Skill";
        private static final String NBT_SKIN = "Skin";
        private static final String NBT_INDEPENDENT = "Independent";
        private static final double HEALTH = 20D;
        private static final double SPEED = 0.3D;

        /** What a client draws: the class with its skin, and the species. */
        public static OfClass appearance(PlayerClass playerClass, int skinIndex, SpeciesChoice species)
        {
            return new OfClass(playerClass, null, ArmourVariants.withSpecies("", species), BotSkill.REGULAR, skinIndex, false);
        }

        /** @return the index of a random skin of the class, or {@link #NO_SKIN} */
        public static int rollSkin(PlayerClass playerClass, RandomSource random)
        {
            int skins = playerClass.getSkinOverrideVariants().size();
            return skins == 0 ? NO_SKIN : random.nextInt(skins);
        }

        @Override
        public boolean isHostile()
        {
            return independent;
        }

        @Override
        public double maxHealth()
        {
            return HEALTH;
        }

        @Override
        public double movementSpeed()
        {
            return SPEED;
        }

        @Override
        public double knockbackResistance()
        {
            return 0D;
        }

        /** Its armour protects it as it protects a player; there is no rating on top of that. */
        @Override
        public float armorRating()
        {
            return 0F;
        }

        @Override
        public float armorCoverage()
        {
            return 0F;
        }

        @Override
        public float intelligence()
        {
            return skill.getIntelligence();
        }

        @Override
        public Component displayName()
        {
            return playerClass.getNameComponent();
        }

        @Override
        @Nullable
        public ResourceLocation skin()
        {
            var skins = playerClass.getSkinOverrideVariants();
            return skinIndex >= 0 && skinIndex < skins.size() ? skins.get(skinIndex).texture() : null;
        }

        @Override
        public ItemStack armour(EquipmentSlot slot)
        {
            ItemStack stack = playerClass.getArmour(slot, uniform);
            if (stack.isEmpty() && team != null && playerClass.usesTeamArmour(slot, uniform))
                stack = playerClass.wearAttachments(team.getArmour(slot).copy(), uniform);
            return stack.copy();
        }

        @Override
        public SpeciesChoice species()
        {
            return playerClass.getSpecies(uniform);
        }

        @Override
        public void equip(BotWeapons weapons, RandomSource random)
        {
            weapons.equip(playerClass.createStartingItems());
        }

        /** Soldiers of one team spare each other, in whichever uniforms; those without a team spare their own class. */
        @Override
        public boolean isComrade(BotProfile other)
        {
            if (!(other instanceof OfClass soldier))
                return false;
            if (team != null && soldier.team != null)
                return team.getBase().getShortName().equals(soldier.team.getBase().getShortName());
            return team == soldier.team && playerClass.getShortName().equals(soldier.playerClass.getShortName());
        }

        @Override
        public void save(CompoundTag tag)
        {
            tag.putString(NBT_CLASS, playerClass.getShortName());
            if (team != null)
                tag.putString(NBT_TEAM, team.getShortName());
            if (!uniform.isEmpty())
                tag.putString(NBT_UNIFORM, uniform);
            tag.putString(NBT_SKILL, skill.getId());
            if (skinIndex >= 0)
                tag.putInt(NBT_SKIN, skinIndex);
            if (independent)
                tag.putBoolean(NBT_INDEPENDENT, true);
        }
    }
}
