# FGO 终章柱子战素材统计

Android 11 及以上版本的非官方工具。打开 FGO「持有道具一览」，确认后自动翻页，统计 48 种目标素材，按库存缺口推荐优先刷取的副本。

[下载最新版 APK](https://github.com/sasakiyori/fgo-material-scanner/releases/latest) · [第三方许可](THIRD_PARTY_NOTICES.md) · [MIT 许可证](LICENSE)

## 界面预览

以下为深色模式真机截图，使用示例库存。点击排名卡片可展开该副本覆盖的全部缺口。

<p>
  <img src="docs/recommendations.png" width="45%" alt="刷取建议，首选狂本，下方列出综合排名前三的副本">
  <img src="docs/materials.png" width="45%" alt="素材详情，按职阶列出持有量、目标、缺口与进度">
</p>

## 开始使用

1. 从 Releases 安装 APK。无需电脑、无线调试或手动校准。
2. 打开应用，点击「开启无障碍」，在系统设置中启用「FGO终章柱子战素材统计」。若设备提供独立的截图开关，请同时开启。
3. 进入 FGO「持有道具一览」，点击悬浮按钮，再点「开始截取」。采集期间保持横屏和游戏前台，请勿滑动或切换应用。
4. 等待「截取完成」弹窗，回到应用查看报告。长列表可能需要两分钟以上。提示「截取未完成」时，请检查弹窗遮挡和系统授权后重试。
5. 在「设置」中调整全局目标（默认 300）和可刷副本。Extra 本默认关闭。无需重新截图即可更新建议。

## 结果怎么读

- 采集会先回顶并检查相邻页面是否重叠。读齐 48 种目标素材后立即结束。若有缺项，进入素材区后同屏识别到至少两种职阶银棋或金像也会结束。无法确认时继续扫描到底，再上滑一次确认。达到 240 屏上限仍未完成会提示失败。
- 每格按名称或图标独立识别，再读取同一格的数量。按素材 ID 合并重复读数，优先采用含数量单位的结果。不依赖个人仓库的素材顺序。
- 未检测到的素材暂按 0 计算，可能是未持有，也可能是漏识别。当前主要适配中文横屏双列道具列表。布局、分辨率和遮挡都可能影响识别，请复核关键数量。
- 首选建议优先考虑明显短板，副本排名综合考虑多种素材的缺口和 AP 消耗。两者可能不同。掉落权重默认相同，分数不代表实际掉率。

## 权限与隐私

无障碍服务用于识别游戏前台、显示悬浮入口、截屏和滑动列表。使用完毕可在系统设置中关闭服务。应用不申请联网权限，不需要游戏账号。

截图在内存中处理，不保存原始图片，不记录 OCR 原文或前台应用日志。库存快照、时间、分辨率、偏好和 HTML 报告保存在应用私有目录。点击「分享报告」后可将含库存等信息的报告交给你选择的应用。

文字识别使用内置的 Google ML Kit 中文模型。Google 的[条款与隐私说明](https://developers.google.com/ml-kit/terms)介绍了端侧处理、SDK 指标和更新机制。

## 从源码构建

使用 JDK 17、Android SDK Platform 35 和仓库内的 Gradle Wrapper。首次构建需要下载依赖。

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew assembleRelease
```

Windows 下将 `./gradlew` 换为 `.\gradlew.bat`。调试包位于 `app/build/outputs/apk/debug/`。Release 构建产生未签名 APK，发布者需使用自己的密钥签名。正式版使用独立的 `.release` 包名后缀，与开发调试版分开安装，数据不互通。

素材模板位于 `app/src/main/assets/icons/`，文件名对应 `Materials.kt` 的素材 ID。可使用 Python 3 和 Pillow 从有权使用的截图制作新模板。

```sh
python tools/make_icon_template.py capture.png material_id --left X --top Y --right X --bottom Y
```

## 许可与声明

本项目免费、非官方，与游戏官方无关联。请自行确认游戏服务条款是否允许使用无障碍截图和自动翻页。

原创代码与原创文档采用 [MIT 许可](LICENSE)。FGO 名称、游戏美术、图标模板、启动图及截图中的相关内容归各自权利人所有，未随项目授予 MIT 许可。第三方依赖、模型与构建工具沿用各自的[许可证及使用条款](THIRD_PARTY_NOTICES.md)。应用内可在「设置 → 许可与声明」查阅。
