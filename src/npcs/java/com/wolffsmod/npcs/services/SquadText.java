package com.wolffsmod.npcs.services;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A squad written as text: "4 team/class, 1 team/class", where the count and the team may be left out. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SquadText
{
    public static final int MAX_SOLDIERS = 32;
    private static final Pattern MEMBER = Pattern.compile("(?:(\\d{1,3}+)(?:\\s*+x)?\\s++)?+(\\S++)");

    /** Some soldiers of one class. An empty team means the class alone. */
    public record Member(int count, String team, String playerClass)
    {}

    /** @return the members in order, holding at most {@link #MAX_SOLDIERS} together; entries that make no sense are left out */
    public static List<Member> parse(@Nullable String text)
    {
        List<Member> members = new ArrayList<>();
        int room = MAX_SOLDIERS;
        for (String entry : (text == null ? "" : text).split(","))
        {
            Member member = member(entry.trim());
            if (member != null && member.count() > 0 && room > 0)
            {
                int count = Math.min(room, member.count());
                members.add(new Member(count, member.team(), member.playerClass()));
                room -= count;
            }
        }
        return members;
    }

    /** @return the soldiers one entry asks for, or null when it names no class */
    @Nullable
    private static Member member(String entry)
    {
        Matcher matcher = MEMBER.matcher(entry);
        if (!matcher.matches())
            return null;
        int count = matcher.group(1) == null ? 1 : Integer.parseInt(matcher.group(1));
        String reference = matcher.group(2);
        String playerClass = playerClass(reference);
        return playerClass.isEmpty() ? null : new Member(count, team(reference), playerClass);
    }

    public static String format(List<Member> members)
    {
        StringJoiner joiner = new StringJoiner(", ");
        members.forEach(member -> joiner.add(member.count() + " " + reference(member.team(), member.playerClass())));
        return joiner.toString();
    }

    /** @return the squad with one more soldier of a class, whether or not it already has some */
    public static String add(String squad, String reference)
    {
        List<Member> members = new ArrayList<>(parse(squad));
        for (int index = 0; index < members.size(); index++)
        {
            Member member = members.get(index);
            if (!reference(member.team(), member.playerClass()).equals(reference))
                continue;
            members.set(index, new Member(member.count() + 1, member.team(), member.playerClass()));
            return format(members);
        }
        members.add(new Member(1, team(reference), playerClass(reference)));
        return format(members);
    }

    public static int size(List<Member> members)
    {
        return members.stream().mapToInt(Member::count).sum();
    }

    /** @return the team of a "team/class" reference, or an empty string without one */
    public static String team(String reference)
    {
        int slash = reference.indexOf('/');
        return slash < 0 ? "" : reference.substring(0, slash);
    }

    public static String playerClass(String reference)
    {
        return reference.substring(reference.indexOf('/') + 1);
    }

    public static String reference(String team, String playerClass)
    {
        return team.isEmpty() ? playerClass : team + "/" + playerClass;
    }
}
