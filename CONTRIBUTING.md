# 贡献指南

感谢愿意为 PinkShare 花时间。

## 提 Issue

请尽量带上这三样，能省掉一轮来回：

- 手机型号与系统版本
- 复现步骤（做了什么 → 期望什么 → 实际什么）
- 分享时的网络环境（Wi‑Fi / 热点 / 路由器是否开了 AP 隔离）

## 提 PR

1. Fork 后从 `main` 开分支，改动尽量小而完整。
2. 提交前本地跑一遍：

   ```bash
   ./gradlew test            # 服务端单元测试
   ./gradlew :app:lintDebug  # Android Lint
   ./gradlew :app:assembleDebug
   ```

3. PR 描述里说明改动动机和验证方式；如果改了界面，附上截图。

## 代码约定

- Kotlin 官方风格，4 空格缩进。
- 注释只写「反常识或隐晦」的逻辑，其余靠命名和结构说明。
- 服务端（`server/`）不要引入 Android 依赖，保证能在 JVM 上单测。
- 网页端（`assets/web/`）不要引入外链资源，内网断网也要能正常显示。
