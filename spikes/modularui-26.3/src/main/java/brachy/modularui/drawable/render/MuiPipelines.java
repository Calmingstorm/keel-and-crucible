package brachy.modularui.drawable.render;

import brachy.modularui.ModularUI;

import net.minecraft.client.renderer.RenderPipelines;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

/**
 * GUI pipelines for primitives that the vanilla GUI pipelines do not cover. Vanilla only provides quads, while
 * ModularUI draws circles, rounded rectangles, and borders as fans and strips.
 */
public final class MuiPipelines {

    public static final RenderPipeline GUI_TRIANGLE_FAN = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(ModularUI.id("pipeline/gui_triangle_fan"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_FAN)
            .build();

    public static final RenderPipeline GUI_TRIANGLE_STRIP = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(ModularUI.id("pipeline/gui_triangle_strip"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
            .build();

    public static final RenderPipeline GUI_TRIANGLES = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(ModularUI.id("pipeline/gui_triangles"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    public static final RenderPipeline GUI_TEXTURED_TRIANGLES = RenderPipeline
            .builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(ModularUI.id("pipeline/gui_textured_triangles"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    public static final RenderPipeline GUI_TEXTURED_TRIANGLE_FAN = RenderPipeline
            .builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
            .withLocation(ModularUI.id("pipeline/gui_textured_triangle_fan"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_FAN)
            .build();

    private MuiPipelines() {}

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(GUI_TRIANGLE_FAN);
        event.registerPipeline(GUI_TRIANGLE_STRIP);
        event.registerPipeline(GUI_TRIANGLES);
        event.registerPipeline(GUI_TEXTURED_TRIANGLES);
        event.registerPipeline(GUI_TEXTURED_TRIANGLE_FAN);
    }
}
