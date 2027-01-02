package com.flansmodultimate.client.model;

import com.flansmod.client.model.*;
import com.flansmod.client.tmt.ModelPool;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.effects.GlowOverSky;
import com.flansmodultimate.client.render.entity.DriveableImpostorCache;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.client.render.item.AttachmentItemRenderer;
import com.flansmodultimate.client.render.item.DeployableGunItemRenderer;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.common.types.ArmorSpeciesModel;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.flansmodultimate.util.*;
import com.flansmodultimate.util.ModelClassResolver.ModelClassLocation;
import com.wolffsmod.api.client.model.IModelBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.nio.file.NoSuchFileException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ModelCache
{
    /**
     * @param contentPackName
     *            the content pack the model is loaded for, because the same model class name may
     *            resolve to a different class file in every content pack
     */
    private record ModelCacheKey(String modelClassName, @Nullable String typeShortName, @Nullable String contentPackName)
    {
        public ModelCacheKey
        {
            typeShortName = StringUtils.isBlank(typeShortName) ? null : typeShortName;
        }
    }

    /** A vehicle and what it carries. */
    private record EquippedModelKey(DriveableType vehicle, List<VehicleAttachmentType> attachments)
    {}

    private static final SharedLoadCache<ModelCacheKey, IModelBase> cache = new SharedLoadCache<>();
    private static final SharedLoadCache<EquippedModelKey, IModelBase> equippedCache = new SharedLoadCache<>();
    private static final Map<IModelBase, List<EnumRenderPass>> renderPassCache = new ConcurrentHashMap<>();
    private static final Map<IModelBase, List<EnumRenderPass>> shadowPassCache = new ConcurrentHashMap<>();
    private static final List<EnumRenderPass> ONLY_WITHOUT_DEPTH = List.of(EnumRenderPass.GLOW_ALPHA_NO_DEPTH_WRITE);

    public static void reload()
    {
        ModelPool.clear();
        GpuModelCache.clear();
        DriveableImpostorCache.clear();
        com.flansmodultimate.client.render.preview.WorldModelPreview.clear();
        com.flansmodultimate.client.render.preview.TypeModelPreview.clearBounds();
        ModelTextureFitter.clear();
        AttachmentItemRenderer.clear();
        DeployableGunItemRenderer.clear();
        ModelPreloader.clear();
        cache.clear();
        equippedCache.clear();
        renderPassCache.clear();
        shadowPassCache.clear();
        if (ModClientConfig.get().loadAllModelsInCache)
            loadAll();
    }

    public static void loadAll()
    {
        // One filesystem per pack archive for the whole pass; the scope only ever reuses them.
        try (FileUtils.ArchiveFileSystemCache ignored = FileUtils.cacheArchiveFileSystems())
        {
            for (InfoType type : InfoType.getInfoTypes().values())
                loadModelsOf(type);
            // Species have no item and are not among them.
            for (SpeciesType species : SpeciesType.values())
                loadModelsOf(species);
            loadModelsOf(SpeciesType.human());
        }
    }

    /** Loads every model this type draws, with the same keys and default models as the renderers ask for. */
    static void loadModelsOf(InfoType type)
    {
        if (type instanceof ArmorType armorType)
        {
            getOrLoadTypeModel(armorType);
            armorType.getSpeciesModels().forEach(model -> getOrLoadArmorModel(armorType, model));
        }
        else if (type instanceof SpeciesType species)
        {
            getOrLoadSpeciesModel(species, false);
            getOrLoadSpeciesModel(species, true);
        }
        else
            getOrLoadTypeModel(type);

        if (type instanceof DriveableType driveable)
            driveable.getEveryDefaultAttachments().forEach(attachments -> getOrLoadDriveableModel(driveable, attachments));

        if (type instanceof ArmorAttachmentType attachment)
            attachment.getLayoutModelClassNames().forEach(modelClassName -> getOrLoadAttachmentModel(attachment, modelClassName));

        if (type instanceof BulletType bulletType)
            getOrLoadAlternateBulletModel(bulletType);

        if (type instanceof GunType gunType)
        {
            if (StringUtils.isNotBlank(gunType.getDeployableModelClassName()))
                getOrLoadDeployableGunModel(gunType);
            if (StringUtils.isNotBlank(gunType.getCasingModelClassName()))
                getOrLoadCasingModel(gunType);
            if (StringUtils.isNotBlank(gunType.getFlashModelClassName()))
                getOrLoadFlashModel(gunType);
            if (StringUtils.isNotBlank(gunType.getMuzzleFlashModelClassName()))
                getOrLoadMuzzleFlashModel(gunType);
            getOrLoadSmokeModel(gunType, gunType.getChamberSmokeModelClassName(), gunType.getChamberSmokeTexture());
            getOrLoadSmokeModel(gunType, gunType.getMuzzleSmokeModelClassName(), gunType.getMuzzleSmokeTexture());
        }
    }

    @Nullable
    public static IModelBase getOrLoadTypeModel(InfoType type)
    {
        return getOrLoadModel(new ModelCacheKey(type.getModelClassName(), type.getShortName(), type.getContentPack().getName()), type, null, type.getTexture());
    }

    /**
     * The model of a driveable with the attachments it carries, whose parts are joined into the groups of its own model.
     * It is a model of its own for every combination, so that whatever is kept per model holds for it as well.
     */
    @Nullable
    public static IModelBase getOrLoadDriveableModel(DriveableType type, List<VehicleAttachmentType> attachments)
    {
        if (attachments.isEmpty() || StringUtils.isBlank(type.getModelClassName()))
            return getOrLoadTypeModel(type);
        return equippedCache.getOrLoad(new EquippedModelKey(type, List.copyOf(attachments)), () ->
        {
            IModelBase model = loadModel(type.getModelClassName(), type, null);
            if (model instanceof ModelDriveable driveable)
            {
                for (VehicleAttachmentType attachment : attachments)
                {
                    if (loadModel(attachment.getModelClassName(type), attachment, null) instanceof ModelDriveable parts)
                        MountedModelParts.join(driveable, parts);
                }
            }
            ModelTextureFitter.fitToTexture(model, type.getTexture());
            return model;
        });
    }

    /** The model a type is shown with where no single item or entity says what it carries: a driveable with its default attachments. */
    @Nullable
    public static IModelBase getOrLoadShownModel(InfoType type, int paintjobId)
    {
        return type instanceof DriveableType driveable ? getOrLoadDriveableModel(driveable, driveable.getDefaultAttachments(Math.max(0, paintjobId))) : getOrLoadTypeModel(type);
    }

    /** The model of a species, which can be another one for a female body. */
    @Nullable
    public static IModelBase getOrLoadSpeciesModel(SpeciesType type, boolean female)
    {
        return getOrLoadModel(new ModelCacheKey(type.getModelClassName(female), type.getShortName(), type.getContentPack().getName()), type, null, type.getTexture());
    }

    /** The model of an armour attachment on a piece with these layouts. */
    @Nullable
    public static IModelBase getOrLoadAttachmentModel(ArmorAttachmentType type, List<String> layouts)
    {
        return getOrLoadAttachmentModel(type, type.getModelClassName(layouts));
    }

    @Nullable
    private static IModelBase getOrLoadAttachmentModel(ArmorAttachmentType type, String modelClassName)
    {
        return getOrLoadModel(new ModelCacheKey(modelClassName, type.getShortName(), type.getContentPack().getName()), type, null, type.getTexture());
    }

    /**
     * The model for this type if it is already cached, without loading it.
     *
     * <p>
     * For callers that are not on the render thread. Loading a model fits it to
     * its texture, which reads the atlas, so off-thread callers must take what is
     * already there and do without when there is nothing.
     * </p>
     */
    @Nullable
    public static IModelBase getLoadedTypeModel(InfoType type)
    {
        ModelCacheKey key = new ModelCacheKey(type.getModelClassName(), type.getShortName(), type.getContentPack().getName());
        return cache.getIfLoaded(key);
    }

    /**
     * The model of a mixed belt's alternate rounds, from the ammunition's {@code AlternateModel},
     * or null when it names none.
     */
    @Nullable
    public static IModelBase getOrLoadAlternateBulletModel(BulletType type)
    {
        if (StringUtils.isBlank(type.getAlternateModelClassName()))
            return null;
        ResourceLocation texture = type.getAlternateTexture() != null ? type.getAlternateTexture() : type.getTexture();
        return getOrLoadModel(new ModelCacheKey(type.getAlternateModelClassName(), type.getShortName(), type.getContentPack().getName()), type, null, texture);
    }

    /** The model of a drone munition that has let its submunition go, or null when the ammunition names none. */
    @Nullable
    public static IModelBase getOrLoadDroppedBulletModel(BulletType type)
    {
        if (StringUtils.isBlank(type.getDroppedModelClassName()))
            return null;
        return getOrLoadModel(new ModelCacheKey(type.getDroppedModelClassName(), type.getShortName(), type.getContentPack().getName()), type, null, type.getTexture());
    }

    @Nullable
    public static IModelBase getOrLoadTypeModel(ArmorType type)
    {
        // A type without a model class is cached under the default model's class, which loadModel builds on a miss.
        return getOrLoadModel(new ModelCacheKey(type.getModelClassName(), type.getShortName(), type.getContentPack().getName()), type, ModelDefaultArmor.class,
            () -> new ModelDefaultArmor(type.getArmorItemType()), type.getTexture());
    }

    /** The model of an armor on someone, which can be another one for their species. */
    @Nullable
    public static IModelBase getOrLoadArmorModel(ArmorType type, LivingEntity wearer)
    {
        return getOrLoadArmorModel(type, type.getSpeciesModel(Species.of(wearer).species()));
    }

    /** The model of an armor for a species, or its usual one for null and when the other cannot be loaded. */
    @Nullable
    public static IModelBase getOrLoadArmorModel(ArmorType type, @Nullable ArmorSpeciesModel speciesModel)
    {
        String modelClassName = type.getModelClassName(speciesModel);
        if (speciesModel == null || StringUtils.isBlank(modelClassName))
            return getOrLoadTypeModel(type);
        IModelBase model = getOrLoadModel(new ModelCacheKey(modelClassName, type.getShortName(), type.getContentPack().getName()), type, null, type.getTexture(null, speciesModel));
        return model == null ? getOrLoadTypeModel(type) : model;
    }

    @Nullable
    public static ModelMG getOrLoadDeployableGunModel(GunType gunType)
    {
        if (getOrLoadModel(new ModelCacheKey(gunType.getDeployableModelClassName(), gunType.getShortName(), gunType.getContentPack().getName()), gunType, null,
            gunType.getDeployableTexture()) instanceof ModelMG modelMG)
        {
            return modelMG;
        }
        return null;
    }

    @Nullable
    public static ModelCasing getOrLoadCasingModel(GunType gunType)
    {
        if (getOrLoadModel(new ModelCacheKey(gunType.getCasingModelClassName(), null, gunType.getContentPack().getName()), gunType, null,
            gunType.getCasingTexture()) instanceof ModelCasing modelCasing)
        {
            return modelCasing;
        }
        return null;
    }

    /** A Tyrants and Plebeians smoke puff model of a gun, by its class name. */
    @Nullable
    public static ModelMuzzleSmoke getOrLoadSmokeModel(GunType gunType, String modelClassName, @Nullable ResourceLocation texture)
    {
        if (StringUtils.isNotBlank(modelClassName)
            && getOrLoadModel(new ModelCacheKey(modelClassName, null, gunType.getContentPack().getName()), gunType, null, texture) instanceof ModelMuzzleSmoke smoke)
        {
            return smoke;
        }
        return null;
    }

    @Nullable
    public static ModelFlash getOrLoadFlashModel(GunType gunType)
    {
        if (getOrLoadModel(new ModelCacheKey(gunType.getFlashModelClassName(), null, gunType.getContentPack().getName()), gunType, null, gunType.getFlashTexture()) instanceof ModelFlash modelFlash)
        {
            return modelFlash;
        }
        return null;
    }

    @Nullable
    public static ModelMuzzleFlash getOrLoadMuzzleFlashModel(GunType gunType)
    {
        if (getOrLoadModel(new ModelCacheKey(gunType.getMuzzleFlashModelClassName(), null, gunType.getContentPack().getName()), gunType, ModelDefaultMuzzleFlash.class,
            ModelDefaultMuzzleFlash::new, null) instanceof ModelMuzzleFlash modelMuzzleFlash)
        {
            return modelMuzzleFlash;
        }
        return null;
    }

    /**
     * @param texture
     *            the texture this model is rendered with, used to correct models declaring a
     *            texture size that does not match it. Pass {@code null} to skip that correction.
     */
    @Nullable
    private static IModelBase getOrLoadModel(ModelCacheKey modelCacheKey, InfoType type, @Nullable IModelBase defaultModel, @Nullable ResourceLocation texture)
    {
        return getOrLoadModel(modelCacheKey, type, defaultModel == null ? null : defaultModel.getClass(), () -> defaultModel, texture);
    }

    /**
     * @param defaultClass
     *            the class of the model drawn when the type names none or its own cannot be loaded, or null for no such
     *            model. A type that names none is cached under this class.
     * @param defaultModel
     *            builds that model. Renderers ask for their models every frame, so it is built only when the cache holds
     *            nothing for the key, rather than for every lookup.
     */
    @Nullable
    private static IModelBase getOrLoadModel(ModelCacheKey modelCacheKey, InfoType type, @Nullable Class<? extends IModelBase> defaultClass, Supplier<? extends IModelBase> defaultModel,
        @Nullable ResourceLocation texture)
    {
        if (StringUtils.isBlank(modelCacheKey.modelClassName()))
        {
            if (defaultClass != null)
                modelCacheKey = new ModelCacheKey(defaultClass.getName(), modelCacheKey.typeShortName(), modelCacheKey.contentPackName());
            else
                return null;
        }

        String modelClassName = modelCacheKey.modelClassName();
        return cache.getOrLoad(modelCacheKey, () ->
        {
            IModelBase model = loadModel(modelClassName, type, defaultClass == null ? null : defaultModel.get());
            ModelTextureFitter.fitToTexture(model, texture);
            return model;
        });
    }

    /**
     * Returns only the render passes represented by this model's immutable part flags.
     * Legacy renderers previously traversed the complete model four times even when it
     * contained no glow geometry. A shader pack's shadow pass gets only the passes that
     * {@linkplain EnumRenderPass#castsShadow() cast a shadow}, and {@link GlowOverSky} only the glow that leaves no depth.
     */
    public static List<EnumRenderPass> getRenderPasses(IModelBase model)
    {
        List<EnumRenderPass> passes = renderPassCache.computeIfAbsent(model, ModelCache::findRenderPasses);
        if (GlowOverSky.isDrawing())
            return passes.contains(EnumRenderPass.GLOW_ALPHA_NO_DEPTH_WRITE) ? ONLY_WITHOUT_DEPTH : List.of();
        if (!ShaderPlatform.isRenderingShadowPass())
            return passes;
        return shadowPassCache.computeIfAbsent(model, ModelCache::findShadowRenderPasses);
    }

    private static List<EnumRenderPass> findShadowRenderPasses(IModelBase model)
    {
        return renderPassCache.computeIfAbsent(model, ModelCache::findRenderPasses).stream().filter(EnumRenderPass::castsShadow).toList();
    }

    private static List<EnumRenderPass> findRenderPasses(IModelBase model)
    {
        EnumSet<EnumRenderPass> passes = EnumSet.noneOf(EnumRenderPass.class);

        // Gun bullet-counter parts are marked as glowing only while they are drawn,
        // so their required pass cannot be discovered from the model's initial flags.
        if (model instanceof ModelGun gun && (gun.isBulletCounterActive() || gun.isAdvBulletCounterActive()))
            passes.add(EnumRenderPass.GLOW_ALPHA);

        model.forEachModelBox(modelRenderer ->
        {
            if (modelRenderer instanceof ModelRendererTurbo turbo)
            {
                if (turbo.glowNoDepthWrite)
                    passes.add(EnumRenderPass.GLOW_ALPHA_NO_DEPTH_WRITE);
                if (turbo.glow)
                    passes.add(EnumRenderPass.GLOW_ALPHA);
                if (turbo.glowAdditive)
                    passes.add(EnumRenderPass.GLOW_ADDITIVE);
                if (!turbo.glow && !turbo.glowAdditive && !turbo.glowNoDepthWrite)
                    passes.add(EnumRenderPass.DEFAULT);
            }
            else
            {
                passes.add(EnumRenderPass.DEFAULT);
            }
        });

        if (passes.isEmpty())
            passes.add(EnumRenderPass.DEFAULT);
        return (model.isSolidDrawnFirst() ? EnumRenderPass.SOLID_FIRST : EnumRenderPass.ORDER).stream().filter(passes::contains).toList();
    }

    @SuppressWarnings("unchecked")
    @Nullable
    public static IModelBase loadModel(String modelClassName, InfoType type, @Nullable IModelBase defaultModel)
    {
        IModelBase model = null;
        if (StringUtils.isNotBlank(modelClassName))
        {
            if (modelClassName.equalsIgnoreCase(ModelBullet.class.getName()))
                model = new ModelBullet();
            else if (modelClassName.equalsIgnoreCase(ModelBomb.class.getName()))
                model = new ModelBomb();
            else if (modelClassName.equalsIgnoreCase(ModelDefaultMuzzleFlash.class.getName()))
                model = new ModelDefaultMuzzleFlash();
            else if (modelClassName.equalsIgnoreCase(ModelDefaultFlash.class.getName()))
                model = new ModelDefaultFlash();
            else if (modelClassName.equalsIgnoreCase(ModelDefaultArmor.class.getName()) && type instanceof ArmorType armorType)
                model = new ModelDefaultArmor(armorType.getArmorItemType());
            else
                model = loadContentPackModel(modelClassName, type);
        }

        if (model == null)
            model = defaultModel;

        if (model instanceof IFlanTypeModel<?> flanItemModel && flanItemModel.typeClass().isInstance(type))
            ((IFlanTypeModel<InfoType>) flanItemModel).setType(type);

        if (model != null && type.getRenderOptions().additiveBlending())
        {
            model.forEachModelBox(modelRenderer ->
            {
                if (modelRenderer instanceof ModelRendererTurbo modelRendererTurbo && modelRendererTurbo.glow)
                {
                    modelRendererTurbo.glowAdditive = true;
                    modelRendererTurbo.glow = false;
                }
            });
        }

        return model;
    }

    @Nullable
    private static IModelBase loadContentPackModel(String modelClassName, InfoType type)
    {
        // Resolving and loading a model class opens its pack archive several times over.
        try (FileUtils.ArchiveFileSystemCache ignored = FileUtils.cacheArchiveFileSystems())
        {
            ModelClassLocation modelLocation = ModelClassResolver.find(type.getContentPack(), modelClassName, ModClientConfig.get().searchModelsInOtherContentPacks);
            try
            {
                // A model class file shipped by the type's own content pack overrides a model class of the
                // same name compiled into the mod, unless that override is disabled in the client config.
                IModelBase model = (IModelBase) ModelClassResolver.instantiate(modelLocation, ModClientConfig.get().preferBuiltInModelClasses);
                if (!modelLocation.contentPack().equals(type.getContentPack()))
                    FlansLog.log.debug("Loaded model class {} for {} from fallback content pack [{}].", modelLocation.className(), type, modelLocation.contentPack().getName());
                return model;
            }
            catch (Exception | LinkageError e)
            {
                FlansLog.log.error("Could not load model class {} for {}", modelClassName, type);
                NoSuchFileException missingFile = findMissingFile(e);
                if (missingFile != null)
                    FlansLog.log.error("File not found: {}", missingFile.getFile());
                else
                    LogUtils.logErrorWithoutStacktrace(e);
                return null;
            }
        }
    }

    @Nullable
    private static NoSuchFileException findMissingFile(Throwable throwable)
    {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause())
        {
            if (cause instanceof NoSuchFileException noSuchFileException)
                return noSuchFileException;
        }
        return null;
    }
}
