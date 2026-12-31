package moe.nea.firmament.test.testutil

import com.google.auto.service.AutoService
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.Extension
import org.junit.jupiter.api.extension.ExtensionContext
import moe.nea.firmament.test.FirmTestBootstrap

@AutoService(Extension::class)
class AutoBootstrapExtension : Extension, BeforeAllCallback {
	override fun beforeAll(context: ExtensionContext) {
		// This class comes from another loader than the tests, and their classes of the game are the ones that count.
		Class.forName(FirmTestBootstrap::class.java.name, true, context.requiredTestClass.classLoader)
	}
}
