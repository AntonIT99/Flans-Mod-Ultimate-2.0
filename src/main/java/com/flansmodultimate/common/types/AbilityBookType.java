package com.flansmodultimate.common.types;

import com.flansmodultimate.common.abilities.AbilitySide;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.flansmodultimate.util.TypeReaderUtils.*;

/**
 * Something that teaches one of several abilities, such as a holocron: whoever uses it chooses one and uses it up. It can lie in
 * the chests that hold the content of Flan's packs, with a chance of its own instead of a share of theirs.
 */
@NoArgsConstructor
public class AbilityBookType extends InfoType
{
    private static final String CHEST_POOL_PREFIX = "FlansMod ability book ";
    private static final int POINTS_LIMIT = 1_000_000;

    @Getter
    protected AbilitySide side = AbilitySide.NEUTRAL;
    /** What the pack calls the side, empty for the name of {@link #side} */
    protected String sideName = StringUtils.EMPTY;
    /** The abilities to choose from as the pack names them, empty for all of its own that fit the side */
    protected List<String> abilityNames = new ArrayList<>();
    /** Points for somebody who knows all of the abilities already */
    @Getter
    protected int sparePoints = 50;
    /** Share of the chests it lies in, from 0 to 1 */
    @Getter
    protected float chestChance;
    @Getter @Nullable
    protected String useSound;
    @Getter
    protected float soundRange = 16F;
    /** Looked up once, as nothing changes about the types after they are loaded */
    @Nullable
    private List<AbilityType> offered;

    @Override
    protected void read(TypeFile file)
    {
        // It has its own chance, and shares that of the other content only if its pack asks for it.
        dungeonChance = 0;
        super.read(file);
        side = readValue("Side", side, AbilitySide.class, file);
        sideName = readValues("SideName", sideName, file);
        abilityNames = readValuesToList("Abilities", file);
        sparePoints = Mth.clamp(readValue("SparePoints", sparePoints, file), 0, POINTS_LIMIT);
        float chance = readValue("ChestChance", chestChance, file);
        if (!(chance >= 0F && chance <= 1F))
            logError("ChestChance needs a number from 0 to 1, not " + chance, file);
        chestChance = Float.isFinite(chance) ? Mth.clamp(chance, 0F, 1F) : 0F;
        useSound = readSound("UseSound", useSound, file);
        soundRange = Mth.clamp(readValue("SoundRange", soundRange, file), 1F, 1024F);
    }

    /** The abilities to choose from: those the pack lists, or else all powers of its own of this side and then the neutral ones. */
    public List<AbilityType> getOffered()
    {
        List<AbilityType> known = offered;
        if (known == null)
        {
            known = abilityNames.isEmpty() ? AbilityType.all().stream().filter(this::fits).sorted(Comparator.comparing(type -> type.getSide() != side)).toList() : listed();
            if (known.isEmpty())
                FlansLog.log.warn("{} teaches no ability", originalShortName);
            offered = known;
        }
        return known;
    }

    private boolean fits(AbilityType type)
    {
        return type.contentPack == contentPack && type.getKind().isTrained() && (type.getSide() == side || type.getSide() == AbilitySide.NEUTRAL);
    }

    private List<AbilityType> listed()
    {
        List<AbilityType> result = new ArrayList<>(abilityNames.size());
        for (String ability : abilityNames)
        {
            if (!(InfoType.getInfoType(ability, contentPack) instanceof AbilityType type))
                FlansLog.log.warn("Unknown ability '{}' in {}", ability, originalShortName);
            else if (!result.contains(type))
                result.add(type);
        }
        return List.copyOf(result);
    }

    public Component getSideComponent()
    {
        return StringUtils.isBlank(sideName) ? Component.translatable(side.getTranslationKey()) : Component.literal(sideName);
    }

    @Override
    public void addLoot(LootTable table)
    {
        super.addLoot(table);
        if (chestChance > 0F)
            ModUtils.getItem(this).ifPresent(item -> table.addPool(LootPool.lootPool().name(CHEST_POOL_PREFIX + getShortName()).setRolls(ConstantValue.exactly(1F))
                .when(LootItemRandomChanceCondition.randomChance(chestChance)).add(LootItem.lootTableItem(item)).build()));
    }
}
