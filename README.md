<!--
SPDX-FileCopyrightText: 2023 Linnea Gräf <nea@nea.moe>

SPDX-License-Identifier: CC0-1.0
-->

# Firmament, changed for two players

This is a changed version of [Firmament](https://github.com/FirmamentMC/Firmament) by Linnea Gräf and contributors. It
was made in December 2026 from their branch `mc-26.2` (commit c1755d21) and moved to Minecraft 26.3. The people behind the
original have nothing to do with this version, so please do not ask them for help with it.

## Put it in

1. Get the [Fabric Loader](https://fabricmc.net/use/installer/), 0.19.5 or newer, and choose Minecraft 26.3 in it, not the
   newest version.
2. Take any other Firmament file out of your `mods` folder. Then put the file that ends in `.jar` from the
   [newest release](https://github.com/CorgiGH/Firmament/releases/latest) into it. Everything it needs lies inside, nothing
   else has to be installed.
3. Join SkyBlock. One line in chat names the key that opens the window: U, or none if another mod already uses U.
   `/firm` opens it too.

## What it does

- **One window for everything**: all settings, all keys, a search that finds both, and Undo for what you just changed.
- **Places**: Shift + U saves the spot you stand on, O sends it to your party or a friend. A click in chat shows the way
  to a spot somebody sent you. Routes and all people of SkyBlock are in the same window.
- **Storage**: ender chest and backpacks in one window, with a search through all pages and names for them.
- **Items**: a list of all SkyBlock items with their recipes, prices, missing enchants, and a clock time for countdowns.
- **Inventory**: lock slots, link two of them, buttons of your own around it.
- **Commands** on keys and on a wheel, and small helpers for mining, events and chat.

What another of your mods already does starts switched off, and its row in the settings says so.

## What it loads from the internet

| What | From where |
|---|---|
| Items and recipes | github.com (NotEnoughUpdates-REPO) |
| Bazaar prices | api.hypixel.net, the part that is open to everybody |
| Auction prices | api.eliteskyblock.com |
| Pictures from links in chat | only websites that are allowed in the settings, and only when you point at the link |

It sends nothing about you, and it never touches your login. `ServersTest` fails when the code names another server.

## Licence

Most of it is licensed under the GPL, version 3 or later, some pictures under Creative Commons licences. The
[reuse](https://github.com/fsfe/reuse-tool) files name the licence of every file, and `LICENSES` has their texts. The
source code of a finished file lies inside it as `META-INF/firmament-source.zip`.

## Build it

`./gradlew test assemble` with Java 25 puts the mod into `build/libs`. The scripts in `tools/stage` are our
test games. The program that plays them is not part of this repository.
