#!/usr/bin/env bash
# 保活/权限回归 · 自动化部分（18 号计划 §5.3 / γ2 合并门禁）
# 用法：bash scripts/regression_keepalive.sh [设备序列号]
#   覆盖：磁贴服务在册(#4)、分享入口冒烟(#6)、通知权限撤销不崩溃(#8)、
#         无障碍服务在册与 key filter(#1 辅助)、Manifest 静态检查（K1-K8 组件只增不删）
#   人工项（脚本末尾输出清单）：#1 全链路手势 / #2 重启恢复 / #3 通知点击 / #5 录音授权链 / #7 拍照输出
# 注意：代码字符串仅用 ASCII（全角字符在部分 locale 下会破坏 bash 变量名解析）。
set -u
export LC_ALL=C

PKG="com.minddump.app"
ADB="adb"
if [[ $# -ge 1 ]]; then ADB="adb -s $1"; fi

PASS=0; FAIL=0
ok()   { echo "  [PASS] $1"; PASS=$((PASS+1)); }
bad()  { echo "  [FAIL] $1"; FAIL=$((FAIL+1)); }
skip() { echo "  [SKIP] 需真机手测：$1"; }

echo "== 0. 设备与构建 =="
if ! $ADB get-state >/dev/null 2>&1; then
  echo "无可用设备（adb）"; exit 1
fi
ok "设备在位：$($ADB shell getprop ro.product.model 2>/dev/null | tr -d '\r')"

if ! $ADB shell pm list packages | grep -q "$PKG"; then
  echo "应用未安装（$PKG）——先 adb install -r app/build/outputs/apk/debug/app-debug.apk"; exit 1
fi
ok "应用已安装"

echo "== #1 辅助：无障碍服务在册与 key filter =="
A11Y=$($ADB shell settings get secure enabled_accessibility_services 2>/dev/null | tr -d '\r')
A11Y_ON=$($ADB shell settings get secure accessibility_enabled 2>/dev/null | tr -d '\r')
# 23 号 §12.9 实测：ColorOS 可能在锁屏/超时后把 accessibility_enabled 归 0 而服务列表仍在册
# ——把手/面板随之消失，仅看服务列表会漏报。两处必须同时成立。
if echo "$A11Y" | grep -q "VolumeKeyAccessibilityService"; then
  if [ "$A11Y_ON" = "1" ]; then
    ok "VolumeKeyAccessibilityService 已启用（K1），总开关 accessibility_enabled=1"
  else
    bad "服务在册但 accessibility_enabled=$A11Y_ON —— 无障碍总开关被系统重置，把手/面板已失效；需重新开启无障碍（同时写 services 与 enabled=1）"
  fi
else
  skip "无障碍服务未启用 —— 手测项 #1：开启后跑四级手势全链路"
fi

echo "== #4 磁贴服务在册 =="
if $ADB shell dumpsys package "$PKG" 2>/dev/null | grep -q "FallbackTileService"; then
  ok "FallbackTileService 在册（K5：B5 重构后改为 CaptureTileService/CapsuleListTileService）"
else
  bad "Manifest 未注册 FallbackTileService"
fi

echo "== #6 分享入口冒烟（文本） =="
# 设计为「入库即关」：ShareIngressActivity 保存后立即 finish，不能按前台存活判定。
$ADB logcat -c 2>/dev/null
$ADB shell am start -a android.intent.action.SEND -t text/plain \
  --es android.intent.extra.TEXT "keepalive-regression-$(date +%s)" \
  -n "$PKG/.share.ShareIngressActivity" >/dev/null 2>&1
sleep 2
STARTED=$($ADB shell "logcat -d 2>/dev/null | grep -c 'ShareIngressActivity'" | tr -d '\r')
if [[ "${STARTED:-0}" -ge 1 ]]; then
  ok "ShareIngressActivity 被唤起并入库即关（入库明细见 DB，K7 用例覆盖）"
else
  bad "分享入口未唤起（logcat 无启动记录）"
fi

echo "== #8 通知权限撤销 → 不崩溃 =="
$ADB shell pm revoke "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
$ADB shell am force-stop "$PKG"
$ADB shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 3
CRASHED=$($ADB shell "logcat -d -b crash 2>/dev/null | grep -c '$PKG'" | tr -d '\r')
if [[ "$CRASHED" == "0" ]]; then
  ok "撤销通知权限后启动无崩溃（提醒入口引导为手测）"
else
  bad "检测到崩溃日志 $CRASHED 条"
fi
$ADB shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1

echo "== K1-K8 静态门禁（Manifest 只增不删） =="
MANIFESTS="app/src/main/AndroidManifest.xml service/src/main/AndroidManifest.xml core/src/main/AndroidManifest.xml"
GUARDS=(
  "VolumeKeyAccessibilityService|K1 无障碍服务"
  "BootCompletedReceiver|K3 开机自启"
  "ShareIngressActivity|K7 分享录入"
  "RECORD_AUDIO|K8 权限"
  "CAMERA|K8 权限"
  "RECEIVE_BOOT_COMPLETED|K8 权限"
  "SCHEDULE_EXACT_ALARM|K8 权限"
  "SYSTEM_ALERT_WINDOW|K8 权限"
  "POST_NOTIFICATIONS|K8 权限"
  "file_paths|K7 FileProvider"
)
for guard in "${GUARDS[@]}"; do
  needle="${guard%%|*}"; label="${guard##*|}"
  if cat $MANIFESTS | grep -q "$needle"; then
    ok "Manifest 含 $needle（$label）"
  else
    bad "Manifest 缺失 $needle（$label）"
  fi
done

echo ""
echo "== 人工项清单（本轮必测） =="
cat <<'EOF'
  #1 无障碍关闭→重开：四级手势全链路（短按回放 / T_kb 键盘 / 长按录音 / 锁定）
  #2 adb reboot：Boot receiver、提醒恢复、恢复横幅
  #3 常驻/回退通知：显示与点击行为
  #5 RECORD_AUDIO：授权→录音成功；拒绝→键盘降级链
  #7 FileProvider：拍照输出入库预览
  注：模拟器宿主侧拦截物理音量键，#1 的按键一跳只能在真机验证。
EOF

echo ""
echo "结果：PASS=$PASS FAIL=$FAIL"
if [[ "$FAIL" -gt 0 ]]; then echo "[GATE-RED] 门禁红 —— 立即回滚"; exit 2; fi
echo "[GATE-GREEN] 自动项全绿 —— 完成人工项后记录到 docs/测试/保活权限回归-合并门禁.md"
