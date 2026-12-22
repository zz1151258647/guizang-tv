# 适配小米电视 MiTV-MFFU0、默认 7 项入口与主页键守护

- 日期：2026-12-22
- 状态：7 项入口与信号源弹窗已实机点测；开机自动进入与主页键守护待实机核验

## 变更内容

- `XiaomiControls` 新增 `MiTV-MFFU0` 机型识别并保留 `MiTV-MTSU0` 兼容；`BootStart` 同步解锁 `MiTV-MFFU0`（默认仍关闭，提示 `boot_auto_play=1` 优先级风险）。
- `HomeItems` 默认首页入口调整为 7 项（`PlayStation 5` / `视界` / `B站` / `抖音` / `宽带电视` / `小米桌面` / `Clash`），同步更新 `HomeIcons` 图标映射。
- `FrameHomeActivity` 为缺少 `LAUNCHER` / `LEANBACK_LAUNCHER` category 的应用（如 `com.gitv.dvb.live/.activity.PlayActivity`）增加显式 `ComponentName` 安全回退启动（校验 `enabled`、`exported` 与权限），并在 `AndroidManifest.xml` `<queries>` 中声明相关包名。
- `FrameHomeActivity` 根界面拦截返回键（不退出到小米桌面、不 `finish()`），并重做「全部应用」为 5 列毛玻璃大图标全屏网格（`AppLibrary`，复用 `WallpaperMaterial` 高斯模糊背景、移除底部常驻提示栏以实现瀑布流底边延伸感，支持「浏览 / 编辑 / 移动」三态交互：长按 OK 直接拿起移动、菜单键切换编辑态、长按 OK 或菜单键弹出隐藏/恢复/卸载菜单，规则抽离至 `AppLibraryPolicy` 并持久化）。
- `HomeSettings` 同步移除底部常驻提示栏，将释放的垂直空间还给设置列表。
- `AppLibrary` 异步回调热修：为 `ensureVisible`、长按 OK 计时器与壁纸加载增加世代校验（`renderGeneration`）、`isAttachedToWindow()` 与 `isDescendantOf` 校验，并在重建网格、关闭弹窗及视图解绑时取消过期回调与卡片动画，防止拖动排序时旧卡片触发 `offsetDescendantRectToMyCoords` 闪退。
- `AppLibrary` 编辑与移动体验完善（v5.2）：将 OK 长按吞键状态机（`AppLibraryPolicy.OkKeyState`）上移至 `dialog.dispatchKeyEvent`，彻底修复长按拿起松手即放下及编辑态长按弹菜单误触；为编辑态卡片增加半透明白色虚线边框与轻柔摇晃动画（`rotation` ±1.2°），为移动态拿起卡片增加四边边界感知白色矢量方向小箭头（`DragArrowsView`）。
- 按 Home 一键回到归藏首页根界面与免 Root 一键配置/自愈（v5.3）：`HomeGuardService` 拉起 `FrameHomeActivity` 时附带 `EXTRA_RETURN_TO_ROOT`，`onNewIntent` 一次性关闭设置、全部应用与 Codex 浮层并归位焦点；点击「其他信号源」后按 Home 先以 `GLOBAL_ACTION_BACK` 收起系统弹窗再回首页。声明 `WRITE_SECURE_SETTINGS` / `WRITE_SETTINGS`（`tools:ignore="ProtectedPermissions"`），新增 `SystemSetupHelper` 支持「电视与启动 → 一键开启 / 恢复推荐配置」与「自动检测并修复」独立开关（默认开启）、保留小爱同学合并写入无障碍服务，并在 `onResume()` 按开关对已开启项做温和自愈。
- `HomeGuardPolicy` / `HomeGuardService` 新增活动窗口跟踪（过滤 Toast/Popup/ProgressBar 等非 Activity 窗口）、`HomeKeyTracker` 短按/连按/长按状态机（短按及快速双按均消费并回归藏桌面，长按触发 `GLOBAL_ACTION_RECENTS` 打开任务管理器后抬起不回跳）以及 `shouldRedirectOnKey`（放行态在小米桌面根页按返回键回归藏，其余子页与按键原样透传）；`home_guard_service.xml` 调整 `notificationTimeout="0"`。
- 在 `HomeSettings`「电视与启动」与 `BootStart.settings` 增加「主页键守护」入口，并在 `FrameHomeActivity.dump` 输出状态。
- 补充 `XiaomiControlsTest`、`HomeItemsTest` 与 `HomeGuardPolicyTest` 单元测试，更新 `docs/COMPATIBILITY.md`。

## 待实机核验项

- `MiTV-MFFU0` 完整重启后 `start_3rd_app` 与 `boot_auto_play=1` 的实际表现。
- 开启「主页键守护」及系统无障碍服务后按 Home 键回归藏电视、点「小米桌面」临时放行与重新布防表现。
