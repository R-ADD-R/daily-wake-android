# 每日唤醒

一个单页安卓工具。手机从家里的 Wi-Fi 给一台电脑发送 Wake-on-LAN 唤醒包，可以立即发送，也可以每天定时发送。应用在本机保存配置和最近一次定时执行结果。源码采用 MIT 许可证。

## 使用

1. 安装 APK 并打开「每日唤醒」。电脑需要先在 BIOS 和有线网卡里开启 Wake-on-LAN。
2. 手机连家里的 Wi-Fi，填写电脑有线网卡的 MAC 地址。广播地址留空会从手机的 Wi-Fi 网段自动计算。UDP 端口通常用默认的 `9`。
3. 正常关掉电脑，保持电脑插电、接网线。点「立即发包测试」，看电脑是否实际启动。
4. 选定时间，点「保存并启用定时」。在 Android 12 及以上按提示允许「闹钟和提醒」，返回后确认显示下次发包时间。
5. 第一次把定时设到几分钟后，锁屏测试。定时执行时手机需要开着并连家里的 Wi-Fi。应用里的发包记录表示系统已接受 UDP 数据报，电脑是否开机可在现场确认。

通常锁屏就能运行。Android 或手机厂商限制后台活动时，可在系统设置给应用放开后台电池限制。手机重启并首次解锁后，应用会恢复未来的日程。从系统设置强行停止应用后，重新打开应用以恢复定时。一次定时如果被系统延迟超过 15 分钟，会在应用里记录为跳过。

## 构建

需要 Windows PowerShell 5.1 或更新版、JDK 17、Android SDK Platform 36 和 Build Tools 36.0.0。本项目使用安卓原生 API，可安装在 Android 8.0 及以上，目标 API 为 36。构建脚本先跑纯 Java 测试，再调用 Android SDK 工具打包和签名。

在本地生成并妥善保存签名密钥。后续要覆盖安装新版本时使用同一把密钥。

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-17'
$env:ANDROID_HOME = 'C:\path\to\Android\Sdk'
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -keystore .\dailywake.p12 -storetype PKCS12 -alias dailywake -keyalg RSA -keysize 3072 -validity 10000
.\build.ps1 -Keystore .\dailywake.p12
```

输出文件为 `build/DailyWake.apk`。脚本也支持传入 `-AndroidJar`、`-BuildTools` 和 `-Output`。发布源码包包含清单、原生界面、网络发送、后台定时及测试代码。签名密钥需要由构建者自行保管。

[MIT 许可证](LICENSE)
