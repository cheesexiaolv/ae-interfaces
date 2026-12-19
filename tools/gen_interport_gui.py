"""生成 ae_interfaces 跨网络 IO 端口 GUI 背景（176×214，画布 256×256）。

⚠️ AE2 的 GUI 贴图必须是 **256×256 画布**（Blitter 按 256×256 采样）。
槽位坐标必须与 assets/ae2/screens/interport.json 一致：
  CONFIG            left 8, top 18 (9 格)
  PLAYER_INVENTORY  bottom 84 → top 130
  PLAYER_HOTBAR     bottom 26 → top 188
"""
from PIL import Image, ImageDraw

CANVAS = 256
W, H = 176, 214
OUT = r"D:\MC_mod\projects\ae-interfaces\src\main\resources\assets\ae2\textures\guis\ae_interfaces_interport.png"

PANEL = (198, 198, 198, 255)
PANEL_HI = (222, 222, 222, 255)
PANEL_LO = (85, 85, 85, 255)
INNER = (214, 214, 214, 255)
SUB_BG = (192, 192, 192, 255)
SLOT = (139, 139, 139, 255)
SLOT_LO = (55, 55, 55, 255)
SLOT_HI = (255, 255, 255, 255)

img = Image.new("RGBA", (CANVAS, CANVAS), (0, 0, 0, 0))
d = ImageDraw.Draw(img)


def panel(x0, y0, x1, y1, fill):
    d.rectangle([x0, y0, x1, y1], fill=fill)
    d.line([x0, y0, x1, y0], fill=PANEL_LO)
    d.line([x0, y0, x0, y1], fill=PANEL_LO)
    d.line([x0, y1, x1, y1], fill=PANEL_HI)
    d.line([x1, y0, x1, y1], fill=PANEL_HI)


def well(x, y):
    d.rectangle([x, y, x + 17, y + 17], fill=SLOT)
    d.line([x, y, x + 17, y], fill=SLOT_LO)
    d.line([x, y, x, y + 17], fill=SLOT_LO)
    d.line([x, y + 17, x + 17, y + 17], fill=SLOT_HI)
    d.line([x + 17, y, x + 17, y + 17], fill=SLOT_HI)


panel(0, 0, W - 1, H - 1, PANEL)
d.rectangle([3, 3, W - 4, 115], fill=INNER)       # 机器控制区
d.line([3, 116, W - 4, 116], fill=PANEL_LO)
d.rectangle([3, 117, W - 4, H - 4], fill=INNER)   # 玩家背包区
d.line([7, 38, W - 8, 38], fill=PANEL_LO)         # 配置槽分隔线
d.rectangle([115, 40, 169, 111], fill=SUB_BG)     # 6 面配置底框
d.line([115, 40, 169, 40], fill=PANEL_LO)
d.line([115, 40, 115, 111], fill=PANEL_LO)
d.line([115, 111, 169, 111], fill=PANEL_HI)
d.line([169, 40, 169, 111], fill=PANEL_HI)

for i in range(9):                                # CONFIG
    well(8 + i * 18, 18)
for row in range(3):                              # PLAYER_INVENTORY
    for col in range(9):
        well(8 + col * 18, 130 + row * 18)
for col in range(9):                              # PLAYER_HOTBAR
    well(8 + col * 18, 188)

img.save(OUT)
print("written", OUT, img.size)
