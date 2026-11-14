"""生成 ae_interfaces 端口 GUI 背景。

⚠️ 关键：AE2 的 GUI 贴图是 **256×256 画布**，样式 JSON 的 srcRect 只截取其中一块
（对照 AE2 自己的 storagebus.png = 256×256，srcRect = [0,0,176,253]）。
如果直接给 176×166 的图，Blitter 会按 256×256 采样 → 整图被拉伸 ~1.45×/1.54×，
表现就是"格子变大、位置全偏"。

本图：画布 256×256，面板占据左上 176×166；srcRect [0,0,176,166]。
槽位坐标（与 assets/ae2/screens/interport.json 一致）：
  CONFIG 行  left 8, top 20
  PLAYER_INVENTORY  bottom 84 → top 82
  PLAYER_HOTBAR     bottom 26 → top 140
"""
from PIL import Image, ImageDraw

CANVAS = 256
W, H = 176, 166
OUT = r"D:\MC_mod\projects\ae-interfaces\src\main\resources\assets\ae2\textures\guis\ae_interfaces_interport.png"

img = Image.new("RGBA", (CANVAS, CANVAS), (0, 0, 0, 0))
d = ImageDraw.Draw(img)

d.rectangle([0, 0, W - 1, H - 1], fill=(43, 43, 43, 255), outline=(12, 12, 12, 255))
d.rectangle([1, 1, W - 2, H - 2], outline=(70, 70, 70, 255))
d.rectangle([3, 3, W - 4, H - 4], fill=(30, 30, 30, 255), outline=(16, 16, 16, 255))
d.rectangle([4, 4, W - 5, 78], fill=(24, 24, 24, 255))        # 机器区
d.rectangle([4, 80, W - 5, H - 5], fill=(26, 26, 26, 255))    # 玩家背包区
d.line([4, 79, W - 5, 79], fill=(60, 60, 60, 255))
d.line([4, 138, W - 5, 138], fill=(60, 60, 60, 255))


def well(x, y):
    d.rectangle([x, y, x + 17, y + 17], fill=(15, 15, 15, 255), outline=(60, 60, 60, 255))


for i in range(9):          # CONFIG（top 20）
    well(8 + i * 18, 20)

for row in range(3):        # PLAYER_INVENTORY（top 82）
    for col in range(9):
        well(8 + col * 18, 82 + row * 18)

for col in range(9):        # PLAYER_HOTBAR（top 140）
    well(8 + col * 18, 140)

img.save(OUT)
print("written", OUT, img.size)
