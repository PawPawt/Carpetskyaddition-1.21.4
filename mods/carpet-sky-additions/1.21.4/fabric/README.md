# Carpet Sky Additions · 1.21.4 Fabric

**6.1.2-compat.2**　[含前置安装包](https://raw.githubusercontent.com/PawPawt/Minecraft-Mods/main/mods/carpet-sky-additions/1.21.4/fabric/downloads/%E7%A9%BA%E5%B2%9B1.21.4-Fabric-%E5%90%AB%E5%89%8D%E7%BD%AE.zip) · [主模组 JAR](https://raw.githubusercontent.com/PawPawt/Minecraft-Mods/main/mods/carpet-sky-additions/1.21.4/fabric/downloads/carpetskyadditions-1.21.4-6.1.2-compat.2.jar) · [SHA-256 校验值](SHA256SUMS)

本兼容版基于 [jsorrell 的 4.4.2](https://github.com/jsorrell/CarpetSkyAdditions/tree/39aa4350679036ec2a51a5c38afab5c7ea09fb68) 和 [TreeOfSelf 维护的 Reborn 6.1.2](https://github.com/TreeOfSelf/CarpetSkyAdditions-Reborn/tree/03a0b6c77578d8ba70ebb10d6517ee953ad61c4f) 制作。沿用原模组 ID 和 [MIT 许可](LICENSE)，属于社区兼容构建。

## 安装与开局

使用 Java 21，测试环境为 Fabric Loader 0.20.1。解压安装包，将其中 `mods` 内的文件放入对应实例。已安装的同一模组只保留一个版本。

| 依赖 | 测试版本 | 用途 |
| --- | --- | --- |
| Fabric API | 0.119.4+1.21.4 | 必需 |
| Fabric Carpet | 1.4.161 | 必需 |
| Cloth Config API | 17.0.144 | 必需 |
| Mod Menu | 13.0.4 | 客户端设置入口，独立服务端请省略 |

创建世界时选择“空岛”并启用 `carpetskyadditions:skyblock`。金合欢开局再启用 `carpetskyadditions:skyblock_acacia`，将它放在基础包上方。只选空岛世界类型可能缺少配方或进度。

[详细开局与服务端配置](docs/安装与开局.txt) · [36 条空岛规则](docs/功能核对与36条规则.txt) · [依赖来源](licenses/来源.txt) · [第三方许可](licenses/)

## 常用指令

| 指令 | 用途 |
| --- | --- |
| `/carpetskyadditions list` | 查看 36 条空岛扩展规则 |
| `/carpet list` | 查看 Carpet 本体规则 |
| `/skyisland new` | 新建编号岛屿 |
| `/skyisland join 1` | 传送至 1 号岛并设置重生点 |
| `/summontrader` | 在附近适合的位置尝试生成流浪商人 |

游戏默认关闭岩浆怪刷怪笼、随机末地折跃门和流浪商人出售熔岩桶。生成类规则应在探索对应区块之前设置。原版 `/tick` 仍需要 3 级指令权限。

## 从源码构建

在本目录运行，需 JDK 21、Python 3.9 或更高版本及网络连接。Gradle Wrapper 与构建脚本均已包含。准备脚本通过 [dependencies.json](dependencies.json) 下载并校验本地编译依赖，Fabric Loom 获取 Minecraft 开发依赖和 Fabric API。

Windows PowerShell

```powershell
python .\prepare_dependencies.py
.\gradlew.bat clean build
```

Linux 或 macOS

```sh
python3 prepare_dependencies.py
./gradlew clean build
```

输出位于 `build/libs/`，游戏使用不带 `-sources` 的主 JAR。[Java 源码](src/main/java/)和[数据包及资源](src/main/resources/)均可直接浏览。开发依赖、Minecraft 游戏文件和账号配置不随源码上传。

## 兼容改动

- 按 1.21.4 正式依赖编译，使用 Cloth Config 17.0.144、Carpet 1.4.161、Fabric API 0.119.4 和 Mod Menu 13.0.4。依赖清单及校验值见 dependencies.json。
- 恢复 /summontrader、普通商人及羊驼、骑骆驼的商人、商人骆驼拴绳限制和座位偏移。保留 /skyisland 的 new、join、locate，并让最后一个可用岛位参与分配。
- 恢复原版迅捷潜行附魔的临时标识、等级门槛和单个候选等级。补回早期空岛生成器的高度与群系修复逻辑。
- 只在初次创建空岛、且已启用自动设置时写入默认规则。普通世界和已初始化存档不会被强制套用空岛默认值。原有的旧规则名称迁移仍然保留。
- 保留 Reborn 的试炼密室、旋风人和嘎枝之心扩展，为新增规则补充简体中文。旋风棒激活试炼刷怪笼仅在空岛维度生效。

## 测试与复核

[游戏实测记录](docs/1.21.4-游戏实测记录.txt) · [测试证据 ZIP](https://raw.githubusercontent.com/PawPawt/Minecraft-Mods/main/mods/carpet-sky-additions/1.21.4/fabric/docs/1.21.4-%E6%B8%B8%E6%88%8F%E5%AE%9E%E6%B5%8B%E8%AF%81%E6%8D%AE.zip) · [机制对照 HTML](https://raw.githubusercontent.com/PawPawt/Minecraft-Mods/main/mods/carpet-sky-additions/1.21.4/fabric/docs/%E5%8E%9F%E5%8C%85%E6%9C%BA%E5%88%B6%E9%80%90%E9%A1%B9%E5%AF%B9%E7%85%A7.html) · [测试代码](QA/)

实测包含 11 组隔离新档。测试会自动搭建条件，部分项目通过游戏事件或预设统计值完成。未做真人多人长时间运行与真实旧档升级验证。测试证据中的补测晚于首轮机制对照表，具体范围以游戏实测记录为准。

[返回模组库](../../../../README.md)
