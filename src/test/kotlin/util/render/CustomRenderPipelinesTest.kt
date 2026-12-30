package moe.nea.firmament.test.util.render

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.device.DeviceFeatures
import com.mojang.renderpearl.api.device.DeviceInfo
import com.mojang.renderpearl.api.device.DeviceLimits
import com.mojang.renderpearl.api.device.DeviceType
import com.mojang.renderpearl.api.device.GpuDevice
import com.mojang.renderpearl.api.device.HintsAndWorkarounds
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import com.mojang.renderpearl.api.pipeline.ShaderSource
import com.mojang.renderpearl.api.pipeline.ShaderType
import com.mojang.renderpearl.backend.api.BackendRenderPipeline
import com.mojang.renderpearl.backend.api.GpuDeviceBackend
import com.mojang.renderpearl.backend.opengl.GlDebugLabel
import com.mojang.renderpearl.backend.opengl.GlPipelineRecompiler
import com.mojang.renderpearl.frontend.shaders.PipelineBuilder
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.concurrent.Executor
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.lwjgl.util.shaderc.Shaderc
import org.lwjgl.util.spvc.Spvc
import net.minecraft.client.renderer.ShaderManager
import net.minecraft.resources.Identifier
import moe.nea.firmament.util.render.CustomRenderPipelines

/**
 * Compiles our pipelines the way the game does, up to the point at which the graphics driver would take over.
 */
class CustomRenderPipelinesTest {

	private inline fun <reified T : Any> stub(crossinline handler: (method: String, args: Array<out Any?>) -> Any?): T =
		Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java))
		{ _, method, args -> handler(method.name, args ?: arrayOf()) } as T

	private fun deviceInfo(backendName: String, isVulkan: Boolean) = DeviceInfo(
		"Test", "Test", "Test",
		isVulkan,
		backendName,
		1F,
		DeviceLimits(1, 256, 16384, Long.MAX_VALUE, 1, 8, 1),
		DeviceFeatures(true, isVulkan, false, false, false, false, false, false),
		setOf(),
		HintsAndWorkarounds(false, false, false, false),
		DeviceType.OTHER
	)

	private object ClassPathShaders : ShaderSource {
		private val includes = mutableMapOf<Identifier, ShaderSource.CachedIncludeSource?>()

		private fun load(file: Identifier) =
			javaClass.classLoader.getResourceAsStream("assets/${file.namespace}/${file.path}")
				?.use { it.readAllBytes().decodeToString() }

		override fun getShader(id: Identifier, type: ShaderType): String? = load(type.idConverter().idToFile(id))

		override fun getInclude(id: Identifier): ShaderSource.CachedIncludeSource? = includes.getOrPut(id) {
			val name = id.withPath { it.removeSuffix(ShaderManager.SHADER_INCLUDE_EXTENSION) }
			load(ShaderManager.SHADER_INCLUDE_CONVERTER.idToFile(name))
				?.let { ShaderSource.CachedIncludeSource.create(id, it) }
		}

		override fun close() {}
	}

	private val customPipelines = CustomRenderPipelines::class.java.fields
		.filter { Modifier.isStatic(it.modifiers) && it.type == RenderPipeline::class.java }
		.associate { it.name to it.get(null) as RenderPipeline }

	private fun compile(pipeline: RenderPipeline, deviceInfo: DeviceInfo): BackendRenderPipeline.CreateInfo? {
		val renderSystemDevice = RenderSystem::class.java.getDeclaredField("DEVICE")
		renderSystemDevice.isAccessible = true
		renderSystemDevice.set(null, stub<GpuDevice> { method, _ ->
			check(method == "getDeviceInfo") { "Compiling a pipeline should not use GpuDevice.$method" }
			deviceInfo
		})
		var result: BackendRenderPipeline.CreateInfo? = null
		val backend = stub<GpuDeviceBackend> { method, args ->
			when (method) {
				"getDeviceInfo" -> deviceInfo
				"compilePipeline" -> {
					result = args.single() as BackendRenderPipeline.CreateInfo
					BackendRenderPipeline.Pending.NULL
				}

				else -> error("Compiling a pipeline should not use GpuDeviceBackend.$method")
			}
		}
		try {
			PipelineBuilder(backend).compilePipeline(pipeline, ClassPathShaders, Executor(Runnable::run)).join()
		} finally {
			renderSystemDevice.set(null, null)
		}
		return result
	}

	private fun assumeCompilerIsAvailable() {
		try {
			Shaderc.getLibrary()
			Spvc.getLibrary()
		} catch (ex: LinkageError) {
			Assumptions.abort<Unit>("The shader compiler is not available on this system: $ex")
		}
	}

	@TestFactory
	fun testVulkan() = customPipelines.map { (name, pipeline) ->
		DynamicTest.dynamicTest(name) {
			assumeCompilerIsAvailable()
			Assertions.assertNotNull(compile(pipeline, deviceInfo("Vulkan", true)), "See the log for the error")
		}
	}

	@TestFactory
	fun testOpenGL() = customPipelines.map { (name, pipeline) ->
		DynamicTest.dynamicTest(name) {
			assumeCompilerIsAvailable()
			val createInfo = compile(pipeline, deviceInfo("OpenGL", false))
				?: Assertions.fail("See the log for the error")
			val shaders = GlPipelineRecompiler(object : GlDebugLabel() {}, false).decompileShaders(createInfo)
			Assertions.assertNotNull(shaders, "See the log for the error")
		}
	}

	@TestFactory
	fun testDrawsToTheMainTarget() = customPipelines.map { (name, pipeline) ->
		DynamicTest.dynamicTest(name) {
			Assertions.assertEquals(1, pipeline.colorTargetStates.size, "The game refuses to use a pipeline without a color target")
		}
	}
}
