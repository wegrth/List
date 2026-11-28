# 清单 · Qingdan

> A **100% offline** Android to-do app built with Kotlin + Jetpack Compose + Room.
> 纯本地 Android 待办 App，无网络、无账号、无云同步，数据只存在你自己的手机里。

![platform](https://img.shields.io/badge/Android-8.0%2B_(API_26)-3DDC84)
![kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)
![compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4)
![license](https://img.shields.io/badge/License-MIT-blue)

---

## English

### What is it

**Qingdan (清单, "List")** is a fully local Android to-do app. Every task belongs to a *list* (group) and a *date*. It supports:

- **Lists & tasks** — create / rename / delete lists (1–20 chars, duplicate names need confirmation); add, edit, check and delete tasks for *today*.
- **Cross-day policy** — choose what happens to unfinished tasks when the date changes: *carry over to today* (default), *keep on the original date*, or *delete automatically*. The policy runs once, idempotently, on app start / entering a list / date change.
- **Calendar view** — a month grid with dots and per-day stats, plus a *done* filter.
- **Must-do star (必做星)** — a zoomable month table of every week's recurring must-do items (coloured chips for periodic / normal / done / must-do). Pinch to zoom 0.5×–3×, drag to pan, tap a cell to see that day's tasks.
- **Export as image** — render today's list / a whole list / a merged list into a 1080 px-wide long PNG and save it to the gallery under `Pictures/今日清单`.
- **Reminders** — task reminders are plain notifications; must-do / reminder alarms use the device-admin lock screen plus a best-effort background clear.
- **Settings** — WeChat-style grouped settings (account & security, features, privacy, about), dark/light follow the system.
- **Modules** — feature modules can be switched off in settings; only 「清单」and 「设置」are always on.

### Privacy

There is **no network permission and no analytics**. Nothing leaves the device. Uninstalling the app deletes all data. See [PRIVACY.md](docs/PRIVACY.md) if present, or the *Privacy* section in the app.

### Build from source

```bash
# Requirements: JDK 17+, Android SDK with compileSdk 37, Android Studio Koala+
git clone https://github.com/wegrth/qingdan.git
cd today-list

# Windows
set JAVA_HOME=D:\AndroidStudio\Studio\jbr
gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Release build (signing is read from `keystore.properties`, which is git-ignored):

```bash
gradlew.bat :app:assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
```

Tests:

```bash
gradlew.bat :app:testDebugUnitTest   # cross-day policy unit tests
gradlew.bat :app:lintDebug
```

### Tech stack

| Item | Value |
|---|---|
| Language / UI | Kotlin 2.2 · Jetpack Compose · Material 3 |
| Build | AGP 9.5 · Gradle 9.6 · JDK 17+ |
| SDK | minSdk 26 · targetSdk 35 · compileSdk 37 |
| Persistence | Room 2.8.5 (KSP) — no network layer at all |
| Icons | [Lucide](https://lucide.dev) via `com.composables:icons-lucide` (ISC) |

### Project layout

```
app/src/main/java/com/example/nbook/
├── data/         Room entities, DAOs, repositories, cross-day policy
├── export/       1080 px long-image renderer + MediaStore saver
├── reminder/     notification scheduler, foreground service, boot receiver
├── ui/           Compose screens, components, navigation, theme
└── MainActivity.kt
docs/             contracts, phase notes, pitfalls, UI design spec, screenshots
```

### Screenshots

Screenshots live on the [Releases](https://github.com/wegrth/qingdan/releases) page rather than in the repository (they are verification captures, not source assets).

### Contributing

Issues and pull requests are welcome. Please run `:app:testDebugUnitTest` and `:app:lintDebug` before opening a PR.

### License

Released under the **MIT License** — see [LICENSE](LICENSE).

---

## 中文

### 这是什么

**「清单」** 是一个纯本地 Android 待办 App。每条待办属于一个「清单」和一个「日期」，具备：

- **清单与待办**：新建 / 重命名 / 删除清单（1–20 字，重名二次确认）；当天待办可新增、编辑、勾选完成、删除；左滑只露出「删除」按钮，点击才真正删除。
- **跨天策略**：设置里三选一——顺延到今天（默认）/ 保留在原日期 / 自动删除。App 启动、进入清单、检测到日期变更三处走同一套幂等逻辑，避免重复顺延。
- **日历视图**：月历网格 + 圆点 + 每日统计，可切「今天 / 已完成」。
- **必做星**：可缩放的月历表格，展示每周固定的必做项（周期 / 普通 / 已完成 / 必做四种状态色标签）。双指缩放 0.5×–3×、单指拖动、点格子查看当天任务、长按橙色标签编辑。
- **导出图片**：今日 / 整个清单 / 合并清单三种模式，渲染为 1080px 宽长图并保存到相册 `Pictures/今日清单`。
- **提醒**：普通任务只发通知；必做星 / 提醒事项走设备管理员锁屏 + 尽力清理后台。
- **设置**：微信风格分组设置（账号与安全、功能、隐私、关于），深浅色跟随系统。
- **模块**：功能模块可在设置里开关，只有「清单」「设置」不可关闭。

### 隐私

**没有网络权限，没有统计 SDK**，数据不出设备，卸载即清空。

### 从源码构建

```bash
# 需要：JDK 17+、compileSdk 37 的 Android SDK
set JAVA_HOME=D:\AndroidStudio\Studio\jbr   # Windows
gradlew.bat :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。
正式签名包：`gradlew.bat :app:assembleRelease`（签名信息从被 git 忽略的 `keystore.properties` 读取）。

### 技术栈

Kotlin 2.2 · Jetpack Compose · Material 3 · Room 2.8.5（KSP）· AGP 9.5 / Gradle 9.6 · minSdk 26 / targetSdk 35 / compileSdk 37 · Lucide 图标。

### 目录结构

`data/`（Room 实体、DAO、仓库、跨天策略）、`export/`（长图渲染 + 相册保存）、`reminder/`（通知调度、前台服务、开机广播）、`ui/`（Compose 页面、组件、导航、主题）、`docs/`（接口契约、阶段性文档、踩坑沉淀、UI 规范）。

### 截图

截图放在 [Releases](https://github.com/wegrth/qingdan/releases) 页面，不放进仓库（它们是验证截图，不是源码资产）。

### 许可

采用 **MIT License**，见 [LICENSE](LICENSE)。

---

## 文档 / Docs

- [接口契约](docs/接口契约.md) — 数据层 / 导出层 / UI 层唯一接口基准
- [阶段性文档](docs/阶段性文档.md) — 当前进度与已确认决策
- [沉淀文档](docs/沉淀文档.md) — 环境与踩坑记录
- [UI 设计与排版规范](docs/UI设计与排版规范.md) — 间距、字号、颜色、组件规范
