# 修复小米桌面方向键连发（方案 A1 动态控制按键过滤）

- 日期：2026-12-23
- 状态：已完成实现与单测，待 CI 构建及实机装包验收

## 根因与方案

- 实机诊断确认：HyperOS TV 4 / Android 14 在无障碍服务开启 `FLAG_REQUEST_FILTER_KEY_EVENTS` 时，方向键 `ACTION_UP` 在系统输入管线存在 332~492ms 固有延迟（`onKeyEvent()` 本身仅 0~1ms），导致小米桌面（`com.mitv.tvhome`）内短按方向键触发 `repeatCount=1~4` 连发。
- 采用方案 A1：进入放行态小米桌面（`allow_stock_home=true` 且当前有效前台为 `com.mitv.tvhome`）或关闭「主页键守护」（`guardEnabled=false`）时动态关闭 `FLAG_REQUEST_FILTER_KEY_EVENTS`，其余场景（归藏与其他第三方应用）照常启用全局按键过滤守护。

## 变更内容

- `HomeGuardPolicy` 新增 `isStockHomePackage`、`isTransientWindow`、`shouldTrackForegroundWindow`、`resolveForegroundPackage` 与 `shouldFilterKeyEvents` 纯静态判定逻辑：
  - `guardEnabled == false` 直接返回 `false`；
  - `allow_stock_home=true` 且处于 `com.mitv.tvhome`（含内部页面）返回 `false`；
  - `allow_stock_home=false` 进入 `com.mitv.tvhome` 时保持 `true` 以正常触发 `launchHome()`；
  - 忽略 `null`/空包名、SystemUI（`com.android.systemui`、`com.xiaomi.mitv.systemui` 等）、输入法（`inputmethod`/IME）与 Toast/Dialog/Popup 等瞬态浮层，防止在小米桌面内调音量、弹输入法或系统弹窗时反复开关 `FLAG_REQUEST_FILTER_KEY_EVENTS` 抖动。
- `HomeGuardService` 新增幂等 `syncKeyEventFiltering()`：仅在目标状态与当前 `info.flags` 不一致时调用 `setServiceInfo(info)`，并在 `onServiceConnected()`、`onAccessibilityEvent()` 以及 `SharedPreferences.OnSharedPreferenceChangeListener`（强引用成员变量，在 `onUnbind()`/`onDestroy()` 注销，监听 `KEY_ENABLED` 与 `KEY_ALLOW_STOCK_HOME`）触发同步；同时在 `onKeyEvent()` 入口对非 `KEYCODE_HOME` / `KEYCODE_BACK` 按键快速放行。
- `HomeGuardPolicyTest` 补齐关闭守护、放行小米桌面（含内部页面与瞬态浮层防抖）、未放行小米桌面、切换普通应用/返回归藏以及服务重连未知前台边界等 6 组单元测试。

## 待实机核验项

- 实机安装 CI 构建包后，在小米桌面（`com.mitv.tvhome`）短按方向键验证无连发/拖影。
- 实机验证在小米桌面内调音量/弹输入法不误恢复拦截，切换第三方应用或返回归藏后 Home 键守护正常恢复。
