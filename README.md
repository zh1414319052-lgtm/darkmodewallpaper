# <img src="https://raw.githubusercontent.com/cvzi/darkmodewallpaper/main/app/src/main/ic_launcher-playstore.png" alt="Launcher icon" height="48"> 深色模式动态壁纸 / DarkModeLiveWallpaper（浩科社区优化版）

> **开源声明 / License Notice**：本仓库基于上游开源项目 [cvzi/darkmodewallpaper](https://github.com/cvzi/darkmodewallpaper)（`v1.9.3`，commit `475b0388`）二次优化，整体继续遵循 **GNU General Public License v3.0 or later（GPL-3.0-or-later）** 协议公开全部修改后源代码（其中 C++ RenderScript Toolkit 沿用上游 Apache-2.0 协议）。
>
> **安装包下载与详情页**：[https://haoke.org/software/01bf38cc0f869ab3](https://haoke.org/software/01bf38cc0f869ab3)

## 浩科社区优化版（`1.9.3-haoke.3` / `versionCode 70`）主要改进

- **全新「极简晴空 / Daylight Editorial Minimal」原生 Material 3 界面与自适应应用图标**：重制首页、调色构图工作台、全屏预览、锁屏设置、壁纸方案与备份、高级设置与关于页面，补齐浅色/深色系统极性自适应、Edge-to-Edge 安全区适配及流畅过渡微动效。
- **完整中英双语体验**：系统为中文环境时全界面及桌面图标自动呈现地道简体中文，非中文环境自动呈现英文。
- **9 项本地增强功能**：
  1. 夜间护眼预设（柔和暗化 / 深夜护眼 / 柔焦磨砂 / AMOLED 极暗）与饱和度、护眼暖色温调节
  2. 预览框单指拖动构图与双指捏合缩放裁切
  3. 离线天文日出日落自动切换（内置国内外 17 座城市与自定义经纬度，无需定位权限）
  4. 黎明 / 日间 / 黄昏 / 夜间四时段动态天色模式
  5. 多图轮播图库（多选 / 目录导入、定时或每次解锁切换、随机打乱）与桌面「下一张壁纸」快捷磁贴
  6. 通知栏「壁纸模式」快捷切换磁贴与三态手动覆盖（自动 / 强制日间 / 强制夜间）
  7. 解锁平滑过渡动效（淡入淡出 / 微缩放 / 柔焦淡化 + 时长调节）与锁屏常驻内存防闪烁
  8. 省电模式自动联动夜间壁纸与全屏日夜对比预览
  9. 命名壁纸方案一键切换与离线 SAF ZIP 完整备份/恢复
- **签名客户端更新检查**：仅连接 `https://www.haoke.org/api/client-updates/v1/` 验证固定公钥 Ed25519 签名更新清单（防回滚、证书指纹校验、24 小时稍后提醒与忽略版本），无广告、无后台静默下载安装。

### 从源码自行构建 / Build from Source

```bash
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease --no-daemon
```

---

## 原项目说明 / Upstream README

[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3%20or%20later-a32d2a?style=for-the-badge&logo=GNU)](https://www.gnu.org/licenses/gpl-3.0)
[![F-Droid](https://img.shields.io/f-droid/v/com.github.cvzi.darkmodewallpaper.svg?style=for-the-badge&logo=f-droid)](https://f-droid.org/packages/com.github.cvzi.darkmodewallpaper/)
[![Download APK file](https://img.shields.io/github/release/cvzi/darkmodewallpaper.svg?style=for-the-badge&label=Download%20apk&logo=android&color=3d8)](https://github.com/cvzi/darkmodewallpaper/releases/latest)
[![F-Droid build status](https://img.shields.io/endpoint?logo=textpattern&logoColor=blue&style=for-the-badge&url=https%3A%2F%2Ff-droid-build.cuzi.workers.dev%2Fcom.github.cvzi.darkmodewallpaper)](https://monitor.f-droid.org/)
[![Gradle CI](https://img.shields.io/github/actions/workflow/status/cvzi/darkmodewallpaper/gradleCI.yml?branch=main&logo=github&style=for-the-badge)](https://github.com/cvzi/darkmodewallpaper/actions/workflows/gradleCI.yml)

A live wallpaper for Android that respects dark theme mode

[Changelog](CHANGELOG.md) • [View older releases](https://keybase.pub/cuzi/DarkModeWallpaper_bin/)

The app automatically changes the wallpaper when the dark theme is enabled or disabled.
You can set a different image for dark theme or change the color/contrast/brightness of
your image.

Also supports animated GIF and WebP animations.

[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png"
     alt="Get it on F-Droid"
     height="80">](https://f-droid.org/packages/com.github.cvzi.darkmodewallpaper/)
[<img src="https://play.google.com/intl/en_us/badges/images/generic/en-play-badge.png"
     alt="Get it on Google Play"
     height="80">](https://play.google.com/store/apps/details?id=com.github.cvzi.darkmodewallpaper)

Consider [donating to F-Droid](https://f-droid.org/donate/).

$\textcolor{#D00000}{\textsf{F-Droid is under threat. Google is changing the way you install apps on your device:}}$  https://keepandroidopen.org/

This app requires Android 10 or a later version. If you are using an earlier version of Android, you may be able to
achieve a comparable experience by using MacroDroid, Tasker or a similar automation tool.

## Selecting images

There are three ways to load an image as a wallpaper:
*  the "Select Image" button in the app opens the new [Android photo picker](https://developer.android.com/training/data-storage/shared/photopicker), its access is limited to the phone's gallery
*  tap on the preview image on the right and select the  "Select another image" to open the old photo picker
*  share the image from another app: open the image in the gallery or any file manager app and press "Share". There are four entries in the share menu: day / night / lockscreen day / lockscreen night

## Contributors

[![Contributors](https://contrib.rocks/image?repo=cvzi/darkmodewallpaper)](https://github.com/cvzi/darkmodewallpaper/graphs/contributors)

## Permissions

* `READ_EXTERNAL_STORAGE` (read the contents of your internal storage/sd card)
    Required if you want to import your existing wallpaper, otherwise you may revoke it.

## Translate

To help translate this app, please visit [crowdin.com/project/darkmodewallpaper]([https://crwd.in/darkmodewallpaper?utm_source=badge&utm_medium=referral&utm_campaign=badge-add-on](https://crowdin.com/project/darkmodewallpaper)), where the localizations are managed. If you like to add a new language, please open an issue or email me and I will add it.

[<image src="https://badges.crowdin.net/badge/dark/crowdin-on-light.png"
     alt="Crowdin | Agile localization for tech companies"
     height="40">](https://crowdin.com/project/darkmodewallpaper)

## Screenshots

| <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/1_en-US.png" alt="Screenshot-1" /> | <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/2_en-US.png" alt="Screenshot-2"/> | <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/3_en-US.png" alt="Screenshot-3"/> | <img src="/fastlane/metadata/android/en-US/images/phoneScreenshots/4_en-US.png" alt="Screenshot-4" /> |
| --- | ---- | ---- | --- |

----------------

## Notable libraries we use

* [martin-stone/hsv-alpha-color-picker-android](https://github.com/martin-stone/hsv-alpha-color-picker-android)
* [android/renderscript-intrinsics-replacement-toolkit](https://github.com/android/renderscript-intrinsics-replacement-toolkit) (We use a modified version that is limited to the blur-function)
* [jaredsburrows/gradle-license-plugin](https://github.com/jaredsburrows/gradle-license-plugin)

## License

This project is licensed under the **GNU General Public License version 3** or (at your option) any **later version**.
However individual files may have a different license. Refer to the license header of each file for detailed information.
In particular the files related to the `renderscript-intrinsics-replacement-toolkit` - including all C++ files - are licensed under the **Apache License, Version 2.0**.


[![Say Thanks!](https://img.shields.io/badge/say-thanks-ff69b4.svg?style=for-the-badge)](https://saythanks.io/to/cvzi)
