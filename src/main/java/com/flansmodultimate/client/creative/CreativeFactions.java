package com.flansmodultimate.client.creative;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.item.JetpackAttachment;
import com.flansmodultimate.common.teams.editor.EditorCatalog;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.PaintableType;
import com.flansmodultimate.common.types.PaintedType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.locale.Language;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Knows what the teams use: what their classes wear and carry, in the paintjobs it is issued in. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CreativeFactions
{
    private static final List<EquipmentSlot> ARMOR_SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    @Nullable
    private static Known known;

    /**
     * What was found out last.
     *
     * @param catalog
     *            the teams as the server has edited them
     * @param language
     *            the language of the team names, which are sorted
     */
    private record Known(EditorCatalog catalog, Language language, List<Set<PaintedType>> factions)
    {}

    /** @return what each team uses, sorted by content pack and team name, with the classes of a team in their own sequence */
    static List<Set<PaintedType>> get()
    {
        Known current = known;
        if (current == null || current.catalog() != EditorCatalog.current() || current.language() != Language.getInstance())
        {
            Comparator<Team> byPack = Comparator.comparing(team -> team.getContentPack() == null ? "" : team.getContentPack().getName(), String.CASE_INSENSITIVE_ORDER);
            List<Set<PaintedType>> factions = Team.values().stream()
                .sorted(byPack.thenComparing(team -> team.getNameComponent().getString(), String.CASE_INSENSITIVE_ORDER)).map(CreativeFactions::equipmentOf).toList();
            current = new Known(EditorCatalog.current(), Language.getInstance(), factions);
            known = current;
        }
        return current.factions();
    }

    /** @return what each team uses, with everything but armor in its default paintjob */
    static List<Set<PaintedType>> getUnpainted()
    {
        List<Set<PaintedType>> factions = new ArrayList<>();
        for (Set<PaintedType> faction : get())
            factions.add(faction.stream().map(CreativeFactions::unpainted).collect(Collectors.toCollection(LinkedHashSet::new)));
        return factions;
    }

    private static PaintedType unpainted(PaintedType used)
    {
        return used.type() instanceof PaintableType paintable && !(used.type() instanceof ArmorType) ? new PaintedType(used.type(), paintable.getDefaultPaintjob(), used.mergedName()) : used;
    }

    /** @return the plain version of something a team uses */
    static PaintedType plainOf(PaintedType used)
    {
        return new PaintedType(used.type(), used.type() instanceof PaintableType paintable ? paintable.getDefaultPaintjob() : null);
    }

    /** Resolves names only, since making the items of hundreds of teams would be felt as a hitch. */
    private static Set<PaintedType> equipmentOf(Team team)
    {
        Set<PaintedType> equipment = new LinkedHashSet<>();
        for (String uniform : uniformsOf(team.getOwnVariants(), ""))
            ARMOR_SLOTS.stream().map(slot -> PaintedType.of(team.getArmour(slot, uniform))).filter(Objects::nonNull).forEach(equipment::add);
        for (PlayerClass playerClass : team.getClasses())
        {
            for (String uniform : uniformsOf(playerClass.getArmourVariants(), playerClass.getDefaultUniform()))
                ARMOR_SLOTS.stream().map(slot -> playerClass.getOwnPiece(slot, uniform)).filter(Objects::nonNull)
                    .forEach(piece -> equipment.addAll(JetpackAttachment.getLoadoutPieces(piece, playerClass.getContentPack())));
            playerClass.getArmourOptions().stream().filter(option -> !option.leavesEmpty()).forEach(option -> equipment.addAll(JetpackAttachment.getLoadoutPieces(option.piece(), option.provider())));
            playerClass.getArmourAttachments().stream().map(worn -> PaintedType.resolve(worn.attachment(), worn.provider())).filter(Objects::nonNull).forEach(equipment::add);
            equipment.addAll(playerClass.getStartingTypes());
        }
        return equipment;
    }

    private static List<String> uniformsOf(List<ArmourVariant> variants, String defaultUniform)
    {
        return variants.isEmpty() ? List.of(defaultUniform) : variants.stream().map(ArmourVariant::name).toList();
    }
}
