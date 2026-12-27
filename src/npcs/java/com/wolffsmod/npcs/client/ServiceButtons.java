package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.services.ServiceKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.List;

/** This mod's roles and job on Custom NPCs' Advanced page, listed behind the entries that are already there. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ServiceButtons
{
    /** Ids of Custom NPCs' own buttons. */
    public static final int ROLE = 8;
    public static final int JOB = 5;

    private static final int TOOLTIP_WIDTH = 240;

    /** @return the list with this mod's entries behind it */
    public static String[] names(String[] names, boolean job)
    {
        List<ServiceKind> own = ServiceKind.all(job);
        String[] all = Arrays.copyOf(names, names.length + own.size());
        for (int index = 0; index < own.size(); index++)
            all[names.length + index] = I18n.get(own.get(index).key());
        return all;
    }

    /** @return the entry of the longer list that stands for a role or job id */
    public static int index(int others, int id, boolean job)
    {
        ServiceKind kind = kind(id, job);
        return kind == null ? id : others + ServiceKind.all(job).indexOf(kind);
    }

    /** @return the role or job id an entry of the longer list stands for */
    public static int id(int others, int index, boolean job)
    {
        List<ServiceKind> own = ServiceKind.all(job);
        return index < others || index - others >= own.size() ? index : own.get(index - others).getId();
    }

    @Nullable
    private static ServiceKind kind(int id, boolean job)
    {
        return job ? ServiceKind.job(id) : ServiceKind.role(id);
    }

    /** @return the translation key of the explanation of a role or job; without one of this mod's, of the button itself */
    private static String explanation(@Nullable ServiceKind kind, boolean job)
    {
        if (kind != null)
            return kind.key() + ".help";
        return job ? "wolffsmodnpcs.service.job.tip" : "wolffsmodnpcs.service.role.tip";
    }

    /** Explains the chosen role or job while the mouse is on its button, which does not draw tooltips by itself. */
    public static void explain(Screen screen, @Nullable GuiButtonNop button, int id, boolean job, int mouseX, int mouseY)
    {
        if (button == null || !button.isMouseOver(mouseX, mouseY))
            return;
        ServiceKind kind = kind(id, job);
        Component text = Component.translatable(explanation(kind, job));
        screen.setTooltipForNextRenderPass(Minecraft.getInstance().font.split(text, TOOLTIP_WIDTH));
    }
}
