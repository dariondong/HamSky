# HamSky

[![Android CI](https://github.com/dariondong/HamSky/actions/workflows/android.yml/badge.svg)](https://github.com/dariondong/HamSky/actions/workflows/android.yml)
[![GitHub release](https://img.shields.io/github/v/release/dariondong/HamSky)](https://github.com/dariondong/HamSky/releases/latest)
[![License](https://img.shields.io/github/license/dariondong/HamSky)](LICENSE)

业余无线电卫星活动 Android 客户端。原生 Kotlin + Jetpack Compose，本地计算过境，系统通知提醒，聚合 AMSAT / SatNOGS / CelesTrak 公开数据。

## 功能

- 业余卫星目录：约 100 颗 CelesTrak 业余卫星，支持名称、NORAD 编号、模式与频率搜索
- 过境预测：本地 SGP4/SDP4 推算未来 48 小时 AOS / TCA / LOS、最高仰角与持续时间
- 过境雷达：按今天 / 明天 / 后天、仅关注、仅活跃筛选，实时标记正在过境的卫星
- 系统通知：关注卫星在过境前 5/10/15/30 分钟及过境开始时推送；点击通知直接打开卫星详情
- 活动动态：AMSAT 卫星状态报告、呼号、网格与报告类型；SatNOGS 发射机频率与模式
- 卫星详情：实时天空图、方位/仰角/距离、下行多普勒修正、发射机列表、过境预报
- 台站位置：手动经纬度、Maidenhead 网格或前台 GPS 单次定位
- AI 研判（可选）：联网刷新公开数据后，调用用户配置的 OpenAI 兼容接口生成守听建议
- 深色模式，Android 8.0+，无广告、无统计 SDK

## 界面

| 星空 | 过境 | 动态 | 我的 |
|---|---|---|---|
| ![星空](docs/screenshots/home.png) | ![过境](docs/screenshots/passes.png) | ![动态](docs/screenshots/feed.png) | ![我的](docs/screenshots/me.png) |

参考 QQ 的蓝白配色、大圆角卡片、胶囊标签与底部四栏导航；所有图标为 Material Icons 或项目自绘，不使用腾讯素材。本项目与腾讯、AMSAT、SatNOGS、CelesTrak 均无隶属关系。

## 下载

从 [Releases](https://github.com/dariondong/HamSky/releases/latest) 下载 APK。需要 Android 8.0（API 26）或更高版本。

## 技术栈

- Kotlin 2.4 · Jetpack Compose · Material 3
- WorkManager · AlarmManager · NotificationCompat
- OkHttp · kotlinx.serialization · kotlinx.coroutines
- [OrbitCore](https://github.com/Parodison/orbit-core)（SGP4/SDP4）
- GitHub Actions 构建与发布

## 数据来源

| 数据 | 用途 |
|---|---|
| [CelesTrak GP](https://celestrak.org/NORAD/elements/gp.php?GROUP=amateur&FORMAT=json) | 业余卫星轨道根数（OMM） |
| [AMSAT Satellite Status API](https://www.amsat.org/status/api/v1/docs.php) | 卫星状态、听况报告与汇总 |
| [SatNOGS DB](https://db.satnogs.org/) | 活跃发射机频率与模式 |

轨道、听况和频率数据均缓存到本机；首次启动带离线快照。数据归属与许可见 [NOTICE.md](NOTICE.md)。

## 架构

```
app/src/main/java/dev/dariondong/hamsky/
  data/       API DTO、仓库、缓存、设置
  orbit/      SGP4/SDP4 过境计算
  notify/     通知、AlarmManager 调度、WorkManager
  ai/         OpenAI 兼容客户端
  ui/         Compose 主题、组件、页面、ViewModel
  util/       时间、网格、频率格式、权限与定位
```

流程：`Repository` 拉取并缓存公开数据 → `PassEngine` 计算过境 → `MainViewModel` 驱动 Compose 界面，`PassAlarmScheduler` 注册系统提醒。后台每 6 小时刷新一次并重建滚动过境提醒。

## 构建

### GitHub Actions

推送到 `main`、PR 或手动运行会执行测试并产出 APK；推送 `v*` 标签会创建 GitHub Release。

工作流：[.github/workflows/android.yml](.github/workflows/android.yml)。可选的手动模拟器冒烟测试：[.github/workflows/emulator-smoke.yml](.github/workflows/emulator-smoke.yml)（安装 APK、启动、切换页面并截图）。

发布签名通过仓库 Secrets 提供：

| Secret | 说明 |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | release keystore 的 Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 密码 |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key 密码 |

未配置 Secrets 时回退为 debug 签名（适合 fork / PR 验证）。

### 本地

需要 JDK 17、Android SDK 36、Gradle 8.14.6：

```bash
gradle --no-daemon :app:testDebugUnitTest :app:assembleRelease
```

APK 输出：`app/build/outputs/apk/release/app-release.apk`。

## 权限

- 网络：获取卫星与活动数据
- 定位（可选）：仅在点击 GPS 定位时前台读取一次
- 通知：Android 13+ 需要 `POST_NOTIFICATIONS`
- 精确闹钟：`SCHEDULE_EXACT_ALARM`，未授权时提醒可能延后
- 开机广播：重启后恢复提醒日程

## 隐私

位置、呼号、关注列表和 AI Key 都只保存在本机；不开启系统备份；AI 请求直接发送到用户配置的服务商。

## 已知限制

- 过境为 SGP4 规划值，实际通联以卫星信标和现场条件为准
- 活动状态来自志愿者报告，不代表卫星此刻一定可通联
- Android 省电策略、厂商后台清理或用户强制停止应用可能影响通知
- AI 分析基于应用已抓取的公开数据，输出可能有误

## 许可

代码采用 [MIT](LICENSE)。第三方依赖与数据遵循各自许可，详情见 [NOTICE.md](NOTICE.md)。
