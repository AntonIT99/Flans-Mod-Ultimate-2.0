package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.tactics.NpcAssault;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The moving path an NPC was given, as clients know it. Custom NPCs keeps it on the server, so it travels with the NPC's
 * spawn data. The client keeps it apart from the NPC's own settings, which an open editor may be changing.
 *
 * @param points
 *            the blocks of the path, in order
 * @param closed
 *            whether the last point leads back to the first
 * @param grounded
 *            whether the NPC walks it on the ground rather than flying or swimming it
 * @param used
 *            whether the NPC's movement or tactic follows the path at all
 */
public record NpcRoute(List<Vec3> points, boolean closed, boolean grounded, boolean used)
{
    private static final String KEY = "WolffsModRoute";
    private static final String POINTS = "Points";
    private static final String CLOSED = "Closed";
    private static final String GROUNDED = "Grounded";
    private static final String USED = "Used";
    /** Most points sent to clients; a longer path is shown up to there. */
    static final int MAX_POINTS = 512;
    /** Custom NPCs' movement type of an NPC that follows its path. */
    private static final int MOVING_PATH = 2;
    /** Custom NPCs' path type that starts over at the first point; the other walks the path back again. */
    private static final int LOOP = 0;
    private static final int BACKTRACK = 1;
    private static final int COORDINATES = 3;

    /** Adds the path to the data clients get of the NPC; nothing for an NPC without one. Server side. */
    public static void writeClient(EntityNPCInterface npc, CompoundTag spawnData)
    {
        // Asked for its size first: reading the path itself gives an NPC without one its start position as the only point.
        if (npc.ais.getMovingPathSize() < 2)
            return;
        boolean assault = NpcAssault.assigned(npc);
        spawnData.put(KEY, write(npc.ais.getMovingPath(), !assault && npc.ais.getMovingPathType() == LOOP, npc.ais.movementType == 0, assault || npc.ais.getMovingType() == MOVING_PATH));
    }

    /** Takes the path from the data the server sent; an NPC that has lost its path loses it here too. Client side. */
    public static void readClient(EntityNPCInterface npc, CompoundTag spawnData)
    {
        CompoundTag known = npc.getPersistentData().getCompound(KEY);
        CompoundTag sent = spawnData.getCompound(KEY);
        if (sent.isEmpty())
            npc.getPersistentData().remove(KEY);
        else
            npc.getPersistentData().put(KEY, sent);
        // CNPC-plus-Fix draws the path from the NPC's own settings, which not every version of it sends to clients. Only a path
        // that changed is handed on, so that nothing set in an open editor is taken back.
        if (NpcPlatform.hasCnpcPlus() && !sent.equals(known))
        {
            npc.ais.setMovingPath(blocks(sent));
            npc.ais.setMovingPathType(sent.getBoolean(CLOSED) || sent.isEmpty() ? LOOP : BACKTRACK, npc.ais.getMovingPathPauses());
        }
    }

    /** @return the path the server last sent for the NPC. Client side. */
    public static Optional<NpcRoute> of(EntityNPCInterface npc)
    {
        return npc.getPersistentData().contains(KEY, Tag.TAG_COMPOUND) ? read(npc.getPersistentData().getCompound(KEY)) : Optional.empty();
    }

    static CompoundTag write(List<int[]> path, boolean closed, boolean grounded, boolean used)
    {
        int count = Math.min(path.size(), MAX_POINTS);
        int[] points = new int[count * COORDINATES];
        for (int index = 0; index < count; index++)
            System.arraycopy(path.get(index), 0, points, index * COORDINATES, COORDINATES);
        CompoundTag tag = new CompoundTag();
        tag.putIntArray(POINTS, points);
        tag.putBoolean(CLOSED, closed && count == path.size());
        tag.putBoolean(GROUNDED, grounded);
        tag.putBoolean(USED, used);
        return tag;
    }

    /** @return the blocks of a written path as Custom NPCs keeps them, in a list it may change */
    static List<int[]> blocks(CompoundTag tag)
    {
        int[] stored = tag.getIntArray(POINTS);
        List<int[]> blocks = new ArrayList<>(stored.length / COORDINATES);
        for (int index = 0; index + COORDINATES <= stored.length; index += COORDINATES)
            blocks.add(Arrays.copyOfRange(stored, index, index + COORDINATES));
        return blocks;
    }

    static Optional<NpcRoute> read(CompoundTag tag)
    {
        List<Vec3> points = blocks(tag).stream().map(block -> new Vec3(block[0] + 0.5D, block[1], block[2] + 0.5D)).toList();
        return points.size() < 2 ? Optional.empty() : Optional.of(new NpcRoute(points, tag.getBoolean(CLOSED), tag.getBoolean(GROUNDED), tag.getBoolean(USED)));
    }
}
