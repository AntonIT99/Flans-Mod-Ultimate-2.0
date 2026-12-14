package com.flansmodultimate.client.model.legacy;

/**
 * Stands in for LWJGL 2's {@code GL11} in legacy models that draw meshes. Matrix and colour calls act on the pose and
 * colour {@link LegacyMeshRenderer} draws with; state toggles the current pipeline sets per render type are ignored.
 */
@SuppressWarnings({"unused", "java:S100", "java:S1172", "java:S1186"}) // The legacy OpenGL calls the model bytecode makes, some of them deliberately ignored
public final class LegacyGL11
{
    private LegacyGL11()
    {}

    public static void glPushMatrix()
    {
        LegacyMeshRenderer.pushMatrix();
    }

    public static void glPopMatrix()
    {
        LegacyMeshRenderer.popMatrix();
    }

    public static void glTranslatef(float x, float y, float z)
    {
        LegacyMeshRenderer.translate(x, y, z);
    }

    public static void glTranslated(double x, double y, double z)
    {
        LegacyMeshRenderer.translate((float) x, (float) y, (float) z);
    }

    public static void glRotatef(float angle, float x, float y, float z)
    {
        LegacyMeshRenderer.rotate(angle, x, y, z);
    }

    public static void glRotated(double angle, double x, double y, double z)
    {
        LegacyMeshRenderer.rotate((float) angle, (float) x, (float) y, (float) z);
    }

    public static void glScalef(float x, float y, float z)
    {
        LegacyMeshRenderer.scale(x, y, z);
    }

    public static void glScaled(double x, double y, double z)
    {
        LegacyMeshRenderer.scale((float) x, (float) y, (float) z);
    }

    public static void glColor3f(float red, float green, float blue)
    {
        LegacyMeshRenderer.color(red, green, blue, 1F);
    }

    public static void glColor3d(double red, double green, double blue)
    {
        LegacyMeshRenderer.color((float) red, (float) green, (float) blue, 1F);
    }

    public static void glColor4f(float red, float green, float blue, float alpha)
    {
        LegacyMeshRenderer.color(red, green, blue, alpha);
    }

    public static void glColor4d(double red, double green, double blue, double alpha)
    {
        LegacyMeshRenderer.color((float) red, (float) green, (float) blue, (float) alpha);
    }

    public static void glEnable(int capability)
    {}

    public static void glDisable(int capability)
    {}

    public static void glDepthMask(boolean flag)
    {}

    public static void glBlendFunc(int source, int destination)
    {}

    public static void glShadeModel(int mode)
    {}
}
