# AfterburnerWebMonitor 安卓客户端

原生 Android 客户端，复用 Windows 端 AfterburnerWebMonitor 的 HTTP 接口。电脑端仍负责读取 MSI Afterburner、HWiNFO 与 RTSS，安卓端负责显示和远程控制。

## 直接使用

1. 在电脑上运行 `AfterburnerWebMonitor.exe`，确认弹窗中的局域网地址，例如 `http://192.168.1.2:8777`。
2. 安卓手机安装 `AfterburnerMonitor-Android-v1.0.0.apk`。系统提示“允许安装未知来源应用”时，为当前安装器授权即可。
3. 手机与电脑连接同一局域网，打开 App，在首次弹窗中填写电脑地址。支持以下写法：
   - `192.168.1.2:8777`
   - `http://192.168.1.2:8777`
   - `192.168.1.2`（自动补全为 HTTP 和 8777 端口）
4. 地址会保存在本机，下次打开自动连接。需要换电脑时，在“设置 → 电脑服务地址”修改。

**App 在前台打开期间强制屏幕常亮，不跟随系统休眠时间，也没有关闭开关；退到后台或退出后恢复系统原有息屏行为。**

## 功能

- 每秒读取传感器数据，按 GPU、CPU、内存、硬盘、主板等分组显示
- 温度配色、百分比进度条、FPS、平均帧、1% Low、0.1% Low、帧时间
- 最近 60 秒 FPS 原生 Canvas 折线图
- 小飞机 / HWiNFO 全显示 / HWiNFO 自选三档数据源切换
- HWiNFO 读数搜索、全选、全不选、智能默认和保存
- 远程启动 Afterburner、RTSS、HWiNFO
- 查看和修改 Windows 端四个开机自启项
- 远程开启 HWiNFO Shared Memory Support
- 横竖屏切换、断线与数据源异常提示
- 前台强制屏幕常亮
- 局域网请求直连，避免系统代理或 VPN 把内网请求转发到错误位置

## 系统要求与兼容性

- Android 6.0（API 23）或更高版本
- Windows 端 AfterburnerWebMonitor v2.6.2 或更高版本；主监控接口也兼容字段相近的旧版本
- 电脑端 Afterburner / HWiNFO / RTSS 按原项目要求运行

## 连不上时

1. 在电脑浏览器打开 `http://127.0.0.1:8777/api/data`，确认服务正常运行。
2. 确认手机填写的是电脑的局域网 IP，不是 `127.0.0.1`，也不是安卓模拟器专用的 `10.0.2.2`。
3. 确认手机和电脑在同一路由器下：手机状态栏应显示 Wi-Fi，而不是仅显示 5G/4G 移动数据；同时关闭路由器/AP 的“客户端隔离”。
4. 首次运行 Windows 服务时允许网络访问，或在 Windows 防火墙放行 TCP 8777。
5. 使用代理或 VPN 时，本 App 会直连所填写的地址；仍需确保手机能路由到该内网地址。

> 不建议把 8777 端口直接暴露到公网。当前 Windows 服务没有登录认证，按局域网工具使用即可。

## 从源码构建

项目不依赖 AndroidX、Compose 或第三方网络库，只使用 Java、Android SDK 和 `org.json`。

环境：

- JDK 17 或更新版本（可直接使用 Android Studio 自带的 JBR）
- Android SDK Platform 37
- Android Build Tools 36.0.0
- 已配置 `ANDROID_HOME`，或 SDK 位于 `%LOCALAPPDATA%\Android\Sdk`

Windows 下一键构建：

```bat
build-apk.bat
```

或手动执行：

```bat
gradlew.bat assembleRelease
```

输出：`app\build\outputs\apk\release\app-release.apk`

当前 release 构建使用本机 debug 签名，方便个人局域网工具直接安装和覆盖更新。如果换电脑重新构建导致签名不同，安卓会要求先卸载旧版；卸载后本机保存的服务地址会被清除。

静态检查：

```bat
gradlew.bat lintRelease
```

## 使用的电脑端接口

- `GET /api/data`
- `GET /api/fps_history`
- `GET /api/settings`
- `POST /api/settings`
- `POST /api/source`
- `GET /api/hwinfo/list`
- `POST /api/hwinfo/selected`
- `POST /api/hwinfo/setup`
- `POST /api/start/ab`、`/api/start/rtss`、`/api/start/hwinfo`
