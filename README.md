# Starbridge / 星航

在 **Minecraft Java 1.20.1 / Forge** 里，把高级火箭（Advanced Rocketry）的空间站变成你的飞船：在站上放一座舰桥，整座空间站就能飞往 Galacticraft、ExtraPlanets 和 GalaxySpace 的原世界。人和货物坐高级火箭的原版火箭，在空间站与星球地面之间往返。行星地形、地牢、Boss、钥匙和战利品由对应的原模组提供。

| 载具 | 用途 |
| --- | --- |
| 高级火箭的火箭 | 从地面到空间站，再从空间站到它环绕的星球 |
| 放了舰桥的空间站 | 在星图上的星球之间航行，方块、机器和站上的人一直留在太空 |
| Valkyrien Skies 飞船 | 只在星球表面飞行，不能进入太空 |

## 安装

> **空间站玩法还没有发布版。** 最新的预发布版 [v0.3.0-pre.5](https://github.com/Wayne1145/starbridge/releases/tag/v0.3.0-pre.5) 仍是旧玩法：把自己搭的船发射升空，整船降落。要玩本页介绍的内容，请从 `main` [自行构建](CONTRIBUTING.md)，或下载 [Build and test](https://github.com/Wayne1145/starbridge/actions/workflows/ci.yml) 最近一次成功运行附带的 `starbridge-0.3-dev`（需要登录 GitHub）。

1. 新建 Forge **47.4.28 / Java 17** 的实例。
2. 把星航主包、Retrofit **0.6.2-beta**、Valkyrien Skies 和 Kotlin for Forge 放进 `mods/`。
3. 把星航船坞附属、高级火箭、LibVulpes、Galacticraft 放进 `retrofit/mods/`。ExtraPlanets 和 GalaxySpace 可选，能同时安装。

客户端和服务器使用同一套文件。准确的文件名、目录和首次启动步骤见[安装说明](docs/install-original.md)，校验值见[版本清单](pack/original-spaceflight.lock.json)。

如果游戏里只有星航自己的几件物品，在主菜单点 **模组 → Starbridge / 星航 → 配置**，「首航安装检查」会指出缺哪个文件、该放在哪里。[缺少船坞时的提示](docs/images/flight-setup/missing-dock.png)

## 第一趟登月

1. **拿到航图终端。** 做出工作台后打开原版「进度」，按「星航 · 首次航行」的提示取得指南针，再合成航图终端。对着空气使用终端可以看图解和配方。[发射台俯视图](docs/images/first-yard-plan.png) · [塔架侧视图](docs/images/first-yard-elevation.png)
2. **造火箭。** 照图搭 3×3 发射台、六格塔架和火箭组装机，在台上搭好火箭，扫描后组装。供电、制作推进剂和加注都用高级火箭的原版做法。
3. **发射空间站。** 在空间站组装机里把空间站打包，把空间站和空间站芯片装进一枚无人火箭发射。空间站会出现在地球轨道上。
4. **登站装舰桥。** 另一枚火箭插上这块芯片，坐它登站。把舰桥放在站上，旁边放发电机或太阳能板，也可以接电缆。舰桥只接受供电，不能手持煤炭充能。[舰桥配方](docs/images/first-helm-recipe.png)
5. **飞往月球。** 右击舰桥打开星图，选 Galacticraft 月球，再选手动驾驶或自动巡航。[太空驾驶席](docs/images/orbital-helm.png)
6. **选降落点并入轨。** 接近月球后，在入轨仪上点选火箭降落点，勘测通过后点「进入轨道」。这时扣除航费，空间站进入月球轨道。
7. **下到月面。** 坐停在站上、插着本站芯片的火箭出发，它会降落在刚才选的位置。落地后可以用终端标记火箭位置，方便步行返回。[勘察图](docs/images/survey/surface-map.png)
8. **返航。** 坐火箭回到空间站，在星图上选母港。母港的降落点以世界出生点为中心选择。

等级更高的星球要先校准导航：手持相应等级的火箭图纸或火箭右击舰桥，或在星图里点「航线校准」。图纸会被用掉，火箭会绑定到这座舰桥。

## 航行规则

- **造价和速度。** 舰桥会逐块测量整座空间站。方块越多越耗能；高级火箭引擎（rocketmotor）越多，加速和极速越高；每个燃料罐（fueltank）降低 5% 能耗，最多 40%，同时让舰桥多存 250,000 FE。
- **能量。** 起航前要存够航费、返程储备和加减速用量，星图会列出每条航线的需求。能量超过舰桥容量时要加装燃料罐。
- **风险。** 部分航线有陨石带，速度低于 80 格/秒就不会受损。完整度归零时空间站会自动返航，站内物品不会丢失。推进故障会让推力减半，手持两个铁锭右击舰桥即可修复。在求救信标 60 格内停稳 5 秒，可以收到一批物资。
- **服务器开关。** `/gamerule starbridgeOrbitEvents false` 关闭上述事件；`/gamerule starbridgeNativeWarp false` 关闭高级火箭自带的跃迁监视器，只允许用舰桥移动空间站。
- **电脑和 AI。** 舰桥可以配对 CC:Tweaked 电脑，也可以授权本机的 MCP 服务，两者都是可选的。[使用方法](docs/mcp.md)

## 从旧版本升级

旧玩法里已经起飞的载人火箭和舱段航程，`0.3.x` 会继续帮你飞完，但不能再开始新的。**`0.4.0` 会移除这套旧流程**，升级到 `0.4.0` 之前，请先让所有旧飞船降落。

## 实测范围

**空间站玩法**在专用服务器上用全套原包飞过完整一圈（2026-12-27）。驾驶员是服务器里的模拟玩家，生存模式、没有管理员权限，但设为不受伤害。空间站从地球轨道依次飞往月球、母港和火星，每一站都坐同一枚原版火箭落到选定位置，再从原地发射回站。重启后空间站仍在火星轨道，降落点都在。[测试内容与运行方法](qa/station-voyage/README.md) · [测试报告](docs/test-report.md)

**还没有验证：** 图形客户端里的操作和画面、真人玩家、与 Valkyrien Skies 同时安装、用火箭把空间站发射上天，以及在星球上的供氧。

以下是旧玩法（整船升空、整船降落）的记录，不能用来证明空间站玩法：

- 两名无管理员权限的生存玩家在两个扩展同时启用时，乘高级火箭的原火箭抵达 Galacticraft 原月球。工程师用首领掉落的钥匙打开原宝箱，装船带回一枚命名牌，返程断线后重新登上原船。测试预置了船体、装备、能源、战斗药效和地牢位置。此前两次航程分别带回火药和小麦。[全扩展联飞](docs/original-radiation-verification.json) · [先前双人航程](docs/original-crew-verification.json)
- 单人新档验证了实际配方解锁、合成与首航界面。在另一个关闭作弊的存档，船长操作了供氧、近地推力和制动，随后第二套客户端成功加入局域网。[单人及联机记录](docs/first-flight-and-lan.json)
- 星图在两个扩展合装时识别到 41 个目的地，含地球。调查过的原世界包括月球、谷神星和金星，三处都已核对原 Boss、钥匙和宝箱。[原星图](docs/star-map-and-dock-verification.json) · [原世界与图纸](docs/original-worlds-production.json)
- 100、200、300 格长的窄船做过原机载货装配和发射测试。300 格样船为 300×7×6，共 6,629 个方块。真实载人小船在抵达时仍出现过明显卡顿。三艘预置船舱的 30 个连接巡航 1,200 刻时，平均 19.995 TPS。另一次测试中，1 个完整客户端和 29 个 Forge 协议连接同时在线，船长驾驶 100×7×6 的载货船往返原月球，85 颗钻石和 40 件炉内物品原数返港。这 85 秒平均为 19.39 TPS。后续两场 30 连接实测中，200×7×6 和 300×7×6 的载货船也通过了原月球往返，平均分别为 19.10 和 19.59 TPS。两场都只有一艘船航行。更宽船型、多舰并发和多日运行仍在验收。[两艘大船的往返与卡顿记录](docs/large-roundtrips-verification.json) · [原船往返与服务器延迟](docs/native-fleet-verification.json) · [三舰连接实测](docs/connected-fleet-verification.json) · [大船测量](docs/loaded-shipyard-verification.json) · [融合大纲与图形界面验收](docs/integration-plan.md)

## 构建与历史

使用 JDK 17 与仓库内的 Gradle wrapper。可用 `./gradlew test build` 构建现代主包。旧侧船坞的构建、验证和安装包复现见[开发指南](CONTRIBUTING.md)。项目通过 Serena 索引 Java，跨会话的进度、决定和原始验证入口保存在仓库内。[项目交接](AGENTS.md) · [变更记录](CHANGELOG.md)

0.2 物理原型、原创勘探维度和当时的诊断命令见[历史远征路线](docs/unbound-roadmap.md)、[原型装配说明](docs/assembly.md)和[历史测试](docs/expedition-verification.json)。星航原创代码及原创纹理遵循 GPL-3.0-only。安装清单列出各上游作者发布的依赖文件及下载来源。[许可证](LICENSE)
