#!/bin/sh

SKIPMOUNT=false
PROPFILE=true
POSTFSDATA=true
LATESTARTSERVICE=true

PERSIST_DIR="/data/adb/ColorOSIconsPatch"
PERSIST_ICONS="$PERSIST_DIR/uxicons"
MODULE_ICONS="$MODPATH/uxicons"

mkdir -p "$PERSIST_ICONS" || abort "Create persistent icon directory failed"
rm -rf "$MODULE_ICONS"

set_perm_recursive "$MODPATH" 0 0 0755 0644
# Installer chmod follows symlinks, so create this link after recursive permissions.
ln -s "$PERSIST_ICONS" "$MODULE_ICONS" || abort "Link module icon directory failed"
chmod 0755 "$PERSIST_DIR" "$PERSIST_ICONS" || abort "Fix persistent icon directory permissions failed"
for script in action.sh post-fs-data.sh post-mount.sh mount-icons.sh service.sh boot-completed.sh uninstall.sh; do
  set_perm "$MODPATH/$script" 0 0 0755
done
ui_print "- ColorOS Icons Patch"
ui_print "- Persistent icons: $PERSIST_ICONS"
