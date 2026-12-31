package moe.nea.firmament.features.items

import net.minecraft.world.level.block.Blocks
import net.minecraft.core.Holder
import net.minecraft.tags.BlockTags
import net.minecraft.tags.TagKey
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.level.BlockGetter
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.WorldRenderLastEvent
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.center
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.extraAttributes
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.render.RenderInWorldContext
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.skyblock.SkyBlockItems
import moe.nea.firmament.util.tr

object EtherwarpOverlay {
	val identifier: String
		get() = "etherwarp-overlay"

	@Config
	object TConfig : ManagedConfig(identifier) {
		val etherwarpOverlay by toggle("etherwarp-overlay") { OtherMods.free("etherwarp-overlay.etherwarp-overlay") }
		val cube by toggle("cube") { true }
		val wireframe by toggle("wireframe") { false }
	}

	enum class EtherwarpResult(val label: Component?) {
		SUCCESS(null),
		INTERACTION_BLOCKED(tr("firmament.etherwarp.fail.tooclosetointeractable", "Too close to a block you can click")),
		TOO_DISTANT(tr("firmament.etherwarp.fail.toofar", "Too far away")),
		OCCUPIED(tr("firmament.etherwarp.fail.occupied", "No room there")),
		;

		val color get() = if (this == SUCCESS) 0x3CAC00FF else 0x5AFF0000
	}

	/** Why the block the player looks at right now does not work. */
	private var problem: Component? = null

	val interactionBlocked = Checker(
		setOf(
			Blocks.HOPPER,
			Blocks.CHEST,
			Blocks.ENDER_CHEST,
			Blocks.FURNACE,
			Blocks.CRAFTING_TABLE,
			Blocks.CAULDRON,
			Blocks.WATER_CAULDRON,
			Blocks.ENCHANTING_TABLE,
			Blocks.DISPENSER,
			Blocks.DROPPER,
			Blocks.BREWING_STAND,
			Blocks.TRAPPED_CHEST,
			Blocks.LEVER,
		),
		setOf(
			BlockTags.DOORS,
			BlockTags.TRAPDOORS,
			BlockTags.ANVIL,
			BlockTags.FENCE_GATES,
		)
	)

	data class Checker<T : Any>(
		val direct: Set<T>,
		val byTag: Set<TagKey<T>>,
	) {
		fun matches(entry: Holder<T>): Boolean {
			return entry.value() in direct || checkTags(entry, byTag)
		}
	}

	val etherwarpHallpasses = Checker(
		setOf(
			Blocks.CREEPER_HEAD,
			Blocks.CREEPER_WALL_HEAD,
			Blocks.DRAGON_HEAD,
			Blocks.DRAGON_WALL_HEAD,
			Blocks.SKELETON_SKULL,
			Blocks.SKELETON_WALL_SKULL,
			Blocks.WITHER_SKELETON_SKULL,
			Blocks.WITHER_SKELETON_WALL_SKULL,
			Blocks.PIGLIN_HEAD,
			Blocks.PIGLIN_WALL_HEAD,
			Blocks.ZOMBIE_HEAD,
			Blocks.ZOMBIE_WALL_HEAD,
			Blocks.PLAYER_HEAD,
			Blocks.PLAYER_WALL_HEAD,
			Blocks.REPEATER,
			Blocks.COMPARATOR,
			Blocks.BIG_DRIPLEAF_STEM,
			Blocks.MOSS_CARPET,
			Blocks.PALE_MOSS_CARPET,
			Blocks.COCOA,
			Blocks.LADDER,
			Blocks.SEA_PICKLE,
		),
		setOf(
			BlockTags.FLOWER_POTS,
			BlockTags.WOOL_CARPETS,
		),
	)
	val etherwarpConsidersFat = Checker(
		setOf(), setOf(
			// Wall signs have a hitbox
			BlockTags.ALL_SIGNS, BlockTags.ALL_HANGING_SIGNS,
			BlockTags.BANNERS,
		)
	)


	fun <T : Any> checkTags(holder: Holder<out T>, set: Set<TagKey<out T>>) =
		holder.tags()
			.anyMatch(set::contains)


	fun isEtherwarpTransparent(world: BlockGetter, blockPos: BlockPos): Boolean {
		val blockState = world.getBlockState(blockPos)
		val block = blockState.block
		if (etherwarpConsidersFat.matches(blockState.typeHolder()))
			return false
		if (block.defaultBlockState().getCollisionShape(world, blockPos).isEmpty)
			return true
		if (etherwarpHallpasses.matches(blockState.typeHolder()))
			return true
		return false
	}

	sealed interface EtherwarpBlockHit {
		data class BlockHit(val blockPos: BlockPos, val accuratePos: Vec3?) : EtherwarpBlockHit
		data object Miss : EtherwarpBlockHit
	}

	fun raycastWithEtherwarpTransparency(world: BlockGetter, start: Vec3, end: Vec3): EtherwarpBlockHit {
		return BlockGetter.traverseBlocks<EtherwarpBlockHit, Unit>(
			start, end, Unit,
			{ _, blockPos ->
				if (isEtherwarpTransparent(world, blockPos)) {
					return@traverseBlocks null
				}
//				val defaultedState = world.getBlockState(blockPos).block.defaultState
//				val hitShape = defaultedState.getCollisionShape(
//					world,
//					blockPos,
//					ShapeContext.absent()
//				)
//				if (world.raycastBlock(start, end, blockPos, hitShape, defaultedState) == null) {
//					return@raycast null
//				}
				val partialResult = world.clipWithInteractionOverride(
					start,
					end,
					blockPos,
					Shapes.block(),
					world.getBlockState(blockPos).block.defaultBlockState()
				)
				return@traverseBlocks EtherwarpBlockHit.BlockHit(blockPos, partialResult?.location)
			},
			{ EtherwarpBlockHit.Miss })
	}

	@Subscribe
	fun renderEtherwarpOverlay(event: WorldRenderLastEvent) {
		problem = null
		if (!TConfig.etherwarpOverlay) return
		val player = MC.player ?: return
		val heldItem = MC.stackInHand.accessor()
		val warpsWhileSneaking = heldItem.extraAttributes.contains("ethermerge") && player.isShiftKeyDown
		if (!warpsWhileSneaking && heldItem.skyBlockId != SkyBlockItems.ETHERWARP_CONDUIT) return
		val range = 57 + heldItem.extraAttributes.getIntOr("tuned_transmission", 0)

		val world = player.level()
		val start = player.eyePosition
		val end = player.getViewVector(0F).scale(160.0).add(start)
		val hitResult = raycastWithEtherwarpTransparency(
			world,
			start,
			end,
		)
		if (hitResult !is EtherwarpBlockHit.BlockHit) return
		val blockPos = hitResult.blockPos
		val success = run {
			if (!isEtherwarpTransparent(world, blockPos.above()))
				EtherwarpResult.OCCUPIED
			else if (!isEtherwarpTransparent(world, blockPos.above(2)))
				EtherwarpResult.OCCUPIED
			else if (start.distanceToSqr(hitResult.accuratePos ?: blockPos.center()) > range * range)
				EtherwarpResult.TOO_DISTANT
			else if ((MC.instance.hitResult as? BlockHitResult)
					?.takeIf { it.type == HitResult.Type.BLOCK }
					?.let { interactionBlocked.matches(world.getBlockState(it.blockPos).typeHolder()) }
					?: false
			)
				EtherwarpResult.INTERACTION_BLOCKED
			else
				EtherwarpResult.SUCCESS
		}
		problem = success.label
		RenderInWorldContext.renderInWorld(event) {
			if (TConfig.cube) block(blockPos, success.color)
			if (TConfig.wireframe) wireframeCube(blockPos, 10f)
		}
	}

	@Subscribe
	fun showProblem(event: HudRenderEvent) {
		val text = problem ?: return
		val width = MC.font.width(text)
		val left = (event.context.guiWidth() - width) / 2
		val top = event.context.guiHeight() / 2 + 12
		event.context.fill(left - 2, top - 2, left + width + 2, top + 9, 0xA0000000.toInt())
		event.context.text(MC.font, text, left, top, Theme.BAD, false)
	}
}
