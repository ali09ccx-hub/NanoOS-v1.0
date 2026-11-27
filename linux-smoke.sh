#!/bin/bash
# اختبار تشغيل: يقلع النظام على خادم GitHub ويجرّب تثبيت برنامج حقيقي
set -x
sudo apt-get update -qq
sudo apt-get install -y -qq qemu-system-arm

{
  sleep 60
  echo 'uname -a'
  sleep 2
  echo 'cat /etc/alpine-release'
  sleep 2
  echo 'apk update && apk add nano && nano --version | head -n1 && echo "APK_$((1+1))_OK"'
  sleep 90
  echo 'poweroff'
  sleep 5
} | timeout 360 qemu-system-arm -M virt -cpu cortex-a15 -m 512 -nographic \
  -kernel out/vmlinuz -initrd out/initramfs \
  -append "console=ttyAMA0 root=/dev/vda rootfstype=ext4 rw" \
  -drive file=out/rootfs.img,format=raw,if=none,id=hd0 -device virtio-blk-device,drive=hd0 \
  -netdev user,id=n0 -device virtio-net-device,netdev=n0 | tee out/boot.log

echo "================ نتيجة الاختبار ================"
grep -q "NANOOS_BOOT_OK" out/boot.log && echo "النظام أقلع بنجاح" || echo "فشل الإقلاع"
grep -q "APK_2_OK" out/boot.log && echo "تثبيت البرامج يعمل" || echo "فشل تثبيت البرنامج"
grep -q "NANOOS_BOOT_OK" out/boot.log && grep -q "APK_2_OK" out/boot.log
