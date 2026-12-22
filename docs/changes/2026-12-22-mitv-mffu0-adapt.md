# 适配小米电视 MiTV-MFFU0 与默认 7 项首页入口

- 日期：2026-12-22
- 状态：已编译待实机核验

## 变更内容

- `XiaomiControls` 新增 `MiTV-MFFU0` 机型识别并保留 `MiTV-MTSU0` 兼容；`BootStart` 独立使用 `bootStartSupported()`，保持实验性开机自动进入仅限 `MiTV-MTSU0`。
- `HomeItems` 默认首页入口调整为 7 项（`PlayStation 5` / `视界` / `B站` / `抖音` / `宽带电视` / `小米桌面` / `Clash`），同步更新 `HomeIcons` 图标映射。
- `FrameHomeActivity` 为缺少 `LAUNCHER` / `LEANBACK_LAUNCHER` category 的应用（如 `com.gitv.dvb.live/.activity.PlayActivity`）增加显式 `ComponentName` 安全回退启动（校验 `enabled`、`exported` 与权限），并在 `AndroidManifest.xml` `<queries>` 中声明相关包名。
- 补充 `XiaomiControlsTest` 与 `HomeItemsTest` 单元测试，更新 `docs/COMPATIBILITY.md`。

## 待实机核验项

- `MiTV-MFFU0` 上 HDMI 2（`input=24`）实际切换效果。
- 宽带电视（`com.gitv.dvb.live/.activity.PlayActivity`）无 launcher 入口的显式启动。
- `SettingsBroadcastReceiver`（`INPUTSOURCE_POPUP`）信号源弹窗行为。
