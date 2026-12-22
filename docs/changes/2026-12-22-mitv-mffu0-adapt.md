# 适配小米电视 MiTV-MFFU0、默认 7 项入口与主页键守护

- 日期：2026-12-22
- 状态：7 项入口与信号源弹窗已实机点测；开机自动进入与主页键守护待实机核验

## 变更内容

- `XiaomiControls` 新增 `MiTV-MFFU0` 机型识别并保留 `MiTV-MTSU0` 兼容；`BootStart` 同步解锁 `MiTV-MFFU0`（默认仍关闭，提示 `boot_auto_play=1` 优先级风险）。
- `HomeItems` 默认首页入口调整为 7 项（`PlayStation 5` / `视界` / `B站` / `抖音` / `宽带电视` / `小米桌面` / `Clash`），同步更新 `HomeIcons` 图标映射。
- `FrameHomeActivity` 为缺少 `LAUNCHER` / `LEANBACK_LAUNCHER` category 的应用（如 `com.gitv.dvb.live/.activity.PlayActivity`）增加显式 `ComponentName` 安全回退启动（校验 `enabled`、`exported` 与权限），并在 `AndroidManifest.xml` `<queries>` 中声明相关包名。
- 新增默认关闭、零联网的「主页键守护」（`HomeGuardPolicy`、`HomeGuardService`、`res/xml/home_guard_service.xml`），仅拦截 `com.mitv.tvhome` 主界面（`MainActivity` / `MainActivityUserMode`）并启用最小 `KEYCODE_HOME` 按键监听（其余按键一律透传），支持点击「小米桌面」临时放行与 800ms 防抖冷却；任意位置按 Home 键均清除放行并拉回归藏桌面。
- 在 `HomeSettings`「电视与启动」与 `BootStart.settings` 增加「主页键守护」入口，并在 `FrameHomeActivity.dump` 输出状态。
- 补充 `XiaomiControlsTest`、`HomeItemsTest` 与 `HomeGuardPolicyTest` 单元测试，更新 `docs/COMPATIBILITY.md`。

## 待实机核验项

- `MiTV-MFFU0` 完整重启后 `start_3rd_app` 与 `boot_auto_play=1` 的实际表现。
- 开启「主页键守护」及系统无障碍服务后按 Home 键回归藏电视、点「小米桌面」临时放行与重新布防表现。
