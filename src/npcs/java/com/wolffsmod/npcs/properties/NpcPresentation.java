package com.wolffsmod.npcs.properties;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.equipment.HeldItemSettings;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.model.*;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcBreathing;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;

import java.util.Optional;

/** Per-NPC presentation, independent of combat and model-stat inheritance. */
@Getter
public final class NpcPresentation
{
    private static final String HURT_FLASH = "HurtFlash";
    private static final String DEATH_ROTATION = "DeathRotation";
    private static final String DISPLAY_MODEL = "DisplayModel";
    private static final String NEEDS_AIR = "NeedsAir";
    private static final String KIND_NEEDS_AIR = "KindNeedsAir";

    public static final String NBT_KEY = "WolffsModPresentation";
    @Setter
    private boolean hurtFlash = true;
    @Setter
    private boolean deathRotation = true;
    @Setter
    private boolean bloodEffects;
    @Setter
    private boolean keepWreck;
    /** Read through {@link #needsAir(EntityNPCInterface)}, as what the NPC shows may have changed since. */
    @Getter(AccessLevel.NONE)
    private boolean needsAir = true;
    /** What the setting was last filled in with, or null before the first time. */
    @Nullable
    @Getter(AccessLevel.NONE)
    private Boolean kindNeedsAir;
    /** The class asked about last and its answer: an NPC is asked every tick in space and under water. */
    @Getter(AccessLevel.NONE)
    private String askedClass = "";
    @Getter(AccessLevel.NONE)
    private boolean classNeedsAir = true;
    private final NpcVehicleSounds vehicleSounds = new NpcVehicleSounds();
    private String displayModel = "";
    private boolean modelInitialized;
    private HeldItemSettings mainHand = HeldItemSettings.DEFAULT;
    private HeldItemSettings offHand = HeldItemSettings.DEFAULT;

    public HeldItemSettings hand(InteractionHand hand)
    {
        return hand == InteractionHand.MAIN_HAND ? mainHand : offHand;
    }

    public void hand(InteractionHand hand, HeldItemSettings settings)
    {
        if (hand == InteractionHand.MAIN_HAND)
            mainHand = settings;
        else
            offHand = settings;
    }

    public void load(CompoundTag root)
    {
        CompoundTag tag = root.getCompound(NBT_KEY);
        hurtFlash = !tag.contains(HURT_FLASH, Tag.TAG_BYTE) || tag.getBoolean(HURT_FLASH);
        deathRotation = !tag.contains(DEATH_ROTATION, Tag.TAG_BYTE) || tag.getBoolean(DEATH_ROTATION);
        bloodEffects = tag.getBoolean("BloodEffects");
        displayModel = tag.getString(DISPLAY_MODEL);
        modelInitialized = tag.contains(DISPLAY_MODEL, Tag.TAG_STRING);
        keepWreck = tag.getBoolean("KeepWreck");
        needsAir = !tag.contains(NEEDS_AIR, Tag.TAG_BYTE) || tag.getBoolean(NEEDS_AIR);
        kindNeedsAir = tag.contains(KIND_NEEDS_AIR, Tag.TAG_BYTE) ? (Boolean) tag.getBoolean(KIND_NEEDS_AIR) : null;
        vehicleSounds.load(tag);
        mainHand = HeldItemSettings.load(tag.getCompound("MainHand"));
        offHand = HeldItemSettings.load(tag.getCompound("OffHand"));
    }

    public void save(CompoundTag root)
    {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(HURT_FLASH, hurtFlash);
        tag.putBoolean(DEATH_ROTATION, deathRotation);
        tag.putBoolean("BloodEffects", bloodEffects);
        if (modelInitialized)
            tag.putString(DISPLAY_MODEL, displayModel);
        tag.putBoolean("KeepWreck", keepWreck);
        tag.putBoolean(NEEDS_AIR, needsAir);
        if (kindNeedsAir != null)
            tag.putBoolean(KIND_NEEDS_AIR, kindNeedsAir);
        vehicleSounds.save(tag);
        tag.put("MainHand", mainHand.save());
        tag.put("OffHand", offHand.save());
        root.put(NBT_KEY, tag);
    }

    public static Optional<IContentType> vehicleType(EntityNPCInterface npc)
    {
        if (npc instanceof EntityCustomNpc custom && custom.modelData.getEntity(npc) instanceof FlanModelEntity model)
        {
            FlanModelKind kind = FlanModelKind.of(model.getInfoType());
            if (kind == FlanModelKind.VEHICLE || kind == FlanModelKind.PLANE)
                return Optional.of(model.getInfoType());
        }
        return Optional.empty();
    }

    public static NpcPresentation of(EntityNPCInterface npc)
    {
        NpcPresentation settings = ((NpcWeaponSettings) npc.stats).wolffsmodnpcsPresentation();
        String model = "";
        boolean flan = false;
        if (npc instanceof EntityCustomNpc custom && custom.modelData.getEntityName() != null)
        {
            model = custom.modelData.getEntityName().toString();
            flan = BuiltInRegistries.ENTITY_TYPE.get(custom.modelData.getEntityName()) instanceof FlanModelEntityType;
        }
        if (settings.selectModel(model, flan) && !npc.level().isClientSide)
            npc.updateClient = true;
        return settings;
    }

    /** Whether an NPC runs out of air under water and in space. Either side. */
    public static boolean needsAir(EntityNPCInterface npc)
    {
        NpcPresentation settings = of(npc);
        settings.fillAir(isLiving(npc));
        return settings.needsAir;
    }

    /** Decides it for an NPC, until it becomes a living creature instead of a machine or the other way round. */
    public static void setNeedsAir(EntityNPCInterface npc, boolean needsAir)
    {
        NpcPresentation settings = of(npc);
        settings.fillAir(isLiving(npc));
        settings.needsAir = needsAir;
    }

    /** @return false for an NPC that shows a droid, an undead or a machine, or has the class of one, whatever its own setting says. Either side. */
    public static boolean isLiving(EntityNPCInterface npc)
    {
        return of(npc).classIsLiving(npc) && NpcBreathing.bodyNeedsAir(npc);
    }

    private boolean classIsLiving(EntityNPCInterface npc)
    {
        if (npc instanceof EntityCustomNpc custom && custom.modelData != null)
        {
            CompoundTag extra = custom.modelData.extra;
            String playerClass = extra.getString(FlanSoldierSelection.CLASS_KEY);
            String asked = playerClass.isEmpty() ? "" : extra.getString(FlanSoldierSelection.TEAM_KEY) + '/' + playerClass;
            if (!asked.equals(askedClass))
            {
                askedClass = asked;
                classNeedsAir = FlanSoldierSelection.read(extra).map(NpcBreathing::classNeedsAir).orElse(true);
            }
            return classNeedsAir;
        }
        return true;
    }

    /** Fills the setting in with what suits the NPC whenever that changes, so that an explicit edit stays until then. */
    void fillAir(boolean kind)
    {
        if (kindNeedsAir != null && kindNeedsAir == kind)
            return;
        kindNeedsAir = kind;
        needsAir = kind;
    }

    /** Applies selection defaults once per model, preserving explicit edits and reloads for that model. */
    boolean selectModel(String model, boolean flan)
    {
        if (modelInitialized && displayModel.equals(model))
            return false;
        if (modelInitialized || flan)
        {
            hurtFlash = !flan;
            deathRotation = !flan;
            bloodEffects = false;
        }
        displayModel = model;
        modelInitialized = true;
        return true;
    }
}
