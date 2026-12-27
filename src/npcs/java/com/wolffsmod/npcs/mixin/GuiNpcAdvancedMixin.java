package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.client.ServiceButtons;
import com.wolffsmod.npcs.client.ServiceEditorScreen;
import com.wolffsmod.npcs.services.ServiceJob;
import com.wolffsmod.npcs.services.ServiceRole;
import noppes.npcs.client.gui.mainmenu.GuiNpcAdvanced;
import noppes.npcs.client.gui.util.GuiNPCInterface2;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataAdvanced;
import noppes.npcs.packets.Packets;
import noppes.npcs.packets.server.SPacketNpcJobSave;
import noppes.npcs.packets.server.SPacketNpcRoleSave;
import noppes.npcs.shared.client.gui.components.GuiButtonBiDirectional;
import noppes.npcs.shared.client.gui.listeners.IGuiInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

/**
 * Custom NPCs' Advanced page: its role and job buttons also run through this mod's roles and job, say in a tooltip what the
 * chosen one does, and Edit opens this mod's editor for them.
 * <p>
 * The buttons are wrapped where they are built and where their value is read, so another mod's change to the lists, such as
 * CNPCPlus-Fix's, stays in front of the entries added here.
 */
@SuppressWarnings({"java:S110", "UnresolvedMixinReference"}) // Uses the target's screen hierarchy; the init name differs per version.
@Mixin(value = GuiNpcAdvanced.class, remap = false)
public abstract class GuiNpcAdvancedMixin extends GuiNPCInterface2
{
    /** How many roles and jobs the lists had without this mod's. */
    @Unique
    private int wolffsmodnpcsRoles;
    @Unique
    private int wolffsmodnpcsJobs;

    protected GuiNpcAdvancedMixin(EntityNPCInterface npc)
    {
        super(npc);
    }

    @WrapOperation(method = {"init", "m_7856_"}, at = @At(value = "NEW", target = "(Lnoppes/npcs/shared/client/gui/listeners/IGuiInterface;IIIII[Ljava/lang/String;I)Lnoppes/npcs/shared/client/gui/components/GuiButtonBiDirectional;"))
    @SuppressWarnings("java:S107") // The wrapped constructor's own arguments.
    private GuiButtonBiDirectional wolffsmodnpcsServiceNames(IGuiInterface screen, int id, int x, int y, int width, int height, String[] names, int selected,
        Operation<GuiButtonBiDirectional> original)
    {
        if (id != ServiceButtons.ROLE && id != ServiceButtons.JOB)
            return original.call(screen, id, x, y, width, height, names, selected);
        boolean job = id == ServiceButtons.JOB;
        if (job)
            wolffsmodnpcsJobs = names.length;
        else
            wolffsmodnpcsRoles = names.length;
        return original.call(screen, id, x, y, width, height, ServiceButtons.names(names, job), ServiceButtons.index(names.length, selected, job));
    }

    @Inject(method = {"init", "m_7856_"}, at = @At("TAIL"))
    private void wolffsmodnpcsExplain(CallbackInfo callback)
    {
        addRenderableOnly((graphics, mouseX, mouseY, partialTick) ->
        {
            ServiceButtons.explain(this, getButton(ServiceButtons.ROLE), npc.role.getType(), false, mouseX, mouseY);
            ServiceButtons.explain(this, getButton(ServiceButtons.JOB), npc.job.getType(), true, mouseX, mouseY);
        });
    }

    @WrapOperation(method = "buttonEvent", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/data/DataAdvanced;setRole(I)V"))
    private void wolffsmodnpcsChooseRole(DataAdvanced advanced, int index, Operation<Void> original)
    {
        original.call(advanced, ServiceButtons.id(wolffsmodnpcsRoles, index, false));
    }

    @WrapOperation(method = "buttonEvent", at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/data/DataAdvanced;setJob(I)V"))
    private void wolffsmodnpcsChooseJob(DataAdvanced advanced, int index, Operation<Void> original)
    {
        original.call(advanced, ServiceButtons.id(wolffsmodnpcsJobs, index, true));
    }

    @Inject(method = "setGuiData", at = @At("TAIL"))
    private void wolffsmodnpcsOpenEditor(CompoundTag compound, CallbackInfo callback)
    {
        if (compound.contains("RoleData") && npc.role instanceof ServiceRole role)
            Minecraft.getInstance().setScreen(new ServiceEditorScreen(this, role.getSettings(), tag ->
            {
                role.load(tag);
                Packets.sendServer(new SPacketNpcRoleSave(tag));
            }));
        else if (compound.contains("JobData") && npc.job instanceof ServiceJob job)
            Minecraft.getInstance().setScreen(new ServiceEditorScreen(this, job.getSettings(), tag ->
            {
                job.load(tag);
                Packets.sendServer(new SPacketNpcJobSave(tag));
            }));
    }
}
