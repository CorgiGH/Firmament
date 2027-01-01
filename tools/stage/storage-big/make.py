#!/usr/bin/env python3
"""27 invented storage pages, as somebody has them who plays a lot: 9 ender chest pages and 18 backpacks. And two items to
carry around. Writes them into menus/ beside this file. run-all.sh calls it before the script."""
import json, os

here = os.path.dirname(os.path.abspath(__file__))
GOODS = [
    ("diamond_sword", "§6Heroic Hyperion", ["§7Damage: §c+260", "§6§lLEGENDARY SWORD"], "HYPERION"),
    ("diamond_pickaxe", "§5Mithril Pickaxe", ["§7Mining Speed: §a+400", "§5§lEPIC PICKAXE"], "MITHRIL_PICKAXE"),
    ("bow", "§9Runaan's Bow", ["§9§lRARE BOW"], "RUNAANS_BOW"),
    ("emerald", "§aEnchanted Emerald", ["§a§lUNCOMMON"], "ENCHANTED_EMERALD"),
    ("rotten_flesh", "§fRotten Flesh", ["§f§lCOMMON"], "ROTTEN_FLESH"),
    ("golden_apple", "§dGolden Treat", ["§d§lMYTHIC"], "GOLDEN_TREAT"),
]


def item(slot, id, name, lore=(), sb=None, count=1):
    out = {"slot": slot, "id": "minecraft:" + id, "count": count, "name": name, "lore": list(lore)}
    return {**out, "data": {"id": sb}} if sb else out


def menu(file, title, items):
    with open(os.path.join(here, "menus", file + ".json"), "w") as f:
        json.dump({"title": title, "rows": 6, "items": items}, f, ensure_ascii=False)


def page(file, title, seed):
    items = [item(i, "black_stained_glass_pane", " ") for i in range(9)]
    for n in range(45):
        if (n * 3 + seed) % 7 >= 2:
            items.append(item(9 + n, *GOODS[(n + seed) % 6], 1 + n % 32))
    menu(file, title, items)


os.makedirs(os.path.join(here, "menus"), exist_ok=True)
for i in range(9):
    page(f"ender{i + 1}", f"Ender Chest ({i + 1}/9)", i)
for i in range(18):
    page(f"backpack{i + 1}", f"Jumbo Backpack (Slot #{i + 1})", 10 + i)
menu("storage", "Storage", [item(i, "black_stained_glass_pane", " ") for i in range(9)]
     + [item(9 + i, "purple_stained_glass_pane", f"§aEnder Chest Page {i + 1}") for i in range(9)]
     + [item(27 + i, "player_head", f"§6Backpack Slot {i + 1}") for i in range(18)])
with open(os.path.join(here, "menus", "inventory.json"), "w") as f:
    json.dump({"items": [item(9, "gold_ingot", "Gold Ingot", count=5), item(10, "iron_ingot", "Iron Ingot", count=7)]}, f)
