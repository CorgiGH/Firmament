#!/usr/bin/env python3
# Writes the invented menus of the storage stage script. Run from anywhere: python3 -I make.py
import json, os

here = os.path.dirname(os.path.abspath(__file__))


def item(slot, id, name, lore=(), sb=None, uuid=None, count=1):
    out = {"slot": slot, "id": "minecraft:" + id, "count": count, "name": name, "lore": list(lore)}
    if sb:
        out["data"] = {"id": sb, **({"uuid": uuid} if uuid else {})}
    return out


def pane(slot, colour="black", name=" "):
    return item(slot, colour + "_stained_glass_pane", name)


def menu(file, title, rows, items):
    with open(os.path.join(here, file), "w") as f:
        json.dump({"title": title, "rows": rows, "items": items}, f, indent=1, ensure_ascii=False)


GOODS = [
    ("diamond_sword", "§6Heroic Hyperion", ["§7Damage: §c+260", "§6§lLEGENDARY SWORD"], "HYPERION"),
    ("diamond_pickaxe", "§5Mithril Pickaxe", ["§7Mining Speed: §a+400", "§5§lEPIC PICKAXE"], "MITHRIL_PICKAXE"),
    ("bow", "§9Runaan's Bow", ["§7Damage: §c+160", "§9§lRARE BOW"], "RUNAANS_BOW"),
    ("emerald", "§aEnchanted Emerald", ["§a§lUNCOMMON"], "ENCHANTED_EMERALD"),
    ("rotten_flesh", "§fRotten Flesh", ["§f§lCOMMON"], "ROTTEN_FLESH"),
    ("golden_apple", "§dGolden Treat", ["§7Used to feed pets.", "§d§lMYTHIC"], "GOLDEN_TREAT"),
]


def page(file, title, rows, seed):
    items = [pane(i) for i in range(9)]
    for n in range((rows - 1) * 9):
        if (n * 3 + seed) % 7 < 2:
            continue
        id, name, lore, sb = GOODS[(n + seed) % len(GOODS)]
        uuid = "0c246991-82b4-45dc-9dd1-%012d" % (seed * 100 + n) if n % 4 == 0 else None
        items.append(item(9 + n, id, name, lore, sb, uuid, 1 if uuid else 1 + n % 32))
    menu(file, title, rows, items)


page("ender1.json", "Ender Chest (1/3)", 6, 0)
page("ender2.json", "Ender Chest (2/3)", 6, 1)
page("ender3.json", "Ender Chest (3/3)", 3, 2)
page("backpack1.json", "Jumbo Backpack (Slot #1)", 6, 3)
page("backpack2.json", "Small Backpack (Slot #2)", 2, 4)
page("backpack5.json", "Large Backpack (Slot #5)", 4, 5)

overview = [pane(i) for i in range(9)]
for i in range(9):
    overview.append(pane(9 + i, "purple", "§aEnder Chest Page %d" % (i + 1)) if i < 3
                    else pane(9 + i, "red", "§cLocked Page"))
for i in range(18):
    slot = 27 + i
    if i + 1 in (1, 2, 5, 7):
        overview.append(item(slot, "player_head", "§6Backpack Slot %d" % (i + 1)))
    elif i < 9:
        overview.append(pane(slot, "brown", "§eEmpty Backpack Slot %d" % (i + 1)))
    else:
        overview.append(item(slot, "gray_dye", "§cLocked Backpack Slot %d" % (i + 1)))
menu("storage.json", "Storage", 6, overview)

wardrobe = [pane(i, "black") for i in range(54)]
for i in range(9):
    wardrobe[36 + i] = item(36 + i, "lime_dye" if i == 0 else "gray_dye", "§7Slot %d" % (i + 1))
wardrobe[53] = item(53, "arrow", "§aNext Page")
menu("wardrobe.json", "(1/2) Armor Sets", 6, wardrobe)

inventory = []
for slot, (id, name, lore, sb) in zip((0, 1, 2, 10, 11, 20), GOODS):
    inventory.append(item(slot, id, name, lore, sb, "1c246991-82b4-45dc-9dd1-%012d" % slot if slot < 3 else None))
with open(os.path.join(here, "inventory.json"), "w") as f:
    json.dump({"items": inventory}, f, indent=1, ensure_ascii=False)
