# 媒体

精简的 Android 本地媒体查看器。纯黑背景、白色文字，支持图片/截屏/视频/录屏筛选、5/10 列切换、日期/文件大小排序，以及通过 Android 系统处理程序打开媒体。

## 构建

GitHub Actions 会在推送到 `main`、提交 Pull Request 或手动触发时构建 Debug APK。下载路径：

`Actions → Android APK → Artifacts → media-debug-apk`

本地构建需要 JDK 17、Android SDK 35 和 Gradle 8.9：

`gradle :app:assembleDebug`

APK：`app/build/outputs/apk/debug/app-debug.apk`

## 交互布局

筛选行和操作行叠放在屏幕中央，按钮背景半透明、无边框无圆角。顶部四类筛选支持多选并采用 OR 逻辑；底部为刷新、5/10 列切换和新到旧/大到小排序。状态栏背景透明。
