package moe.nea.firmament.features.inventory.buttons

import me.shedaniel.math.Point
import me.shedaniel.math.Rectangle
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import moe.nea.firmament.gui.window.Kind
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.gui.window.UiScreen
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.ClipboardUtils
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.mc.RequiresComponents
import moe.nea.firmament.util.tr

/** Around a picture of the inventory: click to add, drag to move, right-click to remove. Every step is saved. */
@OptIn(RequiresComponents::class)
class InventoryButtonEditor(parent: Screen?) :
	UiScreen(Component.literal("Buttons around the inventory"), parent) {

	/** The list that opens at a clicked place, or the two fields behind "Something else...". */
	private class Chooser(
		/** The button being changed, or a new one that is not placed yet. */
		val button: InventoryButton,
		val at: Point,
		var custom: Boolean = false,
		var command: String = button.command.orEmpty(),
		var picture: String = button.icon.orEmpty(),
	)

	private val atOpening = InventoryButtons.DConfig.data.buttons.map { it.copy() }
	private var buttons by InventoryButtons.DConfig.data::buttons
	private val history = ArrayDeque<List<InventoryButton>>()
	private var chooser: Chooser? = null
	private var focusCommand = false

	private var dragStart: Point? = null
	private var grabbed = Point()
	private var moved = false

	private val gui get() = Rectangle(width / 2 - 88, height / 2 - 83, 176, 166)

	private fun mouse() = Point(
		MC.instance.mouseHandler.getScaledXPos(MC.window).toInt(),
		MC.instance.mouseHandler.getScaledYPos(MC.window).toInt(),
	)

	/** Before every change. */
	private fun remember() {
		history.add(buttons.map { it.copy() })
		InventoryButtons.DConfig.markDirty()
	}

	private fun undo() {
		buttons = history.removeLastOrNull()?.toMutableList() ?: return
		InventoryButtons.DConfig.markDirty()
		chooser = null
	}

	override fun draw(ui: Ui) {
		val gui = gui
		ui.wrapped(
			tr(
				"firmament.inventory-buttons.help",
				"Click an empty spot to add a button. Drag to move it. Right-click a button to remove it."
			).string,
			12, 8, width - 24, Theme.TEXT
		)
		ui.area("Empty spot", 0, 0, width, height) {
			// Where the mouse is now, which can be ahead of where it was when this was drawn.
			addAt(mouse().x, mouse().y)
		}
		ui.fill(gui.x, gui.y, gui.width, gui.height, Theme.SIDE)
		ui.outline(gui.x, gui.y, gui.width, gui.height, Theme.LINE)
		ui.area("", gui.x, gui.y, gui.width, gui.height)
		drawActions(ui, gui)
		buttons.forEach { drawButton(ui, gui, it) }
		drawBottom(ui)
		chooser?.let { drawChooser(ui, it) }
		pointedHint?.let { ui.text(it, (width - ui.width(it)) / 2, height - 34, Theme.SOFT) }
	}

	private fun drawActions(ui: Ui, gui: Rectangle) {
		fun action(row: Int, label: String, kind: Kind = Kind.NORMAL, click: () -> Unit) =
			ui.button(label, gui.x + 8, gui.y + 30 + row * 22, gui.width - 16, kind = kind, click = click)
		action(0, tr("firmament.inventory-buttons.add-basics", "Add the 5 basics").string) {
			addAll(InventoryButtonTemplates.basics())
		}
		action(1, tr("firmament.inventory-buttons.add-warps", "Add all warps").string) {
			addAll(InventoryButtonTemplates.allWarps())
		}
		action(2, tr("firmament.inventory-buttons.copy", "Copy my buttons for a friend").string) {
			ClipboardUtils.setTextContent(InventoryButtonTemplates.saveTemplate(buttons))
			Note.show(tr("firmament.inventory-buttons.copied", "Copied. Send it to your friend.").string)
		}
		action(3, tr("firmament.inventory-buttons.paste", "Paste buttons from a friend").string) { paste() }
		action(4, tr("firmament.inventory-buttons.remove-all", "Remove all buttons").string, Kind.DANGER) {
			if (buttons.isNotEmpty()) {
				remember()
				buttons.clear()
			}
		}
	}

	/** Adds those whose command has no button yet, each in its place or the next free one. */
	private fun addAll(wanted: List<InventoryButton>) {
		remember()
		for (button in wanted) {
			if (buttons.any { it.command == button.command }) continue
			InventoryButtonTemplates.place(button, buttons, gui)?.let(buttons::add)
		}
	}

	private fun paste() {
		val pasted = InventoryButtonTemplates.loadTemplate(ClipboardUtils.getTextContents())
		if (pasted.isNullOrEmpty()) {
			Note.show(
				tr("firmament.inventory-buttons.nothing-pasted", "There are no buttons in what you copied.").string,
				bad = true
			)
			return
		}
		remember()
		buttons = mutableListOf()
		// Some presets lie on top of the inventory, those move next to it.
		for (button in pasted) InventoryButtonTemplates.place(button, buttons, gui)?.let(buttons::add)
		if (buttons.any { it.icon.orEmpty().startsWith("extra:") })
			Note.show(tr("firmament.inventory-buttons.no-picture", "One button has no picture. Click it to pick one.").string)
	}

	private fun drawButton(ui: Ui, gui: Rectangle, button: InventoryButton) {
		val bounds = button.getBounds(gui)
		ui.graphics.pose().pushMatrix()
		ui.graphics.pose().translate(bounds.x.toFloat(), bounds.y.toFloat())
		button.render(ui.graphics)
		ui.graphics.pose().popMatrix()
		val name = InventoryButtonTemplates.choiceFor(button.command)?.name ?: "/${button.command}"
		val pointed = ui.area(
			name, bounds.x, bounds.y, bounds.width, bounds.height,
			hint = tr("firmament.inventory-buttons.button-hint", "$name: click to change, right-click to remove").string,
			right = {
				remember()
				buttons.removeIf { it === button }
			},
			drag = { x, y, done -> drag(button, x, y, done) },
		)
		if (pointed) ui.outline(bounds.x, bounds.y, bounds.width, bounds.height, Theme.TEXT)
	}

	private fun drag(button: InventoryButton, x: Int, y: Int, done: Boolean) {
		val start = dragStart ?: Point(x, y).also {
			dragStart = it
			val bounds = button.getBounds(gui)
			grabbed = Point(x - bounds.x, y - bounds.y)
			moved = false
			chooser = null
		}
		if (!moved && (x - start.x) * (x - start.x) + (y - start.y) * (y - start.y) >= 16) {
			remember()
			moved = true
		}
		if (moved) {
			val target = InventoryButtonTemplates.snap(button, gui, x - grabbed.x, y - grabbed.y)
			if (InventoryButtonTemplates.fits(target, buttons.filter { it !== button }, gui)) {
				button.x = target.x
				button.y = target.y
				button.anchorRight = target.anchorRight
				button.anchorBottom = target.anchorBottom
			}
		}
		if (done) {
			if (moved) InventoryButtons.DConfig.markDirty()
			else chooser = Chooser(button, Point(x, y))
			dragStart = null
		}
	}

	private fun addAt(x: Int, y: Int) {
		if (chooser != null) {
			chooser = null
			return
		}
		val button = InventoryButtonTemplates.snap(InventoryButton(0, 0, false, false), gui, x - 9, y - 9)
		if (InventoryButtonTemplates.fits(button, buttons, gui)) chooser = Chooser(button, Point(x, y))
	}

	private fun put(chooser: Chooser, icon: String, command: String) {
		remember()
		chooser.button.icon = icon
		chooser.button.command = command
		if (buttons.none { it === chooser.button }) buttons.add(chooser.button)
		this.chooser = null
	}

	private fun drawChooser(ui: Ui, chooser: Chooser) {
		val rows = (InventoryButtonTemplates.choices.size + 1) / 2
		val width = 220
		val height = if (chooser.custom) 104 else 8 + rows * 18 + 18
		val x = chooser.at.x.coerceIn(2, maxOf(2, this.width - width - 2))
		val y = chooser.at.y.coerceIn(2, maxOf(2, this.height - height - 2))
		ui.fill(x, y, width, height, Theme.PANEL or 0xFF000000.toInt())
		ui.outline(x, y, width, height, Theme.GOLD)
		ui.area("", x, y, width, height)
		if (chooser.custom) {
			drawCustom(ui, chooser, x, y, width)
			return
		}
		InventoryButtonTemplates.choices.forEachIndexed { index, choice ->
			val cellX = x + 4 + (index % 2) * 107
			val cellY = y + 4 + (index / 2) * 18
			val pointed = ui.area(choice.name, cellX, cellY, 105, 17, hint = choice.needs) {
				put(chooser, choice.icon, choice.command)
			}
			ui.fill(cellX, cellY, 105, 17, if (pointed) Theme.ROW_POINTED else Theme.ROW)
			ui.graphics.item(InventoryButton.getItemForName(choice.icon).upgrade(), cellX + 1, cellY)
			ui.text(choice.name, cellX + 20, cellY + 5, maxWidth = 84)
		}
		ui.button(
			tr("firmament.inventory-buttons.something-else", "Something else...").string,
			x + 4, y + 4 + rows * 18 + 1, width - 8
		) {
			chooser.custom = true
			focusCommand = true
		}
	}

	private fun drawCustom(ui: Ui, chooser: Chooser, x: Int, y: Int, width: Int) {
		ui.text(
			tr("firmament.inventory-buttons.what", "What should it open? Example: warp hub").string,
			x + 6, y + 6, maxWidth = width - 12
		)
		ui.field("command", chooser.command, x + 6, y + 18, width - 12, hint = "warp hub") {
			chooser.command = it
		}
		ui.text(
			tr("firmament.inventory-buttons.picture", "Picture: type an item name").string,
			x + 6, y + 40, maxWidth = width - 12
		)
		ui.field("picture", chooser.picture, x + 6, y + 52, width - 36, hint = "Diamond") {
			chooser.picture = it
		}
		val icon = iconFor(chooser.picture)
		if (icon != null)
			ui.graphics.item(InventoryButton.getItemForName(icon).upgrade(), x + width - 24, y + 51)
		else
			ui.text("?", x + width - 18, y + 55, Theme.BAD)
		val command = chooser.command.trim().removePrefix("/")
		ui.button(
			tr("firmament.inventory-buttons.save", "Save button").string,
			x + 6, y + 82, width - 12,
			enabled = command.isNotEmpty() && icon != null,
			kind = Kind.MAIN,
		) {
			put(chooser, icon!!, command)
		}
		if (focusCommand) {
			focusCommand = false
			edit("command")
		}
	}

	private var lastTyped: String? = null
	private var lastIcon: String? = null

	/** The id of the item that is meant by [typed], or null when there is none. */
	@OptIn(ExpensiveItemCacheApi::class)
	private fun iconFor(typed: String): String? {
		if (typed == lastTyped) return lastIcon
		lastTyped = typed
		val text = typed.trim()
		val id = text.uppercase().replace(' ', '_')
		val vanilla = "minecraft:" + text.lowercase().replace(' ', '_')
		fun named(match: (String) -> Boolean) = RepoManager.neuRepo.items.items?.values.orEmpty()
			.firstOrNull { match(it.displayName.replace(Regex("§."), "")) }?.skyblockItemId
		lastIcon = when {
			text.isEmpty() -> "minecraft:paper"
			text.contains(':') -> text.takeIf { InventoryButton.getCustomItem(it) != null }
			RepoManager.getNEUItem(SkyblockId(id)) != null -> id
			else -> named { it.equals(text, ignoreCase = true) }
				?: vanilla.takeIf { InventoryButton.getCustomItem(it) != null }
				?: named { it.contains(text, ignoreCase = true) }
		}
		return lastIcon
	}

	private fun drawBottom(ui: Ui) {
		val y = height - 20
		val x = width / 2 - 98
		ui.button(tr("firmament.inventory-buttons.undo", "Undo").string, x, y, 62, enabled = history.isNotEmpty()) { undo() }
		ui.button(tr("firmament.inventory-buttons.cancel", "Cancel").string, x + 67, y, 62) {
			buttons = atOpening.toMutableList()
			InventoryButtons.DConfig.markDirty()
			onClose()
		}
		ui.button(tr("firmament.inventory-buttons.done", "Done").string, x + 134, y, 62, kind = Kind.MAIN) { onClose() }
	}

	override fun escape() {
		if (chooser != null) chooser = null
		else onClose()
	}

}
