#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
generate-textures.py — 沉浸航空学 (Immersive Aeronautics) 原创贴图生成器

生成自有贴图及运行时调色表。金属物品引用 IE 的模型材质，矿石由原版图集换色，密封件、纤维、衬层和桶见 generate-item-sprites.mjs。

风格依据（对 IE 12.4.2-194 贴图的离线统计，结论见 docs/调研/沉浸工程.md）：

  * 金属一律纯中性灰（R=G=B），不用蓝调钢色。实测区间：
      sheetmetal_steel  #3E–#5C   mean 75.6  sd  8.9  25 色
      sheetmetal_iron   #9B–#D1   mean 178   sd 22.0  46 色
      storage_steel     #41–#5F   mean 83.0  sd 12.7  42 色
      heavy_engineering 框 #34–#42
  * 表面带逐像素抖动噪声（sd≈9–13），不用大块纯色填充。
  * sheetmetal 是 4 px 周期的竖向压型，四角各一颗单像素铆钉（落在压型棱上）。
  * storage 是暗边 + 噪声面板 + 四角 2x1 铆钉对（#69 / #87）。
  * 工程块是 3 px 深色框 + 不对称的机械细节 + 黄铜 / 青 / 红强调色，不放居中图标。
  * 玻璃是整幅半透明（panzerglass 实测 #383636 @ alpha≈93），不带实心框。
  * 锭是 3/4 透视的斜条（上亮下暗），板是菱形，粉是无描边的柔和堆。
  * 设备方块用 minecraft:block/cube + front / side / top 独立贴图，让 facing 生效。

用法:
    python scripts/generate-textures.py

输出:
    src/main/resources/assets/immersive_aeronautics/textures/**.png
    run/art-preview/ia_textures_sheet.png   (8x 放大的联系表，带文件名标签)
"""

from __future__ import annotations

import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

# --------------------------------------------------------------------------
# 路径
# --------------------------------------------------------------------------
ROOT = Path(__file__).resolve().parents[1]
TEX_ROOT = ROOT / "src" / "main" / "resources" / "assets" / "immersive_aeronautics" / "textures"
PREVIEW_DIR = ROOT / "run" / "art-preview"
SHEET_NAME = "ia_textures_sheet.png"
SCALE = 8


# --------------------------------------------------------------------------
# 调色板
# --------------------------------------------------------------------------
def h(hexs: str, a: int = 255):
    s = hexs.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def g(v: int, a: int = 255):
    """中性灰。IE 的金属贴图 R=G=B，这是与旧版蓝调钢色最大的差别。"""
    v = max(0, min(255, int(v)))
    return (v, v, v, a)


# --- IE 实测中性灰（数值取自 12.4.2-194 贴图统计）---
STEEL_D, STEEL, STEEL_M, STEEL_L = 62, 74, 84, 92      # #3E #4A #54 #5C
IRON_D, IRON, IRON_L = 155, 199, 209                    # #9B #C7 #D1
FRAME_D, FRAME = 52, 63                                 # #34 #3F  heavy_engineering 框
LFRAME_D, LFRAME = 86, 102                              # #56 #66  light_engineering 框
RIVET, RIVET_H = 105, 135                               # #69 #87
DARK = 30                                               # 凹槽 / 阴影

# --- IE 实测强调色 ---
BRASS_D, BRASS, BRASS_L = h("#986F32"), h("#C18D3F"), h("#D99F47")
CYAN_D, CYAN, CYAN_L = h("#00779E"), h("#00A6D9"), h("#BDEEEE")
RED_D, RED, RED_L = h("#860000"), h("#C90000"), h("#FF0000")
COPPER_D, COPPER, COPPER_L = h("#683828"), h("#A05942"), h("#C26D51")
GREEN_D, GREEN, GREEN_L = h("#1E5C36"), h("#2E8B52"), h("#74D68E")


# --------------------------------------------------------------------------
# 确定性抖动噪声
# --------------------------------------------------------------------------
def _hash(x: int, y: int, seed: int = 0) -> int:
    n = (x * 374761393 + y * 668265263 + seed * 362437) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFF


def jit(v: int, x: int, y: int, amp: int = 4, seed: int = 0) -> int:
    """IE 贴图的逐像素抖动：把平涂打散成 sd≈9–13 的噪声面。"""
    return v + (_hash(x, y, seed) % (2 * amp + 1)) - amp


def _jitter_color(c, x: int, y: int, amp: int = 5, seed: int = 0):
    """对任意颜色做等量抖动，保持色相不变。"""
    d = (_hash(x, y, seed) % (2 * amp + 1)) - amp
    return (max(0, min(255, c[0] + d)),
            max(0, min(255, c[1] + d)),
            max(0, min(255, c[2] + d)),
            c[3] if len(c) > 3 else 255)


# --------------------------------------------------------------------------
# 画布
# --------------------------------------------------------------------------
class Canvas:
    def __init__(self, w: int = 16, hgt: int = 16, fill=(0, 0, 0, 0)):
        self.w = w
        self.h = hgt
        self.d = [[tuple(fill) for _ in range(w)] for _ in range(hgt)]

    # -- 基础 --
    def px(self, x: int, y: int, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.d[y][x] = tuple(c)

    def get(self, x: int, y: int):
        if 0 <= x < self.w and 0 <= y < self.h:
            return self.d[y][x]
        return (0, 0, 0, 0)

    def rect(self, x0: int, y0: int, x1: int, y1: int, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.px(x, y, c)

    def hline(self, x0: int, x1: int, y: int, c):
        self.rect(x0, y, x1, y, c)

    def vline(self, x: int, y0: int, y1: int, c):
        self.rect(x, y0, x, y1, c)

    def fill_mask(self, mask, c):
        for (x, y) in mask:
            self.px(x, y, c)

    def image(self) -> Image.Image:
        im = Image.new("RGBA", (self.w, self.h))
        im.putdata([p for row in self.d for p in row])
        return im


def disc_mask(cx: float, cy: float, r: float, w: int = 16, hgt: int = 16):
    out = set()
    for y in range(hgt):
        for x in range(w):
            if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                out.add((x, y))
    return out


def edge_of(mask):
    """遮罩的轮廓像素（上下左右至少一格不在遮罩内）。"""
    return {(x, y) for (x, y) in mask
            if any((x + dx, y + dy) not in mask
                   for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))}


# --------------------------------------------------------------------------
# IE 基础语汇
# --------------------------------------------------------------------------
def noisy_fill(c: Canvas, v: int, amp: int = 5, seed: int = 0):
    for y in range(c.h):
        for x in range(c.w):
            c.px(x, y, g(jit(v, x, y, amp, seed)))


def ie_sheetmetal(c: Canvas, base: int, seed: int = 0, amp: int = 5):
    """IE sheetmetal：4 px 周期竖向压型 + 落在棱上的四颗单像素铆钉。"""
    for y in range(16):
        for x in range(16):
            m = x % 4
            if m == 0:
                v = base - 12          # 沟
            elif m == 1:
                v = base               # 棱
            elif m == 2:
                v = base + 10          # 受光面
            else:
                v = base + 5
            c.px(x, y, g(jit(v, x, y, amp, seed)))
    for (rx, ry) in ((2, 3), (14, 3), (2, 14), (14, 14)):
        c.px(rx, ry, g(RIVET))


def ie_storage(c: Canvas, base: int, seed: int = 0, amp: int = 5, rivets: bool = True):
    """IE storage：暗边 + 噪声面板 + 四角 2x1 铆钉对。"""
    for y in range(16):
        for x in range(16):
            border = x in (0, 15) or y in (0, 15)
            v = base - 16 if border else base + 6
            c.px(x, y, g(jit(v, x, y, amp, seed)))
    if rivets:
        for (rx, ry) in ((2, 2), (12, 2), (2, 12), (12, 12)):
            c.px(rx, ry, g(RIVET))
            c.px(rx + 1, ry, g(RIVET_H))


def ie_eng_frame(c: Canvas, frame: int = FRAME, frame_d: int = FRAME_D,
                 w: int = 3, seed: int = 0):
    """IE 工程块：3 px 深色框 + 四角压暗 + 上下铆钉，内部留给机械细节。"""
    for y in range(16):
        for x in range(16):
            if w <= x <= 15 - w and w <= y <= 15 - w:
                continue
            edge = x in (0, 15) or y in (0, 15)
            c.px(x, y, g(jit(frame_d if edge else frame, x, y, 3, seed)))
    for (x, y) in ((0, 0), (15, 0), (0, 15), (15, 15)):
        c.px(x, y, g(DARK))
    for (rx, ry) in ((3, 2), (12, 2), (3, 13), (12, 13)):
        c.px(rx, ry, g(RIVET))
        c.px(rx + 1, ry, g(RIVET_H))


def recess(c: Canvas, x0: int, y0: int, x1: int, y1: int, v: int = DARK, seed: int = 0):
    """凹槽：IE 设备上大量使用的深色内陷区。"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            c.px(x, y, g(jit(v, x, y, 3, seed)))


def brass_block(c: Canvas, x0: int, y0: int, x1: int, y1: int):
    """黄铜面板：IE 工程块的标志性强调色块。"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            c.px(x, y, BRASS)
    c.hline(x0, x1, y0, BRASS_L)
    c.vline(x0, y0, y1, BRASS_L)
    c.hline(x0, x1, y1, BRASS_D)
    c.vline(x1, y0, y1, BRASS_D)


def copper_ribs(c: Canvas, x0: int, y0: int, x1: int, y1: int, period: int = 2):
    """铜线圈肋：IE dynamo_side 的竖向铜条。"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            m = (x - x0) % period
            c.px(x, y, COPPER_L if m == 0 else (COPPER if m == 1 else COPPER_D))


def concentric(c: Canvas, cx: int, cy: int, rings, v_hi: int, v_lo: int):
    """同心方框：IE dynamo_top / barrel_up 的顶面语汇。"""
    for i, r in enumerate(rings):
        col = g(v_hi if i % 2 == 0 else v_lo)
        c.hline(cx - r, cx + r, cy - r, col)
        c.hline(cx - r, cx + r, cy + r, col)
        c.vline(cx - r, cy - r, cy + r, col)
        c.vline(cx + r, cy - r, cy + r, col)


# ==========================================================================
# 方块 —— 材料
# ==========================================================================
def t_engineering_plastic():
    """工程塑料：浅色噪声面板 + 横向接缝。聚合物不带铆钉。"""
    c = Canvas()
    base = 214
    for y in range(16):
        for x in range(16):
            v = base
            if x in (0, 15) or y in (0, 15):
                v = base - 30
            elif x in (1, 14) or y in (1, 14):
                v = base + 10
            c.px(x, y, g(jit(v, x, y, 4, 11)))
    for x in range(2, 14):
        c.px(x, 7, g(188))
        c.px(x, 8, g(232))
    return c


def t_ptfe():
    """PTFE：比工程塑料更白更平，只留一小块镜面高光。"""
    c = Canvas()
    base = 232
    for y in range(16):
        for x in range(16):
            v = base
            if x in (0, 15) or y in (0, 15):
                v = base - 26
            elif x in (1, 14) or y in (1, 14):
                v = base + 8
            c.px(x, y, g(jit(v, x, y, 3, 23)))
    for (x, y) in ((5, 5), (6, 5), (5, 6), (6, 6)):
        c.px(x, y, g(255))
    for (x, y) in ((7, 5), (5, 7), (10, 10)):
        c.px(x, y, g(246))
    return c


def t_sheetmetal_aerospace_alloy():
    """强化合金板：IE sheetmetal 语汇。IE 钢实测 mean 75.6，合金取略亮一档。"""
    c = Canvas()
    ie_sheetmetal(c, base=96, seed=31)
    return c


def t_cabin_wall():
    """航空舱壁：IE storage 面板 + 一道横向加强带。"""
    c = Canvas()
    ie_storage(c, base=112, seed=41)
    for x in range(1, 15):
        c.px(x, 7, g(84))
        c.px(x, 8, g(138))
    for (rx, ry) in ((2, 7), (13, 7)):
        c.px(rx, ry, g(RIVET_H))
    return c


def t_reinforced_aviation_glass():
    """航空强化玻璃：整幅均匀半透明（对齐 IE panzerglass 的 #383636 @ alpha≈93）。
    IE 的玻璃没有高光条纹，这里只留极淡的一抹，避免在方块阵列里形成显眼的斜纹。"""
    c = Canvas()
    for y in range(16):
        for x in range(16):
            a = 94 + (_hash(x, y, 53) % 7) - 3
            c.px(x, y, (56, 56, 56, a))
    for i in range(6, 10):
        c.px(i, 15 - i, (120, 120, 120, 108))
    return c


def t_fluid_input():
    """One-block inlet: blue square above a recessed opening, rivets on all corners."""
    c = Canvas()
    ie_storage(c, base=106, seed=91, rivets=False)
    for x in (2, 12):
        for y in (2, 12):
            c.rect(x, y, x + 1, y + 1, g(52))
            c.px(x, y, g(163))
            c.px(x + 1, y, g(121))
            c.px(x, y + 1, g(93))
    c.rect(3, 4, 12, 12, g(74))
    c.rect(4, 5, 11, 11, g(136))
    c.hline(4, 11, 5, g(86))
    c.vline(11, 5, 11, g(81))
    c.rect(5, 6, 10, 10, g(10))
    c.hline(5, 10, 6, g(3))
    c.rect(6, 1, 9, 4, g(65))
    c.px(7, 2, h("#2760AD"))
    c.px(8, 2, h("#4488DE"))
    c.px(7, 3, h("#417FCA"))
    c.px(8, 3, h("#65A5F8"))
    return c


def t_alloy_fence():
    c = Canvas()
    for y in range(16):
        for x in range(16):
            v = [64, 104, 85, 69][(x + 2) % 4]
            if y in (3, 9, 15):
                v -= 19
            if y in (0, 6, 12):
                v += 16
            v = jit(v, x, y, 6, 92)
            c.px(x, y, (v-3, v, v+4, 255))
    for y in (1, 7, 13):
        c.px(7, y, g(145))
        c.px(8, y, g(52))
    return c


def t_formed_part():
    """成型件占位贴图。方块是 RenderShape.INVISIBLE，贴图只为让模型烘焙不报缺失。"""
    c = Canvas()
    ie_storage(c, base=96, seed=67)
    return c


def t_seat():
    """舱内座椅：深色皮革 + 缝线。由 SeatGeometry 当作方块图集精灵使用。"""
    c = Canvas()
    base = 46
    for y in range(16):
        for x in range(16):
            v = base
            if x in (0, 15) or y in (0, 15):
                v = 22
            elif x in (1, 14) or y in (1, 14):
                v = base + 10
            c.px(x, y, g(jit(v, x, y, 3, 71)))
    stitch = h("#8A7658")
    for i in range(3, 13):
        if i % 2 == 0:
            c.px(i, 3, stitch)
            c.px(i, 12, stitch)
            c.px(3, i, stitch)
            c.px(12, i, stitch)
    c.hline(2, 13, 8, g(30))
    return c


# ==========================================================================
# 方块 —— 工程块（IE：3 px 框 + 不对称机械细节 + 黄铜 / 青 / 红）
# ==========================================================================
def t_aviation_engineering():
    """航空工程块：IE heavy_engineering 语汇。左侧黄铜面板带青色指示，右侧管路。"""
    c = Canvas()
    ie_eng_frame(c, seed=101)
    recess(c, 3, 3, 12, 12, v=40, seed=102)
    # 左：黄铜面板 + 青色指示灯（IE 工程块的标志组合）
    brass_block(c, 3, 7, 7, 11)
    c.rect(4, 8, 6, 10, CYAN)
    c.px(4, 8, CYAN_L)
    c.px(6, 10, CYAN_D)
    # 右上：管路
    c.hline(8, 12, 4, g(132))
    c.hline(8, 12, 5, g(88))
    c.vline(9, 4, 6, g(132))
    c.vline(10, 4, 6, g(88))
    # 右下：散热格栅
    for y in (8, 10):
        c.hline(9, 12, y, g(120))
    c.hline(9, 12, 9, g(58))
    c.hline(9, 12, 11, g(58))
    # 左上：凹槽
    recess(c, 4, 4, 7, 5, v=18, seed=103)
    return c


def t_aviation_rs_engineering():
    """航空红石工程块：IE redstone_engineering 语汇，纯红走线。"""
    c = Canvas()
    ie_eng_frame(c, frame=LFRAME, frame_d=LFRAME_D, seed=111)
    recess(c, 3, 3, 12, 12, v=58, seed=112)
    # 红色走线：外环 + 中心方块（IE redstone_engineering 的八角环）
    for (x, y) in ((5, 4), (6, 4), (7, 4), (8, 4), (9, 4), (10, 4),
                   (4, 5), (4, 6), (4, 7), (4, 8), (4, 9), (4, 10),
                   (11, 5), (11, 6), (11, 7), (11, 8), (11, 9), (11, 10),
                   (5, 11), (6, 11), (7, 11), (8, 11), (9, 11), (10, 11)):
        c.px(x, y, RED)
    for (x, y) in ((5, 4), (4, 5), (11, 5), (5, 11), (10, 11), (11, 10)):
        c.px(x, y, RED_L)
    for (x, y) in ((10, 4), (4, 10), (11, 10), (10, 11)):
        c.px(x, y, RED_D)
    c.rect(7, 7, 8, 8, RED)
    c.px(7, 7, RED_L)
    c.px(8, 8, RED_D)
    # 引出线
    c.vline(7, 5, 6, RED_D)
    c.hline(9, 10, 7, RED_D)
    return c


def t_engine_block():
    """高温发动机方块：燃烧室 + 活塞，非对称布置。"""
    c = Canvas()
    ie_eng_frame(c, seed=121)
    recess(c, 3, 3, 12, 12, v=38, seed=122)
    # 缸套
    c.vline(3, 3, 12, g(128))
    c.vline(12, 3, 12, g(78))
    # 燃烧室
    c.rect(4, 3, 11, 6, COPPER_D)
    c.rect(4, 4, 11, 6, COPPER)
    c.rect(5, 4, 10, 5, h("#E8A24A"))
    c.rect(6, 5, 9, 5, h("#FFE08A"))
    c.hline(4, 11, 6, COPPER_D)
    # 活塞
    c.rect(4, 7, 11, 11, g(150))
    c.hline(4, 11, 7, g(186))
    c.hline(4, 11, 8, g(96))
    c.hline(4, 11, 10, g(96))
    c.hline(4, 11, 11, g(120))
    c.vline(4, 7, 11, g(176))
    c.vline(11, 7, 11, g(110))
    # 连杆
    c.rect(7, 12, 8, 13, g(120))
    c.px(7, 12, g(150))
    return c


def t_gas_nozzle():
    """燃气喷嘴：IE dynamo_front 语汇（黑色喷口 + 铜色角件）。"""
    c = Canvas()
    ie_eng_frame(c, seed=131)
    recess(c, 3, 3, 12, 12, v=44, seed=132)
    # 四角铜件
    for (x0, y0) in ((3, 3), (10, 3), (3, 10), (10, 10)):
        c.rect(x0, y0, x0 + 2, y0 + 2, COPPER)
        c.px(x0, y0, COPPER_L)
        c.px(x0 + 2, y0 + 2, COPPER_D)
    # 喷口
    c.fill_mask(disc_mask(7.5, 7.5, 3.4), g(0))
    c.fill_mask(disc_mask(7.5, 7.5, 2.2), COPPER_D)
    c.fill_mask(disc_mask(7.5, 7.5, 1.2), g(0))
    for (x, y) in ((6, 6), (5, 6)):
        c.px(x, y, COPPER_L)
    return c


# ==========================================================================
# 机器方块 —— 六面独立贴图（IE dynamo 式：front / side / top）
# ==========================================================================
def _tank_side():
    c = Canvas()
    ie_storage(c, base=118, seed=201)
    # 保温箍带
    for y0 in (4, 10):
        c.hline(1, 14, y0, g(76))
        c.hline(1, 14, y0 + 1, g(52))
        for x in (3, 12):
            c.px(x, y0, g(RIVET_H))
    return c


def _tank_front():
    c = Canvas()
    ie_storage(c, base=118, seed=202)
    # 液位计
    c.rect(6, 4, 9, 11, g(40))
    c.rect(7, 5, 8, 10, CYAN)
    c.hline(7, 8, 5, CYAN_L)
    c.hline(7, 8, 10, CYAN_D)
    # 接口
    brass_block(c, 3, 8, 4, 11)
    brass_block(c, 11, 8, 12, 11)
    return c


def _tank_top():
    c = Canvas()
    ie_storage(c, base=118, seed=203)
    concentric(c, 7, 7, (5, 4, 2), 150, 96)
    c.rect(7, 7, 8, 8, g(60))
    return c


def _compressor_front():
    c = Canvas()
    ie_eng_frame(c, seed=211)
    recess(c, 3, 3, 12, 12, v=42, seed=212)
    # 进气口：黑圆 + 四角铜件（IE dynamo_front）
    for (x0, y0) in ((3, 3), (10, 3), (3, 10), (10, 10)):
        c.rect(x0, y0, x0 + 2, y0 + 2, COPPER)
        c.px(x0, y0, COPPER_L)
        c.px(x0 + 2, y0 + 2, COPPER_D)
    c.fill_mask(disc_mask(7.5, 7.5, 3.2), g(0))
    c.fill_mask(disc_mask(7.5, 7.5, 1.6), g(52))
    return c


def _compressor_side():
    c = Canvas()
    ie_eng_frame(c, seed=213)
    recess(c, 3, 3, 12, 12, v=42, seed=214)
    copper_ribs(c, 4, 4, 11, 11, period=2)
    c.hline(4, 11, 4, COPPER_L)
    c.hline(4, 11, 11, COPPER_D)
    return c


def _compressor_top():
    c = Canvas()
    ie_eng_frame(c, seed=215)
    recess(c, 3, 3, 12, 12, v=48, seed=216)
    concentric(c, 7, 7, (4, 3, 1), 128, 84)
    return c


def _hex_front():
    c = Canvas()
    ie_eng_frame(c, seed=221)
    # 翅片凹槽（IE radiator 实测 inner=28：几乎全黑的深槽 + 极暗的翅片）
    recess(c, 3, 3, 12, 12, v=20, seed=222)
    for y in range(4, 12, 2):
        c.hline(4, 11, y, g(52))
        c.hline(4, 11, y + 1, g(26))
    return c


def _hex_side():
    c = Canvas()
    ie_eng_frame(c, seed=223)
    recess(c, 3, 3, 12, 12, v=42, seed=224)
    # 换热管：左热右冷
    c.rect(3, 6, 12, 7, COPPER)
    for x in range(3, 7):
        c.px(x, 6, COPPER_L)
        c.px(x, 7, COPPER_D)
    for x in range(9, 13):
        c.px(x, 6, CYAN)
        c.px(x, 7, CYAN_D)
    for x in range(7, 9):
        c.px(x, 6, BRASS_L)
        c.px(x, 7, BRASS_D)
    # 管卡
    for x in (5, 10):
        c.vline(x, 5, 8, g(120))
    return c


def _hex_top():
    c = Canvas()
    ie_eng_frame(c, seed=225)
    recess(c, 3, 3, 12, 12, v=48, seed=226)
    brass_block(c, 6, 6, 9, 9)
    c.rect(7, 7, 8, 8, g(0))
    return c


def _reactor_front():
    c = Canvas()
    ie_eng_frame(c, seed=231)
    recess(c, 3, 3, 12, 12, v=40, seed=232)
    # 观察窗
    c.rect(4, 4, 11, 11, g(132))
    c.vline(4, 4, 11, g(168))
    c.vline(11, 4, 11, g(92))
    c.hline(4, 11, 11, g(92))
    c.rect(5, 5, 10, 10, g(0))
    c.rect(5, 7, 10, 10, GREEN)
    c.hline(5, 10, 7, GREEN_L)
    c.hline(5, 10, 10, GREEN_D)
    for (x, y) in ((6, 9), (9, 8), (7, 10)):
        c.px(x, y, GREEN_L)
    # 搅拌轴
    c.vline(7, 5, 8, g(120))
    c.hline(6, 8, 9, g(150))
    return c


def _reactor_side():
    c = Canvas()
    ie_storage(c, base=104, seed=233)
    # 釜壁箍带
    for y0 in (3, 8, 12):
        c.hline(1, 14, y0, g(140))
        c.hline(1, 14, y0 + 1, g(70))
    # 衬层标记
    c.rect(6, 5, 9, 6, GREEN_D)
    c.hline(6, 9, 5, GREEN)
    return c


def _reactor_top():
    c = Canvas()
    ie_eng_frame(c, seed=234)
    recess(c, 3, 3, 12, 12, v=48, seed=235)
    concentric(c, 7, 7, (4, 2), 132, 88)
    c.rect(6, 6, 9, 9, COPPER)
    c.px(6, 6, COPPER_L)
    c.px(9, 9, COPPER_D)
    return c


def _craft_front():
    """飞船主控正面：控制台。屏幕 + 按钮，不放居中图标。"""
    c = Canvas()
    ie_eng_frame(c, frame=LFRAME, frame_d=LFRAME_D, seed=241)
    recess(c, 3, 3, 12, 12, v=34, seed=242)
    # 屏幕
    c.rect(4, 4, 10, 8, g(12))
    for (x, y) in ((5, 7), (6, 6), (7, 6), (8, 5), (9, 6)):
        c.px(x, y, CYAN_L)
    c.px(9, 7, CYAN)
    c.px(5, 5, CYAN)
    # 按钮排
    for (x0, col, col_l) in ((4, RED, RED_L), (6, BRASS, BRASS_L),
                             (8, CYAN, CYAN_L), (10, g(168), g(210))):
        c.rect(x0, 10, x0 + 1, 11, col)
        c.px(x0, 10, col_l)
    # 天线
    c.rect(11, 4, 12, 6, g(110))
    c.px(11, 4, g(150))
    c.px(12, 5, CYAN)
    return c


def _craft_side():
    c = Canvas()
    ie_storage(c, base=96, seed=243)
    # 舷窗
    c.rect(6, 5, 9, 8, g(60))
    c.rect(7, 6, 8, 7, CYAN_D)
    c.px(7, 6, CYAN)
    return c


def _craft_top():
    c = Canvas()
    ie_storage(c, base=96, seed=244)
    concentric(c, 7, 7, (5, 3), 140, 88)
    c.rect(7, 7, 8, 8, g(48))
    return c


# ==========================================================================
# 物品
# ==========================================================================
# Inventory sprites are authored in generate-item-sprites.mjs.
def palette(values):
    colors = values.split()
    c = Canvas(len(colors), 1)
    for x, value in enumerate(colors):
        c.px(x, 0, h("#" + value))
    return c


# ==========================================================================
# 流体（灰度，按流体着色）
# ==========================================================================
def _gray(v: int):
    v = max(0, min(255, int(v)))
    return (v, v, v, 255)


def fluid_pattern(gas: bool, flow: bool):
    """Tileable mist curls or narrow highlights in viscous melt."""
    c = Canvas()
    for y in range(16):
        for x in range(16):
            a, b = math.tau * x / 16, math.tau * y / 16
            if flow:
                a, b = b, a
            if gas:
                v = math.sin(2*b + math.sin(2*a)) + .55*math.cos(a-b)
                level = [169, 190, 207, 221, 237, 254][min(5, max(0, int((v+1.55)*1.93)))]
            else:
                v = math.sin(3*b + 1.6*math.sin(a) + .4*math.sin(3*a))
                level = 249 if v > .78 else 217 if v > .1 else 200 if v > -.65 else 160
            c.px(x, y, _gray(level))
    return c


def t_fluid_still():
    c = Canvas()
    levels = [205, 220, 235, 250]
    for y in range(16):
        for x in range(16):
            v = (0.5
                 + 0.28 * math.sin(2 * math.pi * (x / 16.0) * 2 + 1.6 * math.sin(2 * math.pi * y / 16.0))
                 + 0.22 * math.sin(2 * math.pi * (y / 16.0) * 3 + 0.9 * math.sin(2 * math.pi * x / 16.0)))
            idx = int(max(0, min(0.999, v)) * 4)
            c.px(x, y, _gray(levels[idx]))
    return c


def t_fluid_flow():
    c = Canvas()
    levels = [200, 218, 236, 252]
    for y in range(16):
        for x in range(16):
            v = (0.5
                 + 0.30 * math.sin(2 * math.pi * (x / 16.0) * 4 + 1.2 * math.sin(2 * math.pi * y / 16.0))
                 + 0.20 * math.sin(2 * math.pi * (y / 16.0) * 2 + 2.0 * math.sin(2 * math.pi * x / 16.0)))
            idx = int(max(0, min(0.999, v)) * 4)
            c.px(x, y, _gray(levels[idx]))
    return c


# ==========================================================================
# GUI（保持 320x232，MachineScreen 按该尺寸 blit）
# ==========================================================================
def t_gui_machine():
    W, H = 320, 232
    c = Canvas(W, H, g(65))
    dark = g(32)
    frame = g(65)          # IE GUI 边框实测 #414141
    frame_l = g(88)
    frame_d = g(48)
    panel = g(92)          # IE GUI 面板实测 #5C5C5C
    panel_d = g(72)
    panel_l = g(110)

    c.rect(0, 0, W - 1, H - 1, dark)
    c.rect(1, 1, W - 2, H - 2, frame)
    c.hline(1, W - 2, 1, frame_l)
    c.vline(1, 1, H - 2, frame_l)
    c.hline(1, W - 2, H - 2, frame_d)
    c.vline(W - 2, 1, H - 2, frame_d)

    c.rect(4, 4, W - 5, H - 5, panel)
    c.hline(4, W - 5, 4, panel_d)
    c.vline(4, 4, H - 5, panel_d)
    c.hline(4, W - 5, H - 5, panel_l)
    c.vline(W - 5, 4, H - 5, panel_l)

    # 标题条
    c.rect(6, 6, W - 7, 22, g(58))
    c.hline(6, W - 7, 6, g(38))
    c.hline(6, W - 7, 22, g(38))
    c.hline(6, W - 7, 23, g(112))
    c.hline(6, W - 7, 24, g(38))
    c.rect(9, 10, 12, 18, CYAN)
    c.vline(9, 10, 18, CYAN_L)
    c.vline(12, 10, 18, CYAN_D)
    for x in (W - 16, W - 24):
        c.px(x, 13, g(RIVET_H))
        c.px(x + 1, 13, g(RIVET))
        c.px(x, 14, g(RIVET))
        c.px(x + 1, 14, g(96))

    # 工作区（凹陷）
    c.rect(8, 28, W - 9, H - 9, g(78))
    c.hline(8, W - 9, 28, g(44))
    c.vline(8, 28, H - 9, g(44))
    c.hline(8, W - 9, H - 9, g(112))
    c.vline(W - 9, 28, H - 9, g(112))

    for (x, y) in ((2, 2), (W - 5, 2), (2, H - 5), (W - 5, H - 5)):
        c.px(x, y, g(RIVET_H))
        c.px(x + 1, y, g(RIVET))
        c.px(x, y + 1, g(RIVET))
        c.px(x + 1, y + 1, g(96))
    return c


# ==========================================================================
# 清单
# ==========================================================================
TEXTURES = [
    # 材料方块
    ("block/engineering_plastic.png", t_engineering_plastic),
    ("block/ptfe.png", t_ptfe),
    ("block/sheetmetal_aerospace_alloy.png", t_sheetmetal_aerospace_alloy),
    ("block/cabin_wall.png", t_cabin_wall),
    ("block/reinforced_aviation_glass.png", t_reinforced_aviation_glass),
    ("block/aerospace_alloy_fence.png", t_alloy_fence),
    ("block/fluid_input.png", t_fluid_input),
    ("block/formed_part.png", t_formed_part),
    ("block/seat.png", t_seat),

    # 工程方块
    ("block/aviation_engineering.png", t_aviation_engineering),
    ("block/aviation_rs_engineering.png", t_aviation_rs_engineering),
    ("block/engine_block.png", t_engine_block),
    ("block/gas_nozzle.png", t_gas_nozzle),

    # 机器方块 —— 六面独立贴图
    ("block/insulated_tank_front.png", _tank_front),
    ("block/insulated_tank_side.png", _tank_side),
    ("block/insulated_tank_top.png", _tank_top),
    ("block/industrial_compressor_front.png", _compressor_front),
    ("block/industrial_compressor_side.png", _compressor_side),
    ("block/industrial_compressor_top.png", _compressor_top),
    ("block/industrial_heat_exchanger_front.png", _hex_front),
    ("block/industrial_heat_exchanger_side.png", _hex_side),
    ("block/industrial_heat_exchanger_top.png", _hex_top),
    ("block/chemical_reactor_front.png", _reactor_front),
    ("block/chemical_reactor_side.png", _reactor_side),
    ("block/chemical_reactor_top.png", _reactor_top),
    ("block/spacecraft_front.png", _craft_front),
    ("block/spacecraft_side.png", _craft_side),
    ("block/spacecraft_top.png", _craft_top),

    # Vanilla 1.21.1 palette keys. Only the five warm ore shades are remapped.
    ("palette/ore_key.png", lambda: palette("77674F 887455 AF8E77 D8AF93 E2C0AA")),
    ("palette/ilmenite.png", lambda: palette("1C2029 303541 424855 697382 98A5B2")),

    # 流体
    ("fluid/fluid_still.png", t_fluid_still),
    ("fluid/fluid_flow.png", t_fluid_flow),
    ("fluid/gas_still.png", lambda: fluid_pattern(True, False)),
    ("fluid/gas_flow.png", lambda: fluid_pattern(True, True)),
    ("fluid/melt_still.png", lambda: fluid_pattern(False, False)),
    ("fluid/melt_flow.png", lambda: fluid_pattern(False, True)),

    # GUI
    ("gui/machine.png", t_gui_machine),
]

# 旧版单贴图：机器方块改用 front/side/top 后不再被引用，生成时清掉。
OBSOLETE = [
    "block/insulated_tank.png",
    "block/industrial_compressor.png",
    "block/industrial_heat_exchanger.png",
    "block/chemical_reactor.png",
    "block/spacecraft.png",
]


# ==========================================================================
# 预览联系表
# ==========================================================================
def _checker(w: int, hgt: int, cell: int = 4, a=(58, 62, 70), b=(44, 47, 54)):
    im = Image.new("RGBA", (w, hgt), a + (255,))
    d = ImageDraw.Draw(im)
    for y in range(0, hgt, cell):
        for x in range(0, w, cell):
            if ((x // cell) + (y // cell)) % 2 == 1:
                d.rectangle([x, y, x + cell - 1, y + cell - 1], fill=b + (255,))
    return im


def _font(size: int):
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


def build_sheet(entries):
    tile = 16 * SCALE
    gap = 16
    label_h = 18
    cols = 9
    cell_w = tile + gap
    cell_h = tile + label_h + gap
    header_h = 34

    small = [(r, im) for r, im in entries if not r.startswith("gui/")]
    gui = [(r, im) for r, im in entries if r.startswith("gui/")]

    sections = {}
    for rel, im in small:
        sections.setdefault(rel.split("/")[0], []).append((rel, im))

    width = max(cols * cell_w + gap, 320 * SCALE + 2 * gap)
    y = 16
    layout = []
    for sec in ("block", "item", "fluid"):
        items = sections.get(sec, [])
        if not items:
            continue
        rows = math.ceil(len(items) / cols)
        layout.append((sec, items, y))
        y += header_h + rows * cell_h
    y += header_h
    gui_y = y
    height = gui_y + 232 * SCALE + gap

    sheet = Image.new("RGBA", (width, height), (30, 33, 38, 255))
    draw = ImageDraw.Draw(sheet)
    f_title = _font(20)
    f_label = _font(13)

    for sec, items, y0 in layout:
        draw.text((gap, y0 + 6), f"[{sec}]  x{SCALE}", fill=(220, 226, 232, 255), font=f_title)
        for i, (rel, im) in enumerate(items):
            cx = gap + (i % cols) * cell_w
            cy = y0 + header_h + (i // cols) * cell_h
            bg = _checker(tile, tile, cell=4 * SCALE // 2)
            tile_im = bg.copy()
            tile_im.alpha_composite(im.resize((tile, tile), Image.NEAREST))
            sheet.paste(tile_im, (cx, cy))
            draw.rectangle([cx - 1, cy - 1, cx + tile, cy + tile], outline=(90, 96, 104, 255))
            name = rel.split("/")[-1]
            draw.text((cx, cy + tile + 3), name, fill=(214, 220, 226, 255), font=f_label)

    if gui:
        draw.text((gap, gui_y - header_h + 6), f"[gui]  x{SCALE}",
                  fill=(220, 226, 232, 255), font=f_title)
        for i, (rel, im) in enumerate(gui):
            big = im.resize((im.width * SCALE, im.height * SCALE), Image.NEAREST)
            sheet.paste(big, (gap, gui_y))
            draw.rectangle([gap - 1, gui_y - 1, gap + big.width, gui_y + big.height],
                           outline=(90, 96, 104, 255))
            draw.text((gap, gui_y + big.height + 4), rel.split("/")[-1],
                      fill=(214, 220, 226, 255), font=f_label)
    return sheet


def main():
    TEX_ROOT.mkdir(parents=True, exist_ok=True)
    entries = []
    for rel, fn in TEXTURES:
        im = fn().image()
        out = TEX_ROOT / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        im.save(out)
        entries.append((rel, im))
        print(f"  {rel:48s} {im.size[0]}x{im.size[1]}")

    for rel in OBSOLETE:
        p = TEX_ROOT / rel
        if p.exists():
            p.unlink()
            print(f"  removed obsolete {rel}")

    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    sheet = build_sheet(entries)
    sheet_path = PREVIEW_DIR / SHEET_NAME
    sheet.save(sheet_path)
    print(f"\n{len(entries)} textures -> {TEX_ROOT}")
    print(f"preview -> {sheet_path}")


if __name__ == "__main__":
    main()
