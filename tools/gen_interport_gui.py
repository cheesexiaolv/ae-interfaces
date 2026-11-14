"""生成 ae_interfaces 端口 GUI 背景（AE2 标准 176×166 布局）。

槽位坐标必须与 assets/ae2/screens/interport.json 里的 left/top 以及
common/player_inventory.json 的 bottom 语义一致：
  - CONFIG 行：left 8, top 20（9 格，步长 18）
  - PLAYER_INVENTORY：bottom 84 → top = 166-84 = 82
  - PLAYER_HOTBAR：bottom 26 → top = 166-26 = 140
输出：src/main/resources/assets/ae2/textures/guis/ae_interfaces_interport.png
"""
from PIL import Image, ImageDraw

W, H = 176, 166
OUT = r"D:\MC_mod\projects\ae-interfaces\src\main\resources\assets\ae2\textures\guis\ae_interfaces_interport.png"

img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
d = ImageDraw.Draw(img)

# 面板
d.rectangle([0, 0, W - 1, H - 1], fill=(43, 43, 43, 255), outline=(12, 12, 12, 255))
d.rectangle([1, 1, W - 2, H - 2], outline=(70, 70, 70, 255))
d.rectangle([3, 3, W - 4, H - 4], fill=(30, 30, 30, 255), outline=(16, 16, 16, 255))
d.rectangle([4, 4, W - 5, 78], fill=(24, 24, 24, 255))        # 配置区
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
