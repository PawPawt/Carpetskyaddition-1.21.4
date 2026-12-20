# 复核方法

测试记录与证据见 [docs](../docs/)。主模组构建不依赖该目录。

拿到原包 1.20.6-4.4.2 和编译出的兼容版后，可以在包含本目录的 Fabric 工程根目录执行以下命令，把示例文件名替换为实际路径。

```sh
python QA/compare_jar.py original.jar port.jar --out inventory-local.json
python QA/compare_payloads.py original.jar port.jar payloads-local.json
```

第一项检查文件清单和注册信息，第二项比较按版本换算后的配方、进度、战利品、结构等数据。完整游戏测试使用独立的 Minecraft 1.21.4 演示客户端和临时存档。运行探针会更改测试世界的方块、实体与规则，切勿放入日常游戏或服务器。

这里保留了当时的测试源码，供查阅验证步骤。启动和汇总脚本依赖原测试工作区的目录布局、游戏运行库、映射及 Gradle 缓存。仓库未附带可直接运行的客户端环境。公开副本中已将原包路径改为相对文件名，也可用 `CSA_REFERENCE` 指定原包。
