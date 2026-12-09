#!/system/bin/sh
MODPATH=${0%/*}
[ -L /data/adb/metamodule ] && exit 0
sh "$MODPATH/mount-icons.sh"
