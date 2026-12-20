# Minecraft Mods · 我的世界模组库

这里收录我维护的 Minecraft Java 版模组和兼容版本。每个版本都有独立的源码、安装文件与测试记录。下载前请核对游戏版本和模组加载器。

## 模组目录

| 模组 | Minecraft | 加载器 | 版本 | 下载 |
| --- | --- | --- | --- | --- |
| [Carpet Sky Additions · 地毯空岛](mods/carpet-sky-additions/1.21.4/fabric/) | 1.21.4 | Fabric | 6.1.2-compat.2 | [含前置安装包](https://raw.githubusercontent.com/PawPawt/Minecraft-Mods/main/mods/carpet-sky-additions/1.21.4/fabric/downloads/%E7%A9%BA%E5%B2%9B1.21.4-Fabric-%E5%90%AB%E5%89%8D%E7%BD%AE.zip) · [单独 JAR](https://raw.githubusercontent.com/PawPawt/Minecraft-Mods/main/mods/carpet-sky-additions/1.21.4/fabric/downloads/carpetskyadditions-1.21.4-6.1.2-compat.2.jar) |

## 地毯空岛

在保留生物群系和结构范围的虚空世界中，从一棵橡树或金合欢树起步。可以用铁砧压出钻石、用珊瑚制沙，也可以通过探测铁轨与音符盒把恼鬼转化为悦灵。

- **第一次安装**　使用 Java 21 和 Minecraft 1.21.4 Fabric，下载含前置安装包，解压后将其中的 JAR 放入实例的 `mods` 文件夹。
- **已有前置**　下载单独 JAR。请只保留一个 `carpetskyadditions`，避免重复安装。
- **创建世界**　选择“空岛”世界类型，启用基础空岛数据包。金合欢开局需同时启用金合欢扩展包。

[安装与开局](mods/carpet-sky-additions/1.21.4/fabric/docs/安装与开局.txt) · [Java 源码](mods/carpet-sky-additions/1.21.4/fabric/src/main/java/) · [构建说明](mods/carpet-sky-additions/1.21.4/fabric/#从源码构建) · [游戏实测记录](mods/carpet-sky-additions/1.21.4/fabric/docs/1.21.4-游戏实测记录.txt) · [全部测试证据](https://raw.githubusercontent.com/PawPawt/Minecraft-Mods/main/mods/carpet-sky-additions/1.21.4/fabric/docs/1.21.4-%E6%B8%B8%E6%88%8F%E5%AE%9E%E6%B5%8B%E8%AF%81%E6%8D%AE.zip) · [原包机制对照表](https://raw.githubusercontent.com/PawPawt/Minecraft-Mods/main/mods/carpet-sky-additions/1.21.4/fabric/docs/%E5%8E%9F%E5%8C%85%E6%9C%BA%E5%88%B6%E9%80%90%E9%A1%B9%E5%AF%B9%E7%85%A7.html)

## 版本与加载器

仓库按 `mods/<模组名>/<Minecraft 版本>/<加载器>/` 分类。同一模组的不同游戏版本、Fabric、Forge 或 NeoForge 版本都可以独立维护。当前已发布的构建只有表格中列出的 **1.21.4 Fabric**。

每个模组目录单独标明作者、上游和许可证。地毯空岛是基于 [Carpet Sky Additions](https://github.com/jsorrell/CarpetSkyAdditions) 与 [Reborn](https://github.com/TreeOfSelf/CarpetSkyAdditions-Reborn) 的社区兼容版本，沿用 [MIT 许可](mods/carpet-sky-additions/1.21.4/fabric/LICENSE)。安装包中的第三方模组各自遵循[对应许可](mods/carpet-sky-additions/1.21.4/fabric/licenses/)。
