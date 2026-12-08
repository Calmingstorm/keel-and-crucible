package com.gregtechceu.gtceu.fabric.client.render.bloom;

import com.gregtechceu.gtceu.fabric.GTFabric;

import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** Vanilla PostChain over an isolated, depth-tested mask. Never takes ownership of GameRenderer's post chain. */
public final class GTBloom {

    public enum Mode { DISABLED, UNREAL, UNITY }

    private static Mode mode = Mode.UNREAL;
    private static boolean emissiveByDefault = true;
    private static ShaderInstance shader;
    private static PostChain chain;
    private static RenderTarget main;
    private static Mode attempted;
    private static int width, height;
    private static BooleanSupplier shaderPack;
    private static boolean maskReady;

    private GTBloom() {}

    public static void install() {
        BloomGeometry.install();
        try {
            mode = Mode.valueOf(System.getProperty("gtceu.fabric.bloom", "unreal").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            GTFabric.LOGGER.warn("Invalid gtceu.fabric.bloom option; using unreal");
        }
        shaderPack = shaderPackCheck();
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(
                ResourceLocation.fromNamespaceAndPath("gtceu", "rendertype_bloom"), DefaultVertexFormat.BLOCK,
                loaded -> { shader = loaded; reset(); }));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            renderMask(context);
            if (context.advancedTranslucency()) composite(context);
        });
        WorldRenderEvents.LAST.register(context -> {
            if (!context.advancedTranslucency()) composite(context);
        });
    }

    /** Render-thread entry point for client config integration. The primary fullbright pass is not changed. */
    public static void configure(Mode newMode, boolean bloomEmissiveTextures) {
        RenderSystem.assertOnRenderThread();
        if (mode != java.util.Objects.requireNonNull(newMode)) {
            mode = newMode;
            reset();
        }
        emissiveByDefault = bloomEmissiveTextures;
    }

    private static void reset() {
        if (chain != null) chain.close(); // Owns all its temporary targets, including "final".
        chain = null;
        main = null;
        attempted = null;
    }

    private static boolean prepare(Minecraft client, RenderTarget target) {
        if (attempted != mode || main != target) {
            reset();
            main = target;
            attempted = mode;
            try {
                chain = new PostChain(client.getTextureManager(), client.getResourceManager(), target,
                        ResourceLocation.fromNamespaceAndPath("gtceu", "shaders/post/bloom_" +
                                mode.name().toLowerCase(Locale.ROOT) + ".json"));
                if (chain.getTempTarget("final") == null) throw new IllegalStateException("Missing final bloom target");
                width = -1;
                GTFabric.LOGGER.info("Loaded K&C Fabric bloom post chain {}", mode);
            } catch (Exception e) {
                if (chain != null) chain.close();
                chain = null;
                GTFabric.LOGGER.error("K&C Fabric bloom unavailable; fullbright remains in the base pass", e);
                target.bindWrite(true);
            }
        }
        if (chain == null) return false;
        if (width != target.width || height != target.height) {
            width = target.width;
            height = target.height;
            chain.resize(width, height);
            target.bindWrite(true);
        }
        return true;
    }

    private static void renderMask(WorldRenderContext context) {
        maskReady = false;
        if (mode == Mode.DISABLED || shader == null || shaderPack.getAsBoolean()) return;
        var client = Minecraft.getInstance();
        var target = client.getMainRenderTarget();
        // Build only if there are sources this frame. The temporary vertex allocation is owned here.
        try (var vertices = new ByteBufferBuilder(4096)) {
            BufferBuilder[] buffer = { null };
            if (BloomGeometry.draw(context, () -> {
                if (buffer[0] == null) buffer[0] = new BufferBuilder(vertices, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
                return buffer[0];
            }, emissiveByDefault) == 0) return;
            if (!prepare(client, target)) return;
            var mask = chain.getTempTarget("final");
            var oldShader = RenderSystem.getShader();
            var oldAtlas = RenderSystem.getShaderTexture(0);
            var oldLightmap = RenderSystem.getShaderTexture(2);
            try {
                mask.setClearColor(0, 0, 0, 0);
                mask.clear(Minecraft.ON_OSX);
                // Vanilla targets share a depth format. With ModularUI, the projection
                // also gives every depth-enabled target the same packed format.
                mask.copyDepthFrom(target);
                mask.bindWrite(true);
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.depthMask(false);
                // Match faces already in the opaque depth buffer despite the different
                // submission path and the framebuffer's depth precision.
                RenderSystem.polygonOffset(-1.0f, -4.0f);
                RenderSystem.enablePolygonOffset();
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
                RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
                context.lightmapTextureManager().turnOnLightLayer();
                RenderSystem.setShader(() -> shader);
                // The Fabulous combine overwrites main depth. Record the occluded mask while
                // world depth is intact, and composite it only after that vanilla combine.
                var modelView = RenderSystem.getModelViewStack();
                modelView.pushMatrix().set(context.positionMatrix());
                RenderSystem.applyModelViewMatrix();
                try {
                    BufferUploader.drawWithShader(buffer[0].buildOrThrow());
                } finally {
                    modelView.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                    RenderSystem.disablePolygonOffset();
                    RenderSystem.polygonOffset(0, 0);
                    RenderSystem.depthMask(true);
                }
                maskReady = true;
            } finally {
                target.bindWrite(true);
                RenderSystem.setShaderTexture(0, oldAtlas);
                RenderSystem.setShaderTexture(2, oldLightmap);
                RenderSystem.setShader(() -> oldShader);
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            }
        }
    }

    private static void composite(WorldRenderContext context) {
        if (!maskReady || chain == null) return;
        maskReady = false;
        var mask = chain.getTempTarget("final");
        var target = main;
        try {
            // Vanilla does not leave the same cull/depth state after the two world paths.
            // Post-chain quads are screen-space and must not depend on either state.
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            chain.setUniform("DepthNear", 0.05f);
            chain.setUniform("DepthFar", context.gameRenderer().getDepthFar());
            chain.process(context.tickCounter().getGameTimeDeltaPartialTick(false));
            target.bindWrite(true);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO,
                    GlStateManager.DestFactor.ONE);
            mask.blitToScreen(target.width, target.height, false);
        } finally {
            mask.unbindRead();
            target.bindWrite(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static BooleanSupplier shaderPackCheck() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return () -> false;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            Method inUse = api.getMethod("isShaderPackInUse");
            return new BooleanSupplier() {
                private boolean failed;

                @Override
                public boolean getAsBoolean() {
                    if (failed) return true;
                    try {
                        return (boolean) inUse.invoke(instance);
                    } catch (IllegalAccessException | InvocationTargetException | LinkageError e) {
                        GTFabric.LOGGER.warn("Unable to query Iris shader pipeline; disabling K&C bloom", e);
                        return failed = true;
                    }
                }
            };
        } catch (ReflectiveOperationException | LinkageError e) {
            GTFabric.LOGGER.warn("Unable to query Iris shader pipeline; disabling K&C bloom", e);
            return () -> true;
        }
    }
}
