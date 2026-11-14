"""生成 ae_interfaces 端口 GUI 背景（亮色系，AE2/原版容器风格）。

⚠️ AE2 的 GUI 贴图必须是 **256×256 画布**（Blitter 按 256×256 采样，
对照 AE2 自己的 storagebus.png = 256×256 / srcRect [0,0,176,253]）。
给 176×166 的图会被拉伸 ~1.45×/1.54×，导致槽位与 UI 对不上。

面板 176×166 画在左上角；槽位坐标必须与样式 JSON 一致：
  CONFIG    left 8,  top 20
  UPGRADES  left 114, top 44          （3 格，速度卡）
  PLAYER_INVENTORY  bottom 84 → top 82
  PLAYER_HOTBAR     bottom 26 → top 140
"""
from PIL import Image, ImageDraw

CANVAS = 256
W, H = 176, 166
OUT = r"D:\MC_mod\projects\ae-interfaces\src\main\resources\assets\ae2\textures\guis\ae_interfaces_interport.png"

PANEL = (198, 198, 198, 255)      # 面板主体（亮灰）
PANEL_HI = (222, 222, 222, 255)   # 高光边
PANEL_LO = (85, 85, 85, 255)      # 阴影边
INNER = (214, 214, 214, 255)      # 内区
SLOT = (139, 139, 139, 255)       # 槽底
SLOT_LO = (55, 55, 55, 255)       # 槽左下
SLOT_HI = (255, 255, 255, 255)    # 槽右上高光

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
d.rectangle([3, 3, W - 4, 78], fill=INNER)      # 机器区
d.rectangle([3, 80, W - 4, H - 4], fill=INNER)  # 玩家区
d.line([3, 79, W - 4, 79], fill=PANEL_LO)

for i in range(9):                                  # CONFIG
    well(8 + i * 18, 20)
for i in range(3):                                  # UPGRADES
    well(114 + i * 18, 44)
for row in range(3):                                # PLAYER_INVENTORY
    for col in range(9):
        well(8 + col * 18, 82 + row * 18)
for col in range(9):                                # PLAYER_HOTBAR
    well(8 + col * 18, 140)

img.save(OUT)
print("written", OUT, img.size)
