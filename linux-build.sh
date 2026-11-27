#!/bin/sh
# يعمل داخل حاوية Alpine لمعالج ARM 32 بت (armv7)
# يبني: QEMU + نواة لينكس + نظام ملفات Alpine
set -eux

OUT=/work/out
ROOT="$OUT/rootfs"
rm -rf "$OUT"
mkdir -p "$OUT/qemu/lib" "$ROOT"

apk add --no-cache qemu-system-arm linux-lts mkinitfs kmod

# ---------- 1) QEMU ومكتباته ----------
cp /usr/bin/qemu-system-arm "$OUT/qemu/"
ldd /usr/bin/qemu-system-arm | awk '/=>/ {print $3}' | sort -u | while read -r f; do
  [ -f "$f" ] && cp -L "$f" "$OUT/qemu/lib/"
done
cp -r /usr/share/qemu "$OUT/qemu/share"
ls -la "$OUT/qemu/lib" | head -n 80

# ---------- 2) نواة لينكس ----------
KVER=$(ls /lib/modules | head -n 1)
echo "Kernel version: $KVER"
mkinitfs -F "base ext4 virtio" -o /tmp/initramfs "$KVER"
cp /boot/vmlinuz-lts "$OUT/vmlinuz"
cp /tmp/initramfs "$OUT/initramfs"

# ---------- 3) نظام ملفات Alpine ----------
mkdir -p "$ROOT/etc/apk"
cp -a /etc/apk/keys "$ROOT/etc/apk/keys"
cat > "$ROOT/etc/apk/repositories" <<EOF
https://dl-cdn.alpinelinux.org/alpine/v3.20/main
https://dl-cdn.alpinelinux.org/alpine/v3.20/community
EOF

apk --root "$ROOT" --initdb --update-cache add \
  alpine-baselayout busybox apk-tools alpine-keys musl ca-certificates-bundle kmod

mkdir -p "$ROOT/proc" "$ROOT/sys" "$ROOT/dev" "$ROOT/tmp" "$ROOT/run" "$ROOT/root" "$ROOT/mnt/shared"
mkdir -p "$ROOT/lib/modules"
cp -a "/lib/modules/$KVER" "$ROOT/lib/modules/"
depmod -b "$ROOT" "$KVER"

cat > "$ROOT/etc/inittab" <<'EOF'
::sysinit:/etc/nanoos-init.sh
ttyAMA0::respawn:-/bin/sh
::ctrlaltdel:/sbin/poweroff
::shutdown:/bin/umount -a -r
EOF

cat > "$ROOT/etc/nanoos-init.sh" <<'EOF'
#!/bin/sh
mount -t proc proc /proc
mount -t sysfs sys /sys
mount -t devtmpfs dev /dev 2>/dev/null
mkdir -p /dev/pts
mount -t devpts devpts /dev/pts 2>/dev/null
mount -t tmpfs tmp /tmp
mount -t tmpfs run /run
mount -o remount,rw /
hostname nanoos
modprobe virtio_net 2>/dev/null
ip link set lo up
ip link set eth0 up
ip addr add 10.0.2.15/24 dev eth0
ip route add default via 10.0.2.2
echo "nameserver 10.0.2.3" > /etc/resolv.conf
echo "NANOOS_BOOT_OK"
EOF
chmod +x "$ROOT/etc/nanoos-init.sh"

echo "nanoos" > "$ROOT/etc/hostname"
cat > "$ROOT/etc/motd" <<'EOF'

  NanoOS Linux (Alpine) - مرحباً
  لتثبيت برنامج:  apk add <الاسم>

EOF

echo "Done. Rootfs size:"
du -sh "$ROOT"
