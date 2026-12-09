#!/system/bin/sh
# Keep the source directory stable so file additions and atomic replacements stay visible.
SOURCE=/data/adb/ColorOSIconsPatch/uxicons
[ -d "$SOURCE" ] || exit 1
[ ! -L "$SOURCE" ] || exit 1
chmod 0755 "$SOURCE" || exit 1
android_ver=$(getprop ro.build.version.release | cut -d. -f1)
case "$android_ver" in
  ''|*[!0-9]*) echo "ColorOSIconsPatch: invalid Android release: $android_ver" >&2; exit 1 ;;
esac
if [ "$android_ver" -ge 16 ]; then
  TARGETS="/my_product/media/theme/uxicons/hdpi /data/oplus/uxicons"
else
  TARGETS="/my_stock/media/theme/uxicons/xhdpi /my_stock/media/theme/uxicons/xxhdpi /my_stock/media/theme/uxicons/xxxhdpi"
fi
status=0
for target in $TARGETS; do
  if [ ! -d "$target" ]; then
    echo "ColorOSIconsPatch: missing target $target" >&2
    status=1
    continue
  fi
  # Avoid stacking our own binds when a hook is invoked again.
  if [ "$SOURCE" -ef "$target" ]; then continue; fi
  mount --bind "$SOURCE" "$target" || status=1
done
exit "$status"
