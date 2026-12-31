#!/usr/bin/env python3
# Writes the invented menus of the stage script for items and the item list. Run: python3 -I make_items.py
import json, os, re

here = os.path.dirname(os.path.abspath(__file__))

COLORS = dict(zip("0123456789abcdef", (
    "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray", "dark_gray", "blue",
    "green", "aqua", "red", "light_purple", "yellow", "white")))


def text(line):
    """Hypixel sends its texts in coloured pieces and not with the old colour signs in them."""
    pieces, style = [], {}
    for sign, words in re.findall("(?:§(.))?([^§]*)", line):
        if sign in COLORS:
            style = {"color": COLORS[sign]}
        elif sign == "l":
            style = {**style, "bold": True}
        if words:
            pieces.append({"text": words, **style})
    return {"text": "", "extra": pieces, "italic": False} if pieces else ""


def item(slot, id, name, lore=(), sb=None, count=1, **data):
    parts = {
        "minecraft:custom_name": text(name),
        "minecraft:lore": [text(line) for line in lore],
        "minecraft:tooltip_display": {"hidden_components": ["minecraft:attribute_modifiers"]},
    }
    if sb:
        parts["minecraft:custom_data"] = {"id": sb, **data}
    return {"slot": slot, "stack": {"id": "minecraft:" + id, "count": count, "components": parts}}


def pane(slot):
    return item(slot, "black_stained_glass_pane", "§f ")


def write(file, data):
    with open(os.path.join(here, file), "w") as f:
        json.dump(data, f, indent=1, ensure_ascii=False)


def menu(file, title, rows, items, free=()):
    taken = {i["slot"] for i in items} | set(free)
    write(file, {"title": title, "rows": rows, "items": items + [pane(i) for i in range(rows * 9) if i not in taken]})


UUID = "0c246991-82b4-45dc-9dd1-000000000001"

write("items-inventory.json", {"items": [
    item(0, "diamond", "§aEnchanted Diamond", ["§a§lUNCOMMON"], "ENCHANTED_DIAMOND", 64),
    item(1, "iron_sword", "§6Heroic Hyperion", ["§7Damage: §c+260", "", "§6§lLEGENDARY DUNGEON SWORD"], "HYPERION",
         uuid=UUID, enchantments={"looting": 4, "ultimate_wise": 5, "smite": 7}),
    item(2, "diamond_pickaxe", "§9Titanium Pickaxe", ["§7Mining Speed: §a+310", "", "§9§lRARE PICKAXE"], "TITANIUM_PICKAXE",
         uuid=UUID),
    item(3, "enchanted_book", "§9Enchanted Book", ["§9Sharpness VI", "", "§9§lRARE"], "ENCHANTED_BOOK",
         enchantments={"sharpness": 6}),
    item(4, "nether_star", "§aSkyBlock Menu §7(Click)", ["§7View all of your SkyBlock progress."], "SKYBLOCK_MENU"),
    item(5, "bone", "§7[Lvl 100] §6Enderman", ["§8Combat Pet", "", "§6§lLEGENDARY"], "PET",
         petInfo=json.dumps({"type": "ENDERMAN", "active": False, "exp": 25353230.0, "tier": "LEGENDARY"})),
    item(6, "coal", "§aEnchanted Coal", ["§a§lUNCOMMON", "§6Bazaar Buy Price: §e1,234 Coins"], "ENCHANTED_COAL", 3),
    item(7, "cobblestone", "§fCobblestone", ["§f§lCOMMON"], "COBBLESTONE", 12),
    item(8, "stick", "§aNot a Real Item", ["§a§lUNCOMMON"], "NOT_A_REAL_ITEM"),
    item(9, "oak_planks", "§fOak Wood Planks", ["§f§lCOMMON"], "OAK_LOG", 20),
]})

menu("items-times.json", "Community Shop", 3, [
    item(10, "clock", "§6Dark Auction", ["§7Starts in: §e1h 40m", "§7Event lasts for §e10m§7!", "", "§eClick to view!"]),
    item(12, "gold_ingot", "§6Bank Interest", ["§7Interest in: §b11h 40m", "§7Balance: §620,000,000"]),
    item(14, "wheat", "§eJacob's Contest", ["§7Starts in: §e2 days", "§7Duration: §a20 minutes"]),
    item(16, "chest", "§aBuilding", ["§7Time left: §a1d 11h 40m 12s", "§7Status: §eIn progress"]),
])

GRID = [10, 11, 12, 19, 20, 21, 28, 29, 30]


def table(file, inside, result):
    menu(file, "Craft Item", 6, [*inside, result, item(49, "barrier", "§cClose")], GRID)


nothing = item(23, "barrier", "§cRecipe Required", ["§7Add the items for a valid", "§7recipe in the crafting grid"])
diamond = lambda slot, count: item(slot, "diamond", "§fDiamond", ["§f§lCOMMON"], "DIAMOND", count)
table("items-craft-empty.json", [], nothing)
table("items-craft-half.json", [diamond(10, 32), diamond(11, 12), item(12, "coal", "§fCoal", ["§f§lCOMMON"], "COAL", 3)], nothing)
table("items-craft-ready.json", [diamond(slot, 32) for slot in (11, 19, 20, 21, 29)],
      item(23, "diamond", "§aEnchanted Diamond", ["§a§lUNCOMMON"], "ENCHANTED_DIAMOND"))
