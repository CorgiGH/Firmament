package moe.nea.firmament.test

import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.objectweb.asm.Type
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.MixinEnvironment
import org.spongepowered.asm.mixin.transformer.IMixinTransformer
import org.spongepowered.asm.service.MixinService
import org.spongepowered.asm.util.Annotations
import net.minecraft.client.gui.screens.Screen
import moe.nea.firmament.init.HandledScreenRiser
import moe.nea.firmament.init.MixinPlugin
import moe.nea.firmament.util.compatloader.ICompatMeta

class MixinTest {
	@Test
	fun hasInstalledMixinTransformer() {
		Assertions.assertInstanceOf(
			IMixinTransformer::class.java,
			MixinEnvironment.getCurrentEnvironment().activeTransformer
		)
	}

	/**
	 * Every mod we integrate with is part of the test environment. If one of them is not found, its mod id has changed.
	 */
	@Test
	fun allIntegrationsAreLoaded() {
		val missing = ICompatMeta.allMetas.map { it.meta }.filter { !it.shouldLoad() }
		Assertions.assertEquals(listOf<String>(), missing.map { it.javaClass.name })
	}

	/**
	 * Minecraft does not override these methods in [Screen], they are added by [HandledScreenRiser].
	 */
	@Test
	fun screenEventMethodsAreAdded() {
		val methods = Screen::class.java.declaredMethods.map { it.name }
		listOf("mouseClicked", "mouseReleased", "mouseDragged", "mouseScrolled", "keyReleased", "charTyped").forEach {
			Assertions.assertTrue(it in methods, it)
		}
	}

	private fun getTargets(mixin: String): List<String> {
		val classNode = MixinService.getService().bytecodeProvider.getClassNode(mixin)
		val annotation = Annotations.getInvisible(classNode, Mixin::class.java)
		return Annotations.getValue<Type>(annotation, "value", true).map { it.className } +
			Annotations.getValue<String>(annotation, "targets", true)
	}

	/**
	 * Loads (but does not initialize) every class targeted by one of our mixins.
	 */
	@TestFactory
	fun allMixinsApply(): List<DynamicTest> {
		val plugin = MixinPlugin.instances.single()
		return plugin.expectedFullPathMixins.sorted().map { mixin ->
			DynamicTest.dynamicTest(mixin.removePrefix(plugin.mixinPackage + ".")) {
				val targets = getTargets(mixin)
				Assertions.assertNotEquals(listOf<String>(), targets)
				targets.forEach {
					val target = Class.forName(it, false, javaClass.classLoader)
					target.declaredMethods // makes the JVM verify the class
				}
				Assertions.assertTrue(mixin in plugin.appliedFullPathMixins, "Mixin was not applied")
			}
		}
	}
}
