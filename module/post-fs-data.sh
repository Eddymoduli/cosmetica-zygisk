#!/system/bin/sh
# Rende hook.dex leggibile ai processi delle app (uid system) anche quando il
# modulo non viene montato in /system (es. root userspace senza magic mount).
# Il modulo carica hook.dex da /system/etc/cosmetica/hook.dex oppure, come
# fallback, da /data/system/cosmetica/hook.dex.
MODDIR=${0%/*}
SRC="$MODDIR/system/etc/cosmetica/hook.dex"
DST=/data/system/cosmetica/hook.dex
if [ -f "$SRC" ]; then
  mkdir -p /data/system/cosmetica
  chcon u:object_r:system_data_file:s0 /data/system/cosmetica 2>/dev/null
  cp -f "$SRC" "$DST.tmp" && mv -f "$DST.tmp" "$DST"
  chown 0:0 "$DST"
  chmod 644 "$DST"
  chcon u:object_r:system_data_file:s0 "$DST" 2>/dev/null
fi
