<div align="center">
  <img src="docs/icon.png" width="96" alt="PinkShare" />
  <h1>PinkShare</h1>
  <p><b>一个开关，把手机变成内网文件站。</b></p>
  <p>同一局域网内的任何人，用浏览器打开手机显示的地址就能下载文件，也能直接上传——<br />不用注册、不用审核、不用装任何东西。</p>
  <p>
    <a href="https://github.com/3xian/pink-share/actions/workflows/ci.yml"><img src="https://github.com/3xian/pink-share/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.0" />
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/License-MIT-111111" alt="MIT License" />
  </p>
</div>

## 截图

| 关闭 | 开启 | 扫码 | 设置 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/app-off.png" width="190" alt="关闭态" /> | <img src="docs/screenshots/app-on.png" width="190" alt="开启态" /> | <img src="docs/screenshots/app-qr.png" width="190" alt="二维码" /> | <img src="docs/screenshots/app-settings.png" width="190" alt="设置" /> |

| 网页端 · 手机 | 网页端 · 桌面 |
| :---: | :---: |
| <img src="docs/screenshots/web-mobile.png" width="190" alt="网页端手机" /> | <img src="docs/screenshots/web-desktop.png" width="560" alt="网页端桌面" /> |

## 为什么做这个

给同事传文件，常见路子都各有代价：网盘要登录、限速、还要审核；微信只适合小文件；U 盘得见面；自己搭服务得先有台服务器。

PinkShare 的做法是让手机自己当服务器：同一个 Wi‑Fi 下的人打开浏览器就能拿文件，也能往里放文件，全程不需要任何账号或审核。

## 功能

**手机端**

- **一键开关**：开启后前台服务常驻，锁屏后仍可访问。
- **内网地址**：自动枚举本机所有局域网 IPv4（优先 Wi‑Fi），端口被占用时自动顺延；支持一键复制、二维码、系统分享。
- **添加文件**：系统文件选择器多选，或在其它 App 里「分享 → PinkShare」；列表持久化，重启后仍在。
- **设置**：设备名、端口、是否允许访客上传。

**浏览器端**（零依赖的静态页面，不引用任何外链资源）

- 响应式布局，手机和电脑都好用。
- 拖拽上传（带进度）、分类筛选、搜索。
- 图片 / 视频 / 音频 / PDF 直接预览，一键复制下载链接。
- 与手机端实时同步。

**传输**

- **免审核**：文件加入列表后立即可下载，访客上传的文件同样立即可见。
- 断点续传（HTTP Range）、大文件流式传输、文件名净化、下载计数、访客在线统计。

## 快速开始

### 用起来

1. 手机和对方连同一个 Wi‑Fi（或者开手机热点，让对方连上来）。
2. 打开 PinkShare，点开关。
3. 把首页显示的地址或二维码发给对方，对方用浏览器打开即可。

### 从源码构建

需要 JDK 17 与 Android SDK（compileSdk 35），仓库自带 Gradle Wrapper。

```bash
git clone https://github.com/3xian/pink-share.git
cd pink-share

./gradlew :app:assembleDebug     # 产物：app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug      # 装到已连接的手机
./gradlew test                   # 服务端单元测试
./gradlew :app:lintDebug         # Android Lint
```

> release 构建的签名从仓库根目录的 `keystore.properties` 读取（该文件已被 `.gitignore` 忽略，密钥文件本身请放在仓库外）：
>
> ```properties
> storeFile=/path/to/pinkshare-release.jks
> storePassword=你的密码
> keyAlias=pinkshare
> keyPassword=你的密码
> ```
>
> 没有这个文件时 `assembleRelease` 照样能构建，只是产物是未签名的 `app-release-unsigned.apk`。

## 实现要点

- **HTTP 服务是自己写的**：`server/` 下是纯 Kotlin 实现，不依赖任何第三方 HTTP 库，也没有 Android 依赖，所以能直接在 JVM 上跑单元测试。路由只有五个：首页、静态资源、状态、上传、下载。
- **上传是流式的**：multipart 用 KMP 匹配边读边写磁盘，不会把整个请求体读进内存。
- **前端不打包**：`assets/web/` 就是三个文件（HTML / CSS / JS），内网断网也能正常显示。
- **界面**：Jetpack Compose + Material 3，黑白单色配色。动效细节包括开关的弹性拇指、开启时的扩散环与粒子、轨道流光、卡片错峰入场、复制地址后的反色反馈。

## 项目结构

```
app/src/main/kotlin/com/pinkshare/
├── server/     纯 Kotlin HTTP 服务（无 Android 依赖，可 JVM 单测）
├── core/       文件仓库与接口抽象
├── model/      SharedFile 数据模型
├── data/       ShareController（状态与生命周期）、Android 适配层、设置与持久化
├── net/        局域网地址枚举
├── service/    前台服务（通知 + WakeLock）
├── ui/         Compose 界面与动效组件
└── util/       格式化、MIME 推断
app/src/main/assets/web/   浏览器端页面（index.html / style.css / app.js）
app/src/test/kotlin/       HTTP 服务单元测试
docs/                      图标与截图
```

## 注意事项

- 所有设备必须在同一局域网，且路由器没有开启「AP 隔离 / 客户端隔离」，否则互相访问不到。
- 部分公共 Wi‑Fi 与酒店网络会阻止设备互访，可以改用手机热点。
- 分享期间 App 会保持前台服务与唤醒锁，关闭开关即停止服务。
- 关闭「允许访客上传」后，网页端只能浏览和下载。
- 因为不设审核，任何能访问该地址的人都能上传文件并占满存储空间，只建议在可信网络里使用。

## 贡献

欢迎提 Issue 和 PR，细节见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 协议

[MIT](LICENSE)
