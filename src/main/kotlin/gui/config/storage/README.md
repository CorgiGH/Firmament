<!--
SPDX-FileCopyrightText: 2025 Linnea Gräf <nea@nea.moe>

SPDX-License-Identifier: CC0-1.0
-->

# Plan for the 2026 Config Renewal of Firmament

The current config system in Firmament is not growing at a reasonable pace. Here is a list of my grievances with it:

- the config files are split, resulting in making migrations between different config files (which might load in
  different order) difficult
- it is difficult to detect extraneous properties / files, because not all files are loaded and consumed at once
- profile specific data should be in a different hierarchy. the current hierarchy of `profiles/topic/<uuid>.json` orders
  data from different profiles to be closer than data from the same profile. this also contributes to the two former
  problems.

## Goals

- i want to retain having multiple different files for different topics, as well as a folder structure that makes sense
  for profiles.
- i want to split up "storage" type data, with "config" type data
- i want to support partial loads with some broken files (resetting the files that are broken)
- i want to support backups on any detected error (or simply at will)
	- notably i do not care about the structure of the backups much. even just a all json files merged backup is fine
	  for me, for now.

## Implementation

### FirstLevelSplitJsonFolder

One of the basic components of this new config folder is a `FirstLevelSplitJsonFolder`. A `FLSJF` takes in a folder
containing multiple JSON-files and loads all of them unconditionally. Each file is then inserted side by side into a
json object, to be processed further by other mechanisms.

In essence the `FLSJF` takes a folder structure like this:

```
file-1.json
file-2.json
file-3.json
```

and turns it into a single merged json object:

```json
{
	"file-1": "the json content of file-1.json",
	"file-2": "the json content of file-2.json",
	"file-3": "the json content of file-3.json"
}
```

Each file is written completely or not at all, as soon as something in it changed. The version from before that change
stays next to it as `file-1.json.old`. A file that cannot be read is renamed to `file-1.json.broken-${time}`, and the old
version takes its place. The other files are not affected.

Nota bene: Folders are wholesale ignored.

### Config folders

Firmament stores all configs and data in the root config folder `./config/firmament`.

- Any config data is stored as an [`FLSJF`](#firstlevelsplitjsonfolder) in the root config folder
- Any generic storage data is stored as an [`FLSJF`](#firstlevelsplitjsonfolder) in `${rootConfigFolder}/storage/`.
- Any profile specific storage data is stored as an [`FLSJF`](#firstlevelsplitjsonfolder) for each profile in `${rootConfigFolder}/profiles/${profileUuid}/`.

Only what the player chose is written. Everything else follows the start values, which may be different with every
version and with every set of installed mods. A file with nothing in it is deleted.

Configs of the original Firmament (config version 1000 and before) contain every value. `OriginalSettings` removes the
ones that nobody touched, once, before the `ConfigFixEvent` for version 1001 is published.
