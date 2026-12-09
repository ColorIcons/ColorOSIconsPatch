#!/system/bin/sh
MODPATH=${0%/*}
[ -L /data/adb/metamodule ] || exit 0
metamodule_id=$(basename "$(readlink /data/adb/metamodule)")
[ "$metamodule_id" = nomount ] && exit 0
sh "$MODPATH/mount-icons.sh"
