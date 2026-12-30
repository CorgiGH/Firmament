package moe.nea.firmament.util.render;

import java.util.Optional;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;

import moe.nea.firmament.Firmament;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;

public class CustomRenderPipelines {
	public static final RenderPipeline GUI_TEXTURED_NO_DEPTH_TRIANGLES = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
		.withLocation(Firmament.identifier("gui_textured_overlay_tris"))
		.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
		.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
		.withDepthStencilState(Optional.empty())
		.withCull(false)
		.build();
	public static final RenderPipeline GUI_TEXTURED_NO_DEPTH_TRIANGLES_CIRCLE = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
		.withLocation(Firmament.identifier("gui_textured_overlay_tris"))
		.withVertexBinding(0, CustomVertexFormats.POSITION_TEX_COLOR_RADIUS)
		.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
		.withDepthStencilState(Optional.empty())
		.withCull(false)
		.build();
	public static final RenderPipeline COLORED_OMNIPRESENT_QUADS = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
		.withLocation(Firmament.identifier("colored_omnipresent_quads"))
		.withVertexShader("core/position_color")
		.withFragmentShader("core/position_color")
		.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
		.withPrimitiveTopology(PrimitiveTopology.QUADS)
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
		.withDepthStencilState(Optional.empty())
		.withCull(false)
		.build();
	public static final RenderPipeline CIRCLE_FILTER_TRANSLUCENT_GUI_TRIANGLES = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
		.withLocation(Firmament.identifier("gui_textured_overlay_tris_circle"))
		.withVertexShader(Firmament.identifier("circle_discard_color"))
		.withFragmentShader(Firmament.identifier("circle_discard_color"))
		.withVertexBinding(0, CustomVertexFormats.POSITION_TEX_COLOR_RADIUS)
		.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
		.build();
	public static final RenderPipeline PARALLAX_CAPE = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
		.withLocation(Firmament.identifier("parallax_cape"))
		.withFragmentShader(Firmament.identifier("cape/parallax"))
		.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
		.withBindGroupLayout(CustomBindGroupLayouts.SAMPLER3)
		.withBindGroupLayout(CustomBindGroupLayouts.ANIMATION_DATA)
		.withColorTargetState(ColorTargetState.DEFAULT)
		.build();
	public static final RenderPipeline OMNIPRESENT_LINES = RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
		.withLocation(Firmament.identifier("omnipresent_lines"))
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
		.withDepthStencilState(Optional.empty())
		.build();
	/// Like the pipeline with the same name in {@link RenderPipelines}, but blended. Vanilla draws this text without blending.
	public static final RenderPipeline TEXT_GRAYSCALE_SEE_THROUGH = RenderPipeline.builder(RenderPipelines.TEXT_SNIPPET)
		.withLocation(Firmament.identifier("text_grayscale_see_through"))
		.withShaderDefine("IS_GRAYSCALE")
		.withShaderDefine("IS_SEE_THROUGH")
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
		.withDepthStencilState(Optional.empty())
		.build();
	/// The background of {@link RenderPipelines#TEXT_SEE_THROUGH}. Vanilla no longer has a pipeline for this.
	public static final RenderPipeline TEXT_BACKGROUND_SEE_THROUGH = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
		.withLocation(Firmament.identifier("text_background_see_through"))
		.withBindGroupLayout(BindGroupLayouts.PROJECTION)
		.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
		.withVertexShader("core/position_color")
		.withFragmentShader("core/position_color")
		.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
		.withPrimitiveTopology(PrimitiveTopology.QUADS)
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
		.withDepthStencilState(Optional.empty())
		.build();
}
