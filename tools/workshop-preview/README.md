# 工业设备离线造型预览

## 接口布局改良样图

打开 [六机对照页](compare/index.html) 同步旋转、缩放两版模型。点“接电面”查看电力位置，点“红石面”查看控制面。页面底部可分别保存四张 1600 × 1950 的 PNG 图。左图以 `1d8e657` 的六台试制机为基准，右图是改良版，均使用离线接口示意。两边采用相同的取景范围和光照。

在仓库根目录执行 `node tools/workshop-preview/compare/pack.mjs`，可检查六台模型的接口占格并生成单文件 `run/art-preview/ia-07-layout/index.html`。本机已提供 `@napi-rs/canvas` 时，追加 `--boards` 可在同一目录生成四张图。改良部件见 [compare/layout.js](compare/layout.js)，机位见 [compare/boards.js](compare/boards.js)。游戏模型与右侧改良稿共用供料泵、弯管和面板位置。

## 原试制方案

直接打开本目录的 [index.html](index.html) 即可在项目内使用。需要把预览复制到其他电脑时，在仓库根目录执行 `node tools/workshop-preview/pack.mjs`，将生成的 `run/art-preview/ia-06-concept/index.html` 单独带走即可。脚本仅重建此 HTML。打包使用 Node 内置模块，浏览器通过本地文件加载，不需要服务器或网络。

- 拖动旋转，滚轮缩放，按住 Shift 或鼠标右键拖动平移。双击画布复位。左右方向键切换设备。
- “现版对照”在左侧显示原先归档的游戏截图，右侧是可旋转的新方案。两侧的投影和光照不同。“素模”可以关闭新方案的材质。
- “部件”可点选名称放大。“接口与分槽”可点选物料口切换视角。两种反应釜和编织机另有试投按钮，模拟来料按种类分槽。示例只计算槽位与数量，未模拟配方消耗、温度、管网传输或游戏刻。
- 试制反应釜将三个流体入口合并成一个，保留流体出口、物品入口和物品出口。外部管网仍需要能轮流送入不同原料。压缩机的制冷剂维护口兼作停机回收口。热交换机独立保留冷媒进出管路。

几何与部件位置在 [parts.js](parts.js)，像素材质与正交渲染在 [render.js](render.js)，交互和示例分槽在 [viewer.js](viewer.js)。试制结构见[试验场使用说明](../showcase/README.md)和[实机改进记录](../../docs/验证/工业多方块改进记录.md)。

离线页面使用简化接口示意安装位置。导出器保留这些接口的碰撞，跳过标为 `native` 的表面。客户端通过 [WorkshopFittings](../../src/main/java/com/immersiveaeronautics/client/WorkshopFittings.java) 从本机沉浸工程的发酵机模型读取流体接口、接电面和红石控制面。流体口以整格机壳为底，法兰与边框齐平，色标嵌进上框的 6 × 3.5 像素槽。升级沉浸工程后要复核发酵机的局部坐标、色标范围和部件面数。若资源包替换模型导致部件匹配失败，日志会记录警告，对应位置改用沉浸工程的平面贴图。

传送带使用图集中的静态 `immersiveengineering:block/conveyor/off`。客户端固定带面边缘，按工作刻循环移动纹理，每刻推进 ¼ 个模型像素。纱线和布面共用机器的工作时间。导出时会检查流体口的 16 × 16 完整支撑面和遮挡、纹理滚动范围、活动分组及传送带周期。改动后还要在游戏中检查接管前后、运行和停机画面。

## 生成试制资源

使用 Node.js 24，在仓库根目录执行以下命令。两条命令都可追加 `--check` 校验现有文件。游戏运行时直接读取生成的资源。

```powershell
node tools/workshop-preview/export.mjs
node scripts/generate-industrial-templates.mjs --workshop
```

[layouts.mjs](layouts.mjs) 按从下到上的顺序列出各层，每层从后往前读。材料符号沿用[模板生成器](../../scripts/generate-industrial-templates.mjs)。导出器核对碰撞占格、传送带通道、接口材料和外侧净空。`workshop_layout_*` 的接口从模型导出到 `ia_workshop/ports.json.gz`，客户端和服务端共用。红石面决定装配触发格。传动轴移动时同步检查 `WorkshopGeometry` 的旋转中心。旧试制模板及几何仍供已有存档使用。
