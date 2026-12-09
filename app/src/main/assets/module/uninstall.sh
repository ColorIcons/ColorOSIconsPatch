#!/system/bin/sh

MODPATH="${0%/*}"
PERSIST_DIR="/data/adb/ColorOSIconsPatch"
LEGACY_DIR="/data/adb/colorosiconspatch"

# Unmount only mounts whose source root is this module's persistent icon tree.
for target in \
  /my_product/media/theme/uxicons/hdpi \
  /data/oplus/uxicons \
  /my_stock/media/theme/uxicons/xhdpi \
  /my_stock/media/theme/uxicons/xxhdpi \
  /my_stock/media/theme/uxicons/xxxhdpi; do
  mountpoint -q "$target" 2>/dev/null || continue
  awk -v target="$target" -v source="$PERSIST_DIR/uxicons" '
    $5 == target {
      for (i = 7; i <= NF; i++) if ($i == "-") {
        if ($(i + 2) == source) found = 1
        break
      }
    }
    END { exit !found }
  ' /proc/self/mountinfo && umount "$target" 2>/dev/null
done

# Remove generated links and persistent icon data from current and legacy locations.
[ -L "$MODPATH/uxicons" ] && rm -f "$MODPATH/uxicons"
rm -rf "$PERSIST_DIR" "$LEGACY_DIR"
