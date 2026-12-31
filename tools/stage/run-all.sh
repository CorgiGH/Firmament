#!/usr/bin/env bash
# Plays every script of this folder in hidden games, three at a time. usage: run-all.sh MOD.jar [--bare] [NAME...]
# The hidden game lives in ../../../../stage (play.py). Result per script on the last lines, pictures in $STAGE_GAMES/tg-all-NAME/screenshots.
H=$(dirname "$(readlink -f "$0")"); P=$(readlink -f "$H/../../../../stage/play.py"); export STAGE_GAMES=${STAGE_GAMES:-$(dirname "$P")/games}
J=$(readlink -f "$1"); shift; X=(); [ "${1:-}" = --bare ] && { X=(--bare); shift; }
A=(places storage chat commands core items pack chat-ring window window-sizes window-narrow window-taken window-title); [ $# -gt 0 ] && A=("$@")
one() {
	local n=$1 g=$STAGE_GAMES/tg-all-$1 o=(--jar "$J" --dir "all-$1" --seconds 420 "${X[@]}"); rm -rf "$g"
	case $n in
		core) mkdir -p "$g/config/firmament"; cp "$H"/core-settings/* "$g/config/firmament/"; o+=(--keep);;
		chat-ring) mkdir -p "$g/config/firmament"; echo '{"ability-cooldown":true}' > "$g/config/firmament/pickaxe-info.json"; o+=(--keep);;
		pack) o+=(--pack "$(ls -S ~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/instances/Skyblocker/minecraft/downloads/*/* | head -1)");;
		window-narrow) o+=(--size 1280x720);;
		window-taken) o+=(--jar "$H/takes-u.jar");;
		window-title) o+=(--also 'modmenu*' --also 'placeholder-api*');;
	esac
	python3 "$P" "$H/$n.script" "${o[@]}" > "$STAGE_GAMES/all-$n.txt" 2>&1
	echo "$n: $(grep -h 'passed\|NO RESULT\|stopped\|refus' "$STAGE_GAMES/all-$n.txt" | head -2 | tr '\n' ' ')$(grep -h '^FAIL' "$STAGE_GAMES/all-$n.txt" | cut -c1-160 | sed 's/^/\n   /')"
}
export -f one; export H P J; for n in "${A[@]}"; do
	while [ "$(jobs -rp | wc -l)" -ge 3 ]; do wait -n; done
	one "$n" & sleep 1
done; wait
