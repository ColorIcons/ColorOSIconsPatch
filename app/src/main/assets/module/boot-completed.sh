#!/system/bin/sh
MODPATH=${0%/*}

# NoMount injects rules after post-fs-data; rebind once boot mounting has completed.
if [ -L /data/adb/metamodule ]; then
  metamodule_id=$(basename "$(readlink /data/adb/metamodule)")
  [ "$metamodule_id" = nomount ] && sh "$MODPATH/mount-icons.sh"
fi
