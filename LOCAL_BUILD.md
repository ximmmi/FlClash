# FlClash 定制版

上游版本来自 `concord-net/FlClash`（Concord Rust 内核）。从 `v0.9.6` 起，流量统计功能优先使用官方内置的 `usage` 实现，本定制版保留以下扩展功能：

- macOS 菜单栏面板与 Windows 托盘面板（`plugins/tray_panel/`、`lib/common/tray.dart`、`lib/manager/tray_manager.dart`）。
- Android 桌面小组件 2×2 / 4×2 / 4×1（`android/app/src/main/kotlin/com/follow/clash/widget/`、`lib/manager/widget_manager.dart`、`lib/views/home_widgets.dart`）。

## 本地构建

macOS 本地构建使用 Flutter 3.50.2+、Go 1.27.3 和各子目录 `rust-toolchain.toml` 指定的 Rust 工具链：

```bash
APP_UPDATE_REPOSITORY=<GitHub用户名>/FlClash ./tool/build_local_macos.sh
```

安装包输出到 `dist/`。更新源通过构建参数 `APP_UPDATE_REPOSITORY` 指定，未指定的上游构建仍然使用官方仓库。定制构建传入 `APP_TRAFFIC_CUSTOM_BUILD=true`，支持同一版本号下按构建号检查更新包。

## 云端签名与自动打包发布

在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 中配置以下 4 个 Android 发布签名 Secrets 后，云端 Actions 即可直接使用原密钥签名 Android APK 并自动发布 GitHub Release：

- `KEYSTORE`：发布密钥库 `.jks` 的单行 Base64 内容（例如 `base64 -i keystore.jks | tr -d '\n'`）
- `KEY_ALIAS`：密钥别名
- `STORE_PASSWORD`：密钥库密码
- `KEY_PASSWORD`：密钥密码

在 `custom` 分支提交目标版本后，推送与 `pubspec.yaml` 中 `version` 一致的 `vX.Y.Z+构建号` 标签即可触发云端打包与发布：

```bash
git push origin custom
git tag v0.9.6+2026122001 custom
git push origin refs/tags/v0.9.6+2026122001
```

也可以在 GitHub Actions 的 `Build custom installers` 中选择该标签手动运行，或执行 `gh workflow run custom-release.yaml --ref v0.9.6+2026122001`。

Actions 产物包括 macOS Apple Silicon / Intel 的 DMG、Windows x64 安装版与便携 ZIP，以及 Android 的 arm64 / armv7 / x86_64 APK。若已配置上述 4 个 Secrets，Android APK 直接使用发布密钥签名；未配置时回退为一次性临时密钥。打包完成后会自动合并生成 `FlClash-X.Y.Z.构建号-SHA256SUMS` 并创建对应的 GitHub Release。

macOS 应用内更新沿用上游官方实现（校验 SHA-256、解包替换并在失败时回滚与报错）。应用配置和统计数据库位于应用包外，覆盖安装继续使用原数据。
