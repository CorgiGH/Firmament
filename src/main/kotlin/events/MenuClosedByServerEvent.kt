package moe.nea.firmament.events

/** The server has closed the open menu. When this is cancelled the menu is gone all the same, but its screen stays. */
class MenuClosedByServerEvent : FirmamentEvent.Cancellable() {
	companion object : FirmamentEventBus<MenuClosedByServerEvent>()
}
