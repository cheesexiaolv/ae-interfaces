"""生成 ae_interfaces 端口 GUI 背景（AE2 风格素面板 + 槽位凹槽）。
输出：projects/ae-interfaces/src/main/resources/assets/ae2/textures/guis/ae_interfaces_interport.png
运行：<bundled python> tools/gen_interport_gui.py
"""
from PIL import Image, ImageDraw

W, H = 176, 190
OUT = r"D:\MC_mod\projects\ae-interfaces\src\main\resources\assets\ae2\textures\guis\ae_interfaces_interport.png"

img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
d = ImageDraw.Draw(img)

# 外框 / 面板
d.rectangle([0, 0, W - 1, H - 1], fill=(43, 43, 43, 255), outline=(12, 12, 12, 255))
d.rectangle([1, 1, W - 2, H - 2], outline=(70, 70, 70, 255))
d.rectangle([3, 3, W - 4, H - 4], fill=(30, 30, 30, 255), outline=(16, 16, 16, 255))

# 内部分区
d.rectangle([4, 4, W - 5, 82], fill=(24, 24, 24, 255))       # 配置区
d.rectangle([4, 84, W - 5, H - 5], fill=(26, 26, 26, 255))   # 玩家背包区


def well(x, y):
    d.rectangle([x, y, x + 17, y + 17], fill=(15, 15, 15, 255), outline=(60, 60, 60, 255))


# 9 个配置槽（1 行）
for i in range(9):
    well(8 + i * 18, 18)

# 玩家背包 27 格 + 快捷栏 9 格
for row in range(3):
    for col in range(9):
        well(8 + col * 18, 108 + row * 18)
for col in range(9):
    well(8 + col * 18, 166)

# 分隔线
d.line([4, 82, W - 5, 82], fill=(60, 60, 60, 255))
d.line([4, 104, W - 5, 104], fill=(60, 60, 60, 255))

img.save(OUT)
print("written", OUT, img.size)
