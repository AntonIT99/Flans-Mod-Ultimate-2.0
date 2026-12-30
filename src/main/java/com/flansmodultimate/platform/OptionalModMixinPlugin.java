package com.flansmodultimate.platform;

import com.flansmodultimate.common.blockfront.BlockFrontRelease;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Leaves out the mixins into BlockFront unless the installed release is one they were made for. That mod is obfuscated,
 * so in another release the same class name belongs to an unrelated class, and applying them would stop the game.
 */
public class OptionalModMixinPlugin implements IMixinConfigPlugin
{
    private static final String BLOCK_FRONT_MIXINS = ".BlockFront";

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName)
    {
        return !mixinClassName.contains(BLOCK_FRONT_MIXINS) || BlockFrontRelease.of(LoadingMods.version(BlockFrontRelease.MOD_ID)) != null;
    }

    @Override
    public void onLoad(String mixinPackage)
    {
        // Nothing to prepare
    }

    @Override
    public String getRefMapperConfig()
    {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets)
    {
        // The targets stay as they are
    }

    @Override
    public List<String> getMixins()
    {
        // The configuration names all mixins; Mixin takes null for none to add
        return null; // NOSONAR
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo)
    {
        // Nothing to change
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo)
    {
        // Nothing to change
    }
}
