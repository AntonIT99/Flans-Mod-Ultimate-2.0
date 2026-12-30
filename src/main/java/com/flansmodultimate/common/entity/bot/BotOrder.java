package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.platform.network.PacketBuffer;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * What a recruitment item places: a soldier of a player class, or a mixed squad of a team.
 *
 * @param team
 *            the short name of the team, blank for a class that belongs to none
 * @param playerClass
 *            the short name of the class of a single soldier, blank for a squad
 * @param uniform
 *            the uniform or uniform set worn, blank for any, and the species when one is chosen
 * @param squadSize
 *            how many soldiers a squad has, 0 for a single soldier
 * @param independent
 *            whether they fight for their own team, against whoever placed them too
 */
public record BotOrder(String team, String playerClass, String uniform, BotSkill skill, int squadSize, boolean independent)
{
    public static final int MIN_SQUAD = 2;
    public static final int MAX_SQUAD = 20;
    private static final int MAX_NAME = 1024;
    private static final String NBT_ORDER = "Recruitment";
    private static final String NBT_TEAM = "Team";
    private static final String NBT_CLASS = "Class";
    private static final String NBT_UNIFORM = "Uniform";
    private static final String NBT_SKILL = "Skill";
    private static final String NBT_SQUAD = "Squad";
    private static final String NBT_INDEPENDENT = "Independent";

    public BotOrder
    {
        team = StringUtils.defaultString(team);
        playerClass = StringUtils.defaultString(playerClass);
        uniform = StringUtils.defaultString(uniform);
        squadSize = squadSize <= 0 ? 0 : Mth.clamp(squadSize, MIN_SQUAD, MAX_SQUAD);
    }

    public boolean isSquad()
    {
        return squadSize > 0;
    }

    /** @return the ordered team in the uniform set ordered, or null for none or one no longer loaded */
    @Nullable
    public Team resolveTeam()
    {
        Team base = Team.getTeam(team);
        if (base == null || base == Team.SPECTATORS)
            return null;
        Team dressed = base.inUniform(ArmourVariant.nameOf(uniform));
        return dressed == null ? base : dressed;
    }

    /** @return the class of a single soldier, or null for a squad or a class no longer loaded */
    @Nullable
    public PlayerClass resolveClass()
    {
        return isSquad() ? null : PlayerClass.getPlayerClass(playerClass);
    }

    /** Whether everything the order names is loaded. */
    public boolean isValid()
    {
        if (isSquad())
        {
            Team squadTeam = resolveTeam();
            return squadTeam != null && !squadTeam.getClasses().isEmpty();
        }
        return resolveClass() != null && (team.isBlank() || resolveTeam() != null);
    }

    public CompoundTag toTag()
    {
        CompoundTag tag = new CompoundTag();
        tag.putString(NBT_TEAM, team);
        tag.putString(NBT_CLASS, playerClass);
        tag.putString(NBT_UNIFORM, uniform);
        tag.putString(NBT_SKILL, skill.getId());
        tag.putInt(NBT_SQUAD, squadSize);
        tag.putBoolean(NBT_INDEPENDENT, independent);
        return tag;
    }

    public static BotOrder fromTag(CompoundTag tag)
    {
        return new BotOrder(tag.getString(NBT_TEAM), tag.getString(NBT_CLASS), tag.getString(NBT_UNIFORM), BotSkill.byId(tag.getString(NBT_SKILL)), tag.getInt(NBT_SQUAD),
            tag.getBoolean(NBT_INDEPENDENT));
    }

    public void write(ItemStack stack)
    {
        ItemStackData.update(stack, data -> data.put(NBT_ORDER, toTag()));
    }

    /** @return the order written on the stack, or empty for a blank one */
    public static Optional<BotOrder> of(ItemStack stack)
    {
        CompoundTag data = ItemStackData.view(stack);
        return data.contains(NBT_ORDER, Tag.TAG_COMPOUND) ? Optional.of(fromTag(data.getCompound(NBT_ORDER))) : Optional.empty();
    }

    public void encode(PacketBuffer buffer)
    {
        buffer.writeUtf(team, MAX_NAME);
        buffer.writeUtf(playerClass, MAX_NAME);
        buffer.writeUtf(uniform, MAX_NAME);
        buffer.writeEnum(skill);
        buffer.writeVarInt(squadSize);
        buffer.writeBoolean(independent);
    }

    public static BotOrder decode(PacketBuffer buffer)
    {
        return new BotOrder(buffer.readUtf(MAX_NAME), buffer.readUtf(MAX_NAME), buffer.readUtf(MAX_NAME), buffer.readEnum(BotSkill.class), buffer.readVarInt(), buffer.readBoolean());
    }
}
