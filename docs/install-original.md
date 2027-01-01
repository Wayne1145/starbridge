# 安装星航 0.3 开发版

在启动器里新建 **Minecraft Java 1.20.1、Forge 47.4.28、Java 17** 的实例。客户端和专服使用相同的一套文件。首次建服前准备好配置，进入游戏后，普通玩家用方块、按键和界面完成操作。

可以先在主菜单点「模组 → Starbridge / 星航 → 配置」。在「首航安装检查」点任一图标，可查看这个组件的用途、版本清单中的文件和安装目录。如果文件已经放入却显示「等待运行桥」，在组件页点「去检查 Retrofit 运行桥」，可以看见下一步和返回原组件的按钮。[运行桥尚未就绪的实机画面](images/flight-setup/waiting.png) 多人服两端分别核对。[只装主包时的组件图](images/flight-setup/main-only.png) · [船坞文件和目录](images/flight-setup/missing-dock.png)

| 新实例中的目录 | 放入的文件 |
| --- | --- |
| `mods/` | 本项目的 `starbridge-1.20.1-0.3.0-dev.jar`、Retrofit `0.6.2-beta`、Valkyrien Skies `2.4.11`、Kotlin for Forge `4.11.0` |
| `retrofit/mods/` | 本项目的 `starbridge-dock-1.7.10-0.3.0-dev.jar`、Advanced Rocketry `1.4.0-32`、LibVulpes `0.2.8-37`、Galacticraft `3.0.12.504` |
| `retrofit/mods/` | 要游玩两个扩展时，加入 ExtraPlanets `2.1.4` 与 GalaxySpace `1.2.15` |
| `mods/` | 需要游戏内电脑时，加入 CC:Tweaked `1.116.2` 的 Forge 发行包 |

从[版本清单](../pack/original-spaceflight.lock.json)里的作者发布页取得对应文件，清单也记录了各自的 SHA-256。此版 Galacticraft 已合并 Core、Planets 和 MicdoodleCore，每个文件只放一份。太空第三人称驾驶由星航提供，其设计参考 UnBound。初次装包可以按表里的组合开始。

**两个扩展一起使用时**，新实例在第一次启动前把[共存配置](../pack/config/ExtraPlanets.cfg)放入实例根目录的 `config/`。已有 `ExtraPlanets.cfg` 的实例请保留原文件，只合并模板中的两项设置。它们启用 GalaxySpace 天体兼容并让 GalaxySpace 提供火星空间站。单人、入服玩家、专服采用相同的配置。

Retrofit 首次启动需要准备 Minecraft 1.7.10 客户端和旧运行库。看到需要 1.7.10 的窗口时，允许下载，完成后退出并重新启动这个 **1.20.1 Forge** 实例。如果之前选了永不下载，进入「首航安装检查」，打开 Retrofit 卡片，点「重启时询问下载」，再重启并完成下载。也可以在退出游戏后将该实例 `retrofit/retrofit.properties` 中的 `download-files=never` 改为 `download-files=ask`。专服的缓存只包含服务器运行库，客户端还需要单独准备自己的文件。[Retrofit 作者的安装说明](https://github.com/Astryxx/Retrofit#using-it)

如果创造栏和 JEI 里都有星航，但找不到高级火箭和星际，在主菜单打开「模组 → 星航 → 配置」，核对运行桥和具体原包的状态。日志里如果出现 `1.7.10 mods are not loaded`，先完成运行库安装和重启，避免因重新复制 JAR 造成重复。使用 JEI 时沿用上述 Forge 47.4.28。PCL 旧实例的显示名称可能仍带原来的 Forge 版本。若为已有实例更新了 Forge 或 Java，请从托盘完全退出 PCL，再打开并启动该实例。若仍提示 Forge 版本过低，请新建 Forge 47.4.28 实例。安装检查显示各组件已载入后，可先建一个临时创造世界，在创造栏或 JEI 中搜索高级火箭的发射台，再打开自己的生存存档。

在独立服务器上，如果同意从 Mojang 和相关 Maven 仓库下载，请在该实例的 `retrofit/retrofit.properties` 中设 `download-files=yes`。等原模组载入后再创建或加入世界。生成过的地形会保留在存档中，首航测试建议用新存档。

**第一次拿到工作台后，在暂停菜单点「进度」，打开「星航 · 首次航行」。**

1. 第一次取得工作台时，打开原版「进度」，选择「星航 · 首次航行」。把鼠标移到指南针图标上查看下一步。取得指南针后，在工作台配方书合成「航图终端」，手持终端对着空气按使用键打开「首次航行」。「舰桥配方」会画出当前世界的合成九宫格。[取得指南针前的进度页](images/first-steps/before-compass.png) · [终端使用键提示](images/first-steps/using-the-slate.png)
2. **搭发射台和火箭。** 点「造船从这里开始」。在「俯视」看 3×3 示例平台和两侧设备，在「侧视」看六格塔架以及高出平台一格的组装机。想知道零件怎么做，点「材料与配方」，再点塔架或它的原料查看实际配方。点「车间配方」选小型压板器，再点「压板器摆法」。侧视图可以预览拉杆通电前后的锡块和产物。车间上排可点开电弧炉、轧机和精密装配机的配方，再打开原结构图。电弧炉控制器需要下界砖。原控制电路可先在工作台制作。在电弧炉结构图翻到顶层并点供电口，可查看煤、发电机与供电口的接法。[压板器摆法](images/materials/press-diagram-off.png) · [通电与产物](images/materials/press-diagram-on.png) · [塔架配方](images/materials/tower.png) · [俯视图](images/first-yard-plan.png) · [侧视图](images/first-yard-elevation.png)

   在材料页点导航电脑，再点跟踪芯片或钛板。终端会显示当前服务器登记的加工机、原料、每批产量、耗时和功率。可以再点原料和设备图标查看它们的配方。点「结构摆法」逐层查看精密装配机或轧机，橙色叉号表示必须留空的格子。查看钛锭或钢锭时，「原机器配方」能从普通炉子或材料转换切到电弧炉，随后可以查看电弧炉的五层结构。随后点「返回上一级材料」回到导航电脑。[钛锭加工](images/materials/machine-titanium-ingot.png) · [电弧炉底层](images/materials/machine-arc-layout.png)
3. **供电、加注、组装。** 将原燃煤发电机紧贴组装机，右击发电机投煤，扫描通过后组装。需要制作推进剂时，打开「首次航行」→「起飞补给」→「火箭加注」→「制作火箭推进剂」。可查看电解机、化学反应器每批的原配方。点「结构摆法」从底层往上翻，选择格子可以看部件、接口方向和方块配方，也可查原全息投影仪的配方。[反应器上层](images/fuel/assembly-reactor-upper.png) · [电解机底层](images/fuel/assembly-electrolyser-lower.png) 点「流体口装桶」，依次看供水、取气、送气、取推进剂四张图。上格放入图里的桶，下格取走成品。两台机器供电后，还要在各自的原控制器中点开电源。加注和发射都用高级火箭的原版做法。[取推进剂图](images/fuel/bucket-guide-fuel.png) · [原机产出的桶](images/fuel/fuel-bucket.png) · [供电图](images/supplies/generator.png)
4. **发射空间站，装上舰桥。** 在空间站组装机里把空间站打包，把空间站和空间站芯片装进一枚无人火箭发射。另一枚火箭插上这块芯片，坐它登站。把舰桥放在站上，旁边放发电机或太阳能板，也可以接电缆，再用终端右击舰桥绑定。舰桥放在地面上时只能驾驶地表飞船，不能去别的星球。
5. **准备月面装备。** 在舰桥星图选「月球」，点「月面出舱装备」→「打开氧气装备栏」。把面罩、供氧设备和两只满氧气瓶拖进自己的原装备槽。其他人可对着空气使用未绑定终端，从「首次航行」打开自己的装备栏。启用 GalaxySpace 月面辐射时，实测成功的组合还包括四件 GalaxySpace 太空服，每件在高级火箭化学反应器中用一颗钻石做气密处理。月面装备页会显示已穿戴的密封件数，悬停在任一装备格可看它需要穿上还是重新密封。[舰桥上的装备按钮](images/equipment/helm.png) · [普通船员的入口](images/equipment/crew-guide.png) · [原装备栏](images/equipment/original-slots.png) · [GalaxySpace 防护装备](images/moon-equipment.png)
6. **驾驶空间站去月球。** 从星图选择手动驾驶或自动巡航。接近月球后停下，在入轨仪上点选火箭降落点，勘测通过后点「进入轨道」。空间站进入月球轨道，站上的方块和人都留在太空。这一步选的是火箭落地的位置，空间站本身不降落。
7. **坐火箭下到月面。** 坐停在站上、插着本站芯片的火箭出发，它会降落在刚才选的位置。

   落地后手持航图终端标记火箭的位置。野外可按住潜行键再按使用键开图。点「放大」看清脚边的坡，32 格图幅里的一格对应一列方块。亮线两侧相差至少两格，把鼠标移到格子上可以读到高度。[逐格看月面](images/survey/walking-detail.png) 点「地貌图例」能比较洼地和竖井。在坑沿对准岩壁再打开「坑沿观察」，可看到准星所指方块的原模组名称、图标和距离。先在洞口确认能看到连续的砖墙与通道，再标记脚下的位置。[对照月面草皮](images/survey/sight-rock.png) · [辨认地牢砖](images/survey/sight-brick.png) 关图后手持终端能看到回程方向和距离，切换到工具会收起指针。[步行返船指针](images/survey/walking-bearing.png) · [勘察图](images/survey/surface-map.png)
   几枚火箭共用一座空间站时，给每枚火箭在站上放一块高级火箭的停靠台（英文名 Landing Pad），再按住潜行键右键火箭，在它的界面里选好自己的停靠台。没有选的火箭都会停回空间站中心，可能叠在一起。
8. **返航。** 坐火箭回到空间站，在星图上选母港，用同样的方法选降落点并入轨，再坐火箭回地面。

以上截图有一部分摄于旧玩法，画面里的「登船」「开始降落」等按钮已经改变，零件摆法和机器配方仍然适用。

选装 CC:Tweaked 后，将电脑接到舰桥并开机。船主打开「舰船系统」，点显示器图标上的「配对 #…」即可选中它，点「解除」可收回权限。用「授权 AI 操控」单独允许已启用的 MCP 服务控制飞船。普通手动驾驶和星图上的自动巡航都可以直接使用。[配对后的舰桥](images/devices/paired.png)

加工第一批锡板时，可以把 Galacticraft 原锡矿放在熔炉里烧成锡锭。在工作台九格各放一个锡锭，取出 LibVulpes 原锡块，将它放在黑曜石和原压板器之间，再接通拉杆。在摆法图里直接点中间带箭头的锡块，即可看本服工作台的九个原料格。预览通电后锡块已消耗，此时点下方的「锡块配方」也能查看，再点「返回压板器摆法」继续。如果点配方后九格仍为空，可以照图逐格放置。[可点选的锡块](images/materials/press-tin-icon.png) · [终端内的锡块配方](images/materials/press-tin-recipe.png) · [双人生存档的锡块工作台](images/materials/survival-tin-workbench.png)

在舰桥星图点选等级较高的行星，再点「航线校准」。每行都显示真实物品、所需等级、来源和背包状态。点「待取得」可看线索。带着图纸或成品火箭靠近舰桥或登船，点亮起的物品，校准后点「返回所选航线」。例如谷神星的原地牢宝箱可能给出 ExtraPlanets 四级火箭图纸，可用它校准前往 GalaxySpace 金星的舰桥。[火星校准界面](images/navigation-calibration/navigation-proof-options.png) · [校准后的舰桥](images/navigation-calibration/navigation-proof-learned.png)
