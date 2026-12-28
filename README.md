# HamSky

[![Android CI](https://github.com/dariondong/HamSky/actions/workflows/android.yml/badge.svg)](https://github.com/dariondong/HamSky/actions/workflows/android.yml)
[![GitHub release](https://img.shields.io/github/v/release/dariondong/HamSky)](https://github.com/dariondong/HamSky/releases/latest)
[![License](https://img.shields.io/github/license/dariondong/HamSky)](LICENSE)

业余无线电卫星活动 Android 客户端。原生 Kotlin + Jetpack Compose，本地计算过境，系统通知提醒，聚合 AMSAT / AMSAT GP / SatNOGS / CelesTrak 公开数据。

## 功能

- 卫星库：接入 CelesTrak 全球活跃卫星目录（约 1.7 万颗）并合并 AMSAT GP，包含 ISS、NOAA/Meteor、SSTV 等，不止业余组；支持按名称、频率、NORAD 与 SSTV 筛选
- 首次启动（OOBE）：隐私说明、可选呼号、可选 Maidenhead 网格；代码不预置任何个人呼号、坐标或头像；未设置位置时不计算过境
- 开屏动画：原生 Compose/Canvas 复刻“点火发射 → 等离子尾焰 → 熄火入轨 → 原始 Logo 定格”，不加载 WebView
- 首页只显示关注的卫星；当前过境卡只显示一颗低轨关注卫星，“接下来”也只列关注卫星的低轨过境；未关注卫星不会进入过境列表
- 卫星库支持按 SSTV 筛选，并在卫星卡片显示 SSTV / 近期听到标签
- 过境预测：过境列表、后台任务和通知只为已在卫星库关注的卫星计算未来 48 小时 AOS / TCA / LOS、最高仰角与持续时间；打开卫星详情时只为当前这一颗临时计算，不进入过境列表，也不会对全球卫星库全量计算
- 过境：只列出从卫星库关注的卫星；低轨部分顶部“正在过境”列出所有正在过境的已关注低轨卫星并显示数量，之后按今天/明天/后天分组；关注的高轨卫星单独放在过境页顶部“高轨卫星”分类（每颗显示最近一场），不当成普通低轨过境；详情页仍展示全部高轨过境；页头与空状态提供“添加卫星”入口，直接打开卫星库关注
- 实时通知：过境前 5/10/15/30 分钟、过境开始时推送；可在「我的 → 实时提醒」开关“实时通知”，关注的低轨卫星正在过境时显示一条 Android 实时活动/常驻进度通知（秒级倒计时、进度条、仰角、频率，Android 16 支持 Live Updates），并提供 90 秒预览；高轨关注卫星也会收到提前/开始提醒，但不显示 11 小时级的常驻实时活动；关注的卫星出现新听况时提醒；支持发送测试通知
- 卫星地图：离线世界地图、星下点轨迹、覆盖足迹、Maidenhead 网格、我的网格与收听报告网格；轨道按 CelesTrak、AMSAT、SatNOGS TLE、可选 Space-Track、自定义 TLE URL 的最新历元合并，类似 Look4Sat 的多源取新；修复 IO-86/LAPAN-A2 这类 CelesTrak 缺轨卫星使用过期 AMSAT 轨道造成的当前位置偏差
- 卫星详情：顶部右侧卫星可视化——业余/未知卫星显示原生旋转 3D 模型，星链/北斗/GPS/伽利略/格洛纳斯/准天顶/气象显示字体标识；实时天空图、方位/仰角/距离、下行多普勒、发射机列表、过境预报、公开听况，以及提交 AMSAT 收听报告；详情页点“加入日程”弹出具体过境列表供选择，避免每张卡都塞按钮；详情页过境时间和倒计时显示到秒
- RSS 订阅：只保留 AMSAT、AMSAT-UK 的卫星资讯，移除 ARRL 综合新闻；可逐条调用已配置的 AI 翻译标题和摘要
- 推荐跟踪：只列出有近期听况、已关注或 AI 标记的低轨卫星（排除地球静止/高轨），显示频率、跟踪按钮和 AI 标记；未关注的卫星不再为了推荐而计算过境
- 桌面时钟模式（3D 地球贴图来自 NASA Blue Marble）：从「我的 → 数据与刷新 → 桌面时钟模式」打开横屏大字时钟、呼号、实时 NASA 贴图 3D 地球；可拖动地球，过境时自动跟随卫星，没有过境时缓慢旋转全览并显示下一颗 3D 卫星轨道；右下角用两行文字显示当前跟踪卫星或等待中的下一场过境；不再用遮住地球的大卡片。
- 卫星活动：动态页的“卫星活动”是独立 AI 联网任务，只检索仍在进行或未来的 SSTV/ARISS/发射/通联活动；AI 通过 `search_satellites` 查本机卫星库、再通过 `create_activity` 工具向 app 创建活动（不是只返回文字 JSON）；AI 还可用 `create_activity(action=remove)` 删除过期、重复或被新消息取代的旧动态，随后写入合并后的新卡；卡片含标题、说明、本地时间、关联卫星、来源；展示获取进度和已用时，按开始时间排序并过滤过期；每次联网先对比已有活动，只合并/补全新增和变化，不再被不完整结果覆盖；卫星按 NORAD 编号关联，可直接跳到详情；完成后在活动页显示 AI 本次操作日志和最终返回，设置页“AI 操作日志”也可查看最近一次过程；模型/服务端不支持函数工具时自动以 JSON 回退，仍会合并创建活动，并支持顶层 remove 数组删除旧卡
- SSTV 统一标记：卫星卡片、首页当前/下一场、过境页/详情页的过境卡片、详情页头、过境提醒和实时活动通知都按发射机数据标 SSTV
- AI 活动标记：首页当前卡、卫星库/首页卫星行、过境卡、详情页头和推荐跟踪面板统一显示 AI 标记；只标独立 AI 活动实际关联的卫星，不再因为简报提到全部关注卫星而全页标 AI
- AI 研判：使用模型服务自带的联网搜索（DeepSeek 的 `deepseek_web_search`，模型 `deepseek-flash`；通义千问的 `enable_search`）核对业余卫星、SSTV/ARISS、气象卫星和空间站活动；不收录与卫星无关的通用新闻，来源可在摘要中展开查看；服务商不支持联网字段时会自动回退到普通对话，必要时再退回 `deepseek-chat`
- 个性化：点按头像更换/恢复默认（低调菜单）；手动经纬度、Maidenhead 网格或前台 GPS 单次定位；关于/隐私/数据来源/许可拆成独立页面
- 性能与排版：过境只计算关注卫星；AI 活动页用一次构建的卫星名/NORAD 索引，不再每张新卡片都扫描 1.7 万卫星库；空闲时不再每秒重组活动页；过境时间强制单行，不把 23:00 挤成两行；OOBE 压缩并避开状态栏
- QQ 9 浅色界面：灰白底、纯色平涂（无渐变）、白卡片；去掉多余的彩色装饰图标；页面/标签/卡片/进度动画；深色模式；Android 8.0+；无广告、无统计 SDK

参考 QQ 9 浅色界面的灰白底、白卡片与底部四栏导航；界面只保留必要的功能性图标。本项目与腾讯、AMSAT、SatNOGS、CelesTrak 均无隶属关系。项目不包含用户个人截图；旧截图已从当前分支移除。

## 下载

从 [Releases](https://github.com/dariondong/HamSky/releases/latest) 下载 APK。需要 Android 8.0（API 26）或更高版本。

## 技术栈

- Kotlin 2.4 · Jetpack Compose · Material 3
- WorkManager · AlarmManager · NotificationCompat
- OkHttp · kotlinx.serialization · kotlinx.coroutines
- [OrbitCore](https://github.com/Parodison/orbit-core)（SGP4/SDP4）
- 原生 Canvas 地图（离线 Natural Earth 轮廓，无地图 SDK / API Key）
- GitHub Actions 构建与发布

## 数据来源

| 数据 | 用途 |
|---|---|
| [CelesTrak GP](https://celestrak.org/NORAD/elements/gp.php?GROUP=active&FORMAT=json) | 全球活跃卫星、业余、气象、空间站、立方星轨道根数（OMM） |
| [AMSAT GP](https://orbdata.amsat.org/gpdata/AMSAT-GeneralPerturbations.json) | AMSAT 官方轨道根数，补全卫星库 |
| [AMSAT Satellite Status API](https://www.amsat.org/status/api/v1/docs.php) | 卫星状态、听况报告与汇总；公开提交收听报告 |
| [SatNOGS DB](https://db.satnogs.org/) | 活跃发射机频率与模式；CelesTrak/AMSAT 缺轨或过期时补充更新的 TLE |
| [Space-Track](https://www.space-track.org/) | 可选账号；补充 AMSAT 无线电卫星的更新 GP/TLE，按最新历元合并 |
| 自定义 TLE URL | 设置页填写 HTTPS 地址；支持 TLE 文本/OMM/SatNOGS TLE JSON，参与最新历元比较，同历元优先 |
| [Natural Earth](https://www.naturalearthdata.com/) | 离线世界陆地轮廓（1:110m） |
| [AMSAT](https://www.amsat.org/feed/) / [AMSAT-UK](https://amsat-uk.org/feed/) | 卫星 RSS 资讯订阅 |

轨道、听况、频率与 RSS 数据均缓存到本机；卫星轨道与发射机带内置离线快照。数据归属与许可见 [NOTICE.md](NOTICE.md)。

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

流程：`Repository` 拉取并缓存公开数据 → `PassEngine` 计算过境 → `MainViewModel` 驱动 Compose 界面，`PassAlarmScheduler` 注册系统提醒。后台约每 6 小时刷新一次并重建滚动过境提醒，约每 15 分钟检查关注卫星的新听况；RSS 在进入订阅页时更新并缓存，AI 译文也保存在本机。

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
- 实时活动：Android 16 使用 `POST_PROMOTED_NOTIFICATIONS` 请求状态栏/锁屏展示
- 精确闹钟：`SCHEDULE_EXACT_ALARM`，未授权时提醒可能延后
- 开机广播：重启后恢复提醒日程

## 隐私

位置、呼号、关注列表、头像、RSS 缓存和 AI 译文都只保存在本机；不开启系统备份。首次启动 OOBE 会先说明数据用途；代码不预置个人呼号、坐标或头像。位置未设置时不会计算过境。实时活动只在本机生成通知。AI 研判（含服务端联网搜索）只发送生成建议所需的过境/听况数据和公开资讯，不包含呼号或经纬度；AI 翻译发送 RSS 标题/摘要。只有你主动点提交收听报告时，呼号和网格才会发送给 AMSAT 公共状态 API；RSS 由手机直接访问发布源。

## 已知限制

- 过境为 SGP4 规划值，实际通联以卫星信标和现场条件为准
- 活动状态来自志愿者报告，不代表卫星此刻一定可通联
- 听况通知使用 WorkManager 约 15 分钟检查一次，并受系统省电策略影响；过境提醒使用精确闹钟
- Android 省电策略、厂商后台清理或用户强制停止应用可能影响通知
- 地图为离线矢量轮廓，不含街道级底图；RSS 内容、AI 联网结果与翻译由外部来源/AI 提供，可能有误
- AMSAT 收听报告是公开数据，提交需要呼号/网格并受 AMSAT 公共 API 频率限制；并非每颗卫星都在其状态目录中
- AI 联网搜索由服务商提供：DeepSeek 需 `deepseek-flash`，通义千问需支持 `enable_search`；其他兼容服务不保证支持

## 许可

代码采用 [MIT](LICENSE)。第三方依赖与数据遵循各自许可，详情见 [NOTICE.md](NOTICE.md)。


## 3D Earth texture credit

NASA Blue Marble Next Generation (December 2004) imagery, NASA Earth Observatory / Reto Stöckli, public domain. The bundled 2048×1024 JPEG is a mirror of `earth-day.jpg` used for the offline desk-clock globe. NASA does not endorse this app.


## Font credit

Barlow Condensed Bold is used for countdowns and the desk clock. Barlow Condensed is licensed under the SIL Open Font License 1.1.


Home/desk-clock pass cards use a small fade/slide transition at AOS/LOS, and list cards use Compose item animations. Muted pass state is per NORAD+AOS.


Pass cards now show a green recent-heard tag such as “12 分钟前听到” when the latest Heard/Crew Active report is within 24 hours.
