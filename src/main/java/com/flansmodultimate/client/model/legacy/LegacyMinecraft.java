package com.flansmodultimate.client.model.legacy;

/**
 * Stands in for 1.7.10's {@code Minecraft} in legacy models that draw meshes, which only reach it for
 * {@code Minecraft.getMinecraft().renderEngine.bindTexture(...)}. The members keep the obfuscated names the
 * model bytecode calls.
 */
@SuppressWarnings({"unused", "java:S100", "java:S116", "java:S1104"}) // The obfuscated names the model bytecode calls
public final class LegacyMinecraft
{
    private static final LegacyMinecraft INSTANCE = new LegacyMinecraft();

    /** {@code renderEngine}. */
    public final LegacyTextureManager field_71446_o = new LegacyTextureManager();

    private LegacyMinecraft()
    {}

    /** {@code getMinecraft()}. */
    public static LegacyMinecraft func_71410_x()
    {
        return INSTANCE;
    }

    /** The legacy texture manager, which binds the texture the next mesh draws with. */
    @SuppressWarnings({"unused", "java:S100"})
    public static final class LegacyTextureManager
    {
        /** {@code bindTexture(ResourceLocation)}. */
        public void func_110577_a(LegacyResourceLocation location)
        {
            LegacyMeshRenderer.bindTexture(location);
        }
    }
}
