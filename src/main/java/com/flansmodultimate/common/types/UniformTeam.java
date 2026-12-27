package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ArmourVariant;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A team issued one of its uniform sets. It is a team of its own to a round, so the same army can fight on both sides
 * in different uniforms, while everything but its name, armour and classes is that of the team it dresses.
 */
final class UniformTeam extends Team
{
    @Getter
    private final Team base;
    @Getter
    private final String uniform;

    UniformTeam(Team base, String uniform)
    {
        this.base = base;
        this.uniform = uniform;
        uniqueShortName = ArmourVariants.reference(base.getShortName(), uniform);
        originalShortName = base.getOriginalShortName();
        contentPack = base.getContentPack();
        fileName = base.getFileName();
        type = base.getType();
        servicePeriod = base.getServicePeriod();
        name = base.getName() + " (" + ArmourVariant.displayName(uniform).getString() + ")";
    }

    @Override
    public String getNameTranslationKey()
    {
        return "";
    }

    @Override
    public MutableComponent getNameComponent()
    {
        return base.getNameComponent().append(" (").append(ArmourVariant.displayName(uniform)).append(")");
    }

    @Override
    public Component getDisplayComponent()
    {
        return getNameComponent().withStyle(getTextColour());
    }

    /** The classes that can be worn in the set, and those without variants, which look the same in every uniform. */
    @Override
    public List<PlayerClass> getClasses()
    {
        return base.getClasses().stream()
            .filter(playerClass -> playerClass.getArmourVariants().isEmpty() || !ArmourVariants.matching(playerClass.getArmourVariants(), uniform).isEmpty()).toList();
    }

    @Override
    public ItemStack getArmour(EquipmentSlot slot)
    {
        return base.getArmour(slot, uniform);
    }

    @Override
    public ItemStack getArmour(EquipmentSlot slot, String set)
    {
        return base.getArmour(slot, set);
    }

    @Override
    public List<String> getUniforms()
    {
        return base.getUniforms();
    }

    @Override
    @Nullable
    public Team inUniform(String set)
    {
        return base.inUniform(set);
    }

    @Override
    public int getTeamColour()
    {
        return base.getTeamColour();
    }

    @Override
    public ChatFormatting getTextColour()
    {
        return base.getTextColour();
    }

    @Override
    public boolean isAllowedForRoundsGenerator()
    {
        return base.isAllowedForRoundsGenerator();
    }

    @Override
    public boolean isVictorySoundEnabled()
    {
        return base.isVictorySoundEnabled();
    }

    @Override
    public String getVictorySound()
    {
        return base.getVictorySound();
    }

    @Override
    public String getDefeatSound()
    {
        return base.getDefeatSound();
    }

    @Override
    public String getVictoryFlagTexture()
    {
        return base.getVictoryFlagTexture();
    }

    @Override
    @Nullable
    public ResourceLocation getVictoryFlagTextureLocation()
    {
        return base.getVictoryFlagTextureLocation();
    }

    @Override
    @Nullable
    public String getVictoryFlagUrl()
    {
        return base.getVictoryFlagUrl();
    }
}
