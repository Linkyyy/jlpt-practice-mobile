<p align="center">
  <img src="ios/JLPTPractice/Assets.xcassets/AppIcon.appiconset/AppIcon.png" width="96" alt="JLPT Practice">
</p>

# JLPT Practice 手机客户端

[Android APK](https://github.com/Linkyyy/jlpt-practice-mobile/releases/latest/download/JLPTPractice.apk) · [iPhone 安装指南](docs/ios.md) · [全部下载](https://github.com/Linkyyy/jlpt-practice-mobile/releases/latest) · [网页源代码](https://github.com/Linkyyy/new-jlpt-pratice)

两个客户端通过 Android WebView 和 iOS WKWebView 打开[在线练习站](https://new-jlpt-pratice.applicat.cloud/)。练习、模拟考试、逐句精听、查词、收藏和学习记录随网站更新。答题和听力需要网络连接，安装包不包含题库或录音。

## 安装

| 平台 | 文件 | 使用方式 |
| --- | --- | --- |
| Android 8.0 及以上 | `JLPTPractice.apk` | 下载后打开 APK，按系统提示允许安装。请保持 Android System WebView 和 Chrome 为最新可用版本。 |
| iPhone 和 iPad 16.4 及以上 | `JLPTPractice-device-unsigned.ipa` | 未签名真机包，不能直接安装。有 Mac 时可用自己的 Apple 账号在 Xcode 中签名运行，见[详细步骤](docs/ios.md)。 |
| Mac 上的 iOS 模拟器 | `JLPTPractice-simulator.zip` | 解压后将应用拖进已启动的 iPhone 模拟器。 |

Android 下载版使用测试签名。升级必须使用相同签名。请勿混装不同来源的构建包。应用与手机浏览器各自保存登录和学习数据。换机、卸载或更换签名前，先在账号窗口备份，之后在新客户端登录并导入。

## 手机上怎么用

- Android 使用系统返回键或返回手势。iOS 可以从屏幕边缘滑动返回。
- 查看原题时会保留前一页，关闭新窗口即可继续。词典详情和站外链接由系统打开。
- 导出词表、PDF 或表格时，Android 会弹出系统文件保存窗口，iOS 会显示分享菜单。单次文件上限为 24 MiB。
- 加载失败时检查网络后点击重试。登录、同步和反馈均由原网站处理。客户端不内置账号密码或服务端密钥。

## 本地构建 Android

在 Linux 下准备 JDK 17 或 21、Android SDK、zip 和 OpenSSL。运行测试还需要 Node.js 22 及以上。设置 `ANDROID_HOME` 指向 SDK 根目录。

```bash
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" 'platforms;android-35' 'build-tools;35.0.0'
./android/tests/run.sh
./android/build.sh
adb install -r android/build/JLPTPractice.apk
```

脚本会校验 APK 签名和对齐。默认在未纳入版本控制的 `android/build/signing/` 生成本地测试密钥，保留该目录才能连续安装本地更新。正式构建时请自行保管密钥，通过环境变量提供 `JLPT_KEYSTORE`、`JLPT_KEY_ALIAS`、`JLPT_STORE_PASSWORD` 和可选的 `JLPT_KEY_PASSWORD`。不要提交任何密钥或密码。

## 构建与发布

- [Android 工作流](https://github.com/Linkyyy/jlpt-practice-mobile/actions/workflows/android.yml)运行站点导航和导出测试，再生成独立测试签名的 APK。每次运行使用新的临时密钥。
- [iOS 工作流](https://github.com/Linkyyy/jlpt-practice-mobile/actions/workflows/ios.yml)在 macOS 上编译模拟器和真机版本。发布 GitHub Release 后会附加模拟器压缩包和未签名 IPA。发布前将已签名、已验证的 APK 及其 `SHA256SUMS` 放入 `downloads/v版本号/`。Android 工作流会核对校验和及 APK 签名，然后把同一份文件附加到对应的 Release。
- 更换站点域名时同步更新 Android 的 `Site.java`、`android/tests/` 和 iOS 的 `PracticeController.swift`。站点地址只允许 HTTPS。
