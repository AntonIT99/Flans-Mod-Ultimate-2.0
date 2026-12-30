package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.api.teams.ITeam;
import com.flansmodultimate.common.item.JetpackAttachment;
import com.flansmodultimate.common.teams.editor.EditorCatalog;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.FlansLog;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static com.flansmodultimate.util.TypeReaderUtils.*;

/**
 * A content-pack-defined team. Runtime membership and scores deliberately live in
 * {@code TeamsManager}; an InfoType is shared content data and must stay immutable
 * after loading.
 */
@NoArgsConstructor
public class Team extends InfoType implements ITeam
{
    public static final String SPECTATORS_ID = "spectators";
    public static final Team SPECTATORS = new Team(SPECTATORS_ID, "Spectators", 0x404040, ChatFormatting.GRAY);

    private static final ItemlessTypeRegistry<Team> TEAMS = new ItemlessTypeRegistry<>("team");
    /** Sound names of the Labjac fork; silent unless a content pack provides sounds of these names. */
    public static final String DEFAULT_VICTORY_SOUND = "victory";
    public static final String DEFAULT_DEFEAT_SOUND = "defeat";
    public static final String DRAW_SOUND = "draw";

    @Getter
    private int teamColour = 0xFFFFFF;
    @Getter
    private ChatFormatting textColour = ChatFormatting.WHITE;
    @Getter
    private boolean allowedForRoundsGenerator;
    /** Whether a round this team wins is announced with victory and defeat sounds at all. */
    @Getter
    private boolean victorySoundEnabled = true;
    /** Sound the members of this team hear when it wins. */
    @Getter
    private String victorySound = DEFAULT_VICTORY_SOUND;
    /** Sound the members of this team hear when it loses. */
    @Getter
    private String defeatSound = DEFAULT_DEFEAT_SOUND;
    /** Skin flown on the capture points this team holds and shown when it wins; blank for a plain flag in the team colour. */
    @Getter
    private String victoryFlagTexture = StringUtils.EMPTY;
    /** Client-side location of {@link #victoryFlagTexture}, or null when the team has none. */
    @Getter @Nullable
    private ResourceLocation victoryFlagTextureLocation;
    private final Map<EquipmentSlot, String> armour = new LinkedHashMap<>();
    private ArmourVariants armourVariants = new ArmourVariants();
    /** Old team names this team stands in for, each with the uniform set that team wore or an empty string. */
    private Map<String, String> replacedTeams = Map.of();
    /** The team in each uniform set asked for so far; both sides of a single-player game share it. */
    private final Map<String, Team> dressed = new ConcurrentHashMap<>();
    private List<String> classIds = List.of();
    private List<PlayerClass> contributedClasses = List.of();

    private Team(String shortName, String displayName, int colour, ChatFormatting formatting)
    {
        originalShortName = shortName;
        name = displayName;
        teamColour = colour;
        textColour = formatting;
    }

    @Override
    public void load(TypeFile file)
    {
        super.load(file);
        uniqueShortName = TEAMS.register(this);
        if (!uniqueShortName.isEmpty())
            replacedTeams.forEach((oldName, uniform) -> TEAMS.replace(oldName, this, uniform));
    }

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        readIntValues("TeamColour", file, 3).ifPresent(values -> teamColour = (values[0] << 16) | (values[1] << 8) | values[2]);
        textColour = parseFormatting(readValue("TextColour", textColour.getName(), file));
        allowedForRoundsGenerator = readValue("AllowedForRoundsGenerator", allowedForRoundsGenerator, file);
        victorySoundEnabled = readValue("HasVictorySound", victorySoundEnabled, file);
        victorySound = readSound("VictorySound", victorySound, file);
        defeatSound = readSound("DefeatSound", defeatSound, file);
        victoryFlagTexture = readResource("VictoryFlagTexture", victoryFlagTexture, file);

        readArmour(file, EquipmentSlot.HEAD, "Hat", "Helmet");
        readArmour(file, EquipmentSlot.CHEST, "Chest", "Top");
        readArmour(file, EquipmentSlot.LEGS, "Legs", "Bottom");
        readArmour(file, EquipmentSlot.FEET, "Shoes", "Boots");
        armourVariants = ArmourVariants.read(file);
        replacedTeams = PlayerClass.readReplacements(file);

        classIds = readValuesInLines("AddDefaultClass", file, 1).orElse(List.of()).stream().map(values -> values[0]).toList();
        List<String> added = readValuesInLines("AddClass", file, 1).orElse(List.of()).stream().map(values -> values[0]).toList();
        if (!added.isEmpty())
        {
            java.util.ArrayList<String> all = new java.util.ArrayList<>(classIds);
            all.addAll(added);
            classIds = List.copyOf(all);
        }
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        victoryFlagTextureLocation = StringUtils.isBlank(victoryFlagTexture) ? null : loadSkinTexture(victoryFlagTexture, this);
    }

    private void readArmour(TypeFile file, EquipmentSlot slot, String primary, String alias)
    {
        String value = readValue(primary, null, file);
        value = readValue(alias, value, file);
        if (StringUtils.isNotBlank(value) && !"none".equalsIgnoreCase(value))
            armour.put(slot, value);
    }

    /** Original content names keep translation keys independent of registry collision aliases. */
    @Override
    public String getNameTranslationKey()
    {
        return StringUtils.isBlank(originalShortName) ? StringUtils.EMPTY : "team.flansmod." + originalShortName.toLowerCase(Locale.ROOT);
    }

    public Component getDisplayComponent()
    {
        return getNameComponent().withStyle(textColour);
    }

    /** Web address of the flag image, which only the Teams editor sets; null for a flag of a texture. */
    @Nullable
    public String getVictoryFlagUrl()
    {
        return null;
    }

    /**
     * The classes this team's {@code AddClass} lines name, resolved against this team's own content
     * pack first so that a shortname another pack also uses cannot pull in the wrong class.
     * Classes contributed through AddToTeam follow these entries, with editor overrides applied.
     */
    @Override
    public List<PlayerClass> getClasses()
    {
        Set<PlayerClass> classes = new LinkedHashSet<>();
        classIds.stream().map(id -> PlayerClass.getPlayerClass(id, contentPack)).filter(Objects::nonNull).forEach(classes::add);
        contributedClasses.stream().map(type -> PlayerClass.getPlayerClass(type.getShortName())).filter(Objects::nonNull).forEach(classes::add);
        return List.copyOf(classes);
    }

    @Override
    public ItemStack getArmour(EquipmentSlot slot)
    {
        return getArmour(slot, StringUtils.EMPTY);
    }

    @Override
    public ItemStack getArmour(EquipmentSlot slot, String set)
    {
        List<ArmourVariant> variants = ArmourVariants.matching(getOwnVariants(), set);
        String variant = variants.isEmpty() ? StringUtils.EMPTY : variants.get(0).name();
        return JetpackAttachment.createLoadoutArmor(armourVariants.armour(slot, variant, armour.get(slot)), contentPack);
    }

    /** The variants of the armour the team itself issues, which need not cover every set of its classes. */
    public List<ArmourVariant> getOwnVariants()
    {
        return armourVariants.list();
    }

    @Override
    public List<String> getUniforms()
    {
        List<String> sets = uniformSets();
        return sets.size() > 1 ? sets : List.of();
    }

    private List<String> uniformSets()
    {
        Map<String, String> sets = new LinkedHashMap<>();
        getOwnVariants().forEach(variant -> sets.putIfAbsent(variant.set().toLowerCase(Locale.ROOT), variant.set()));
        getClasses().forEach(playerClass -> playerClass.getArmourVariants().forEach(variant -> sets.putIfAbsent(variant.set().toLowerCase(Locale.ROOT), variant.set())));
        return List.copyOf(sets.values());
    }

    @Override
    public String getUniform()
    {
        return StringUtils.EMPTY;
    }

    @Override
    public Team getBase()
    {
        return this;
    }

    @Override
    public Optional<ITeam> withUniform(String set)
    {
        return Optional.ofNullable(inUniform(set));
    }

    /** This team issued a uniform set, itself for a blank one, or null for a set none of its classes has. */
    @Nullable
    public Team inUniform(String set)
    {
        if (set.isBlank())
            return this;
        return dressed.computeIfAbsent(set.toLowerCase(Locale.ROOT),
            ignored -> uniformSets().stream().filter(set::equalsIgnoreCase).findFirst().map(known -> new UniformTeam(this, known)).orElse(null));
    }

    /** Rebuilt after all packs load, independently of server editor overrides. */
    public static void resolveClassContributions()
    {
        resolveClassContributions(packValues(), PlayerClass.packValues());
    }

    static void resolveClassContributions(Collection<Team> teams, Collection<PlayerClass> classes)
    {
        Map<String, List<Team>> targets = new HashMap<>();
        Map<Team, Set<PlayerClass>> contributions = new LinkedHashMap<>();
        for (Team team : teams)
        {
            String key = EditorCatalog.key(team).toLowerCase(Locale.ROOT);
            targets.computeIfAbsent(key, ignored -> new ArrayList<>()).add(team);
            // A pack written for a team that was since merged into this one still reaches it.
            String prefix = key.substring(0, key.lastIndexOf('/') + 1);
            team.replacedTeams.keySet().forEach(oldName -> targets.computeIfAbsent(prefix + oldName.toLowerCase(Locale.ROOT), ignored -> new ArrayList<>()).add(team));
            contributions.put(team, new LinkedHashSet<>());
        }
        Set<String> packsWithTeams = new HashSet<>();
        targets.keySet().forEach(key -> packsWithTeams.add(key.substring(0, key.lastIndexOf('/') + 1)));
        Map<String, Integer> unusedLinks = new TreeMap<>();
        for (PlayerClass playerClass : classes)
        {
            for (String reference : playerClass.getTeamReferences())
            {
                int separator = reference.indexOf(':');
                String pack = separator <= 0 ? "" : reference.substring(0, separator).toLowerCase(Locale.ROOT);
                if (!pack.isEmpty() && !packsWithTeams.contains("pack/" + pack + "/"))
                {
                    unusedLinks.merge(pack, 1, Integer::sum);
                    continue;
                }
                String key = pack.isEmpty() ? "" : "pack/" + pack + "/" + reference.substring(separator + 1).toLowerCase(Locale.ROOT);
                List<Team> matches = targets.getOrDefault(key, List.of());
                if (matches.size() != 1)
                {
                    FlansLog.log.warn("Unresolved or ambiguous AddToTeam '{}' in player class {} ({})", reference, playerClass.getOriginalShortName(), playerClass.getFileName());
                    continue;
                }
                contributions.get(matches.get(0)).add(playerClass);
            }
        }
        // A link to a pack that is not installed is optional, so it is no reason for a warning per class.
        unusedLinks.forEach((pack, count) -> FlansLog.log.info("{} AddToTeam line(s) stay unused, because no team of the content pack '{}' is loaded", count, pack));
        contributions.forEach((team, added) -> team.contributedClasses = List.copyOf(added));
    }

    public static Collection<Team> values()
    {
        return EditorCatalog.current().teams(TEAMS.values());
    }

    public static Collection<Team> packValues()
    {
        return TEAMS.values();
    }

    /**
     * The reference a round or a saved setting stores for {@code id}: lower case, and with the name of a team that was
     * merged into another replaced by that team in its uniform.
     */
    public static String canonicalId(String id)
    {
        String name = id.trim().toLowerCase(Locale.ROOT);
        var replacement = TEAMS.replacementOf(name);
        return replacement == null ? name : ArmourVariants.reference(replacement.type().getShortName(), replacement.uniform());
    }

    /**
     * Resolves a team by the unique name {@link #getShortName()} reports, by a reference that adds a uniform set to it,
     * or by the name of a team it replaces.
     */
    @Nullable
    public static Team getTeam(@Nullable String id)
    {
        if (StringUtils.isBlank(id))
            return null;
        if (SPECTATORS_ID.equalsIgnoreCase(id.trim()))
            return SPECTATORS;
        String reference = canonicalId(id);
        String base = ArmourVariants.baseOf(reference);
        Team team = EditorCatalog.current().team(base, TEAMS.get(base));
        return team == null ? null : team.inUniform(ArmourVariants.uniformOf(reference));
    }

    /** Every playable team by its short name, each followed by its references in its uniform sets, for command suggestions. */
    public static Stream<String> references()
    {
        return values().stream().filter(team -> team != SPECTATORS)
            .flatMap(team -> Stream.concat(Stream.of(team.getShortName()), team.getUniforms().stream().map(set -> ArmourVariants.reference(team.getShortName(), set))));
    }

    /** Resolves a team named inside {@code provider}, so a pack always sees its own teams first. */
    @Nullable
    public static Team getTeam(@Nullable String id, @Nullable IContentProvider provider)
    {
        if (StringUtils.isNotBlank(id) && SPECTATORS_ID.equalsIgnoreCase(id.trim()))
            return SPECTATORS;
        return EditorCatalog.current().team(id, TEAMS.get(id, provider));
    }

    private static ChatFormatting parseFormatting(@Nullable String value)
    {
        if (StringUtils.isBlank(value))
            return ChatFormatting.WHITE;
        if ("orange".equalsIgnoreCase(value))
            return ChatFormatting.GOLD;
        String normalized = value.replace("L", "LIGHT_").replace("Grey", "Gray").toUpperCase(Locale.ROOT);
        ChatFormatting formatting = ChatFormatting.getByName(normalized);
        return formatting != null && formatting.isColor() ? formatting : ChatFormatting.WHITE;
    }
}
