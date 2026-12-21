# 在 iPhone 或 iPad 上运行 JLPT Practice

需要 iOS 或 iPadOS 16.4 及以上版本。应用启动后会加载[在线练习站](https://new-jlpt-pratice.applicat.cloud/)，请保持网络连接。应用的登录状态和学习记录与 Safari 分开保存。换设备、换应用标识或删除应用前，请先在登录窗口完成云备份。

## 用 Mac 安装到自己的设备

1. 用 Xcode 16.4 或更新版本打开 [JLPTPractice.xcodeproj](../ios/JLPTPractice.xcodeproj)，在 **Xcode → Settings → Accounts** 添加 Apple 账号。
2. 从左侧项目中选中 **TARGETS → JLPTPractice → Signing & Capabilities**，勾选 **Automatically manage signing**。在 **Team** 中选择自己的开发团队，个人试用可选 **Personal Team**。
3. 默认的 Bundle Identifier 是 `cloud.applicat.jlptpractice`。如果 Xcode 提示标识不可用，换成自己的唯一标识。之后安装更新时保留相同的团队和标识。
4. 连接 iPhone 或 iPad，在手机上信任这台 Mac。在 **设置 → 隐私与安全性 → 开发者模式** 中按提示开启并重启。回到 Xcode，选择 **JLPTPractice** 和已连接的真机，按 **⌘R**。
5. 若手机提示开发者未受信任，请在 **设置 → 通用 → VPN 与设备管理** 中确认自己的开发者身份。免费个人签名有效期较短，过期后用同一账号再运行一次。

只想在 Mac 上预览时，选择一台 iPhone 模拟器后按 **⌘R** 即可。

## 从 GitHub Actions 获取构建文件

修改 `ios/` 或 [iOS 工作流](../.github/workflows/ios.yml) 后推送，或者在 **Actions → iOS → Run workflow** 手动构建。运行完成后，在本次运行的 **Artifacts** 下载文件。

| 文件 | 用途 |
| --- | --- |
| `JLPTPractice-simulator.zip` | 在 Apple 芯片 Mac 上解压，将 `JLPTPractice.app` 拖到已启动的 iOS 模拟器。 |
| `JLPTPractice-device-unsigned.ipa` | 未签名的真机编译结果，仅供检查或后续签名，无法直接安装。 |
| `JLPTPractice-adhoc.ipa` | 仅手动启用签名后生成，可安装到描述文件列出的真机。 |

## 可选的 Ad Hoc 签名

签名任务仅在私有仓库运行，以保护已登记的设备标识。当前公开仓库可在本机用 Xcode 签名，或将项目复制到私有仓库后使用此工作流。需要 Apple Developer Program 会员资格。若只在自己的手机上测试，直接按上方 Xcode 步骤操作即可。

1. 在 Apple Developer 网站注册要使用的 App ID 和测试设备，生成 **Apple Distribution** 证书和匹配的 **Ad Hoc** 描述文件。App ID 须与项目的 Bundle Identifier 一致。
2. 在 Mac 的钥匙串中将该证书连同私钥导出为设有密码的 `.p12` 文件。
3. 在 GitHub 仓库 **Settings → Environments** 创建 `ios-adhoc` 环境。建议将部署限制在默认分支，并开启人工审核。在该环境的 **Environment secrets** 里填写下表的值。只在自己的 Mac 上运行示例命令，替换为实际文件路径，然后直接粘贴到对应的 Secret。

   | Secret | 内容 |
   | --- | --- |
   | `IOS_DISTRIBUTION_P12_BASE64` | 用 `base64 -i distribution.p12 \| pbcopy` 复制到剪贴板 |
   | `IOS_P12_PASSWORD` | 导出证书时设置的密码 |
   | `IOS_ADHOC_PROFILE_BASE64` | 用 `base64 -i adhoc.mobileprovision \| pbcopy` 复制 Ad Hoc 描述文件 |

4. 在 **Actions → iOS → Run workflow** 选择默认分支，勾选 **Also export an Ad Hoc IPA**。仅这次手动构建会使用签名材料，不会发布到 App Store 或 TestFlight。
5. 下载 `JLPTPractice-adhoc.ipa`。在 Xcode 的 **Window → Devices and Simulators** 选中已登记的设备，通过 **Installed Apps** 下方的加号安装 IPA。

请勿把私钥、证书、描述文件或密码提交到仓库。Ad Hoc IPA 内含描述文件和已登记的设备标识。请使用只向测试人员开放的私有仓库，并限制构建产物的访问范围。
