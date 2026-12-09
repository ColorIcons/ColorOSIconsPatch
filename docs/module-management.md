# Root 模块独立发布

Root 模块的 `version`、`versionCode` 和 `moduleApi` 以 `app/src/main/assets/module/module.prop` 为唯一版本来源。发布前更新该文件的独立版本号；模块 ZIP 不使用 Android APK 版本。

## 发布

创建 `module-v*` tag（例如 `module-v1.2.0`）会只运行模块测试、打包并创建 GitHub Release，不构建 APK，也不要求 APK 签名密钥。Release 附带 ZIP、SHA-256 文件和 `module.json`。常规 `v*` Android 发布也会附带这些模块产物。普通 CI 每次都测试并打包模块 artifact，tag 参数也支持 `dev` 等非发布值。

`module.json` 使用独立版本信息及 `moduleApi: 1`。App 查询最近 20 个 GitHub Release 中的模块元数据，按 `versionCode` 选择最高兼容版本；ZIP 下载链接指向对应 release tag。

## 安装与更新

App 内置模块可用于离线重装；远程更新则从上述地址读取元数据并下载对应 ZIP。安装或更新 Root 模块后需要重启设备，才能使挂载和启动脚本变更生效。

当前旧版与新版模块均使用 `moduleApi=1`，可按同一 API 兼容迁移；保留该 API 值可避免因实现更新而误判模块不兼容。
