#!/usr/bin/env python3
"""从游戏截图裁出素材图标，生成与 IconTemplates 对齐的模板。

模板直接来自游戏内截图裁图，与运行时识别的构图一致，匹配分可达 0.9+。

关键：IconTemplates.load() 会取模板图的「上 88%」，而 MaterialScanner 用
完整的游戏裁图（格子高度的 2%~84%）做匹配。要让两者向量一致，模板的
上 88% 必须正好等于游戏裁图。因此模板高度 = 裁图高度 / 0.88，
上部放裁图、下部填充（会被 load 裁掉）。

用法：
  python tools/make_icon_template.py capture.png material_id --left X --top Y --right X --bottom Y
"""
import argparse
import os
import sys

from PIL import Image

TOP_RATIO = 0.88  # 必须与 IconTemplates.TEMPLATE_TOP_RATIO 一致


def make_template(crop: Image.Image, out_path: str) -> None:
    crop = crop.convert("RGB")
    # 模板高度 = 裁图高度 / 0.88，确保 int(模板高*0.88) == 裁图高
    t_h = int(round(crop.height / TOP_RATIO))
    while int(t_h * TOP_RATIO) < crop.height:
        t_h += 1
    template = Image.new("RGB", (crop.width, t_h), (255, 255, 255))
    template.paste(crop, (0, 0))
    # 下部 12% 用裁图末行填充（会被 load 裁掉，避免纯白边缘干扰缩放）
    last_row = crop.crop((0, crop.height - 1, crop.width, crop.height))
    for y in range(crop.height, t_h):
        template.paste(last_row, (0, y))
    template.save(out_path, optimize=True)
    print(f"写入 {out_path}: 裁图{crop.size} -> 模板{template.size}, 上88%高={int(t_h * TOP_RATIO)}")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("image", help="游戏截图路径")
    ap.add_argument("material_id", help="materialId，如 as_sealing_lamp")
    ap.add_argument("--left", type=int, help="裁图左边 x")
    ap.add_argument("--top", type=int, help="裁图顶边 y")
    ap.add_argument("--right", type=int, help="裁图右边 x")
    ap.add_argument("--bottom", type=int, help="裁图底边 y")
    args = ap.parse_args()

    if not os.path.isfile(args.image):
        print(f"截图不存在: {args.image}", file=sys.stderr)
        return 1
    if any(v is None for v in (args.left, args.top, args.right, args.bottom)):
        print("请用 --left/--top/--right/--bottom 给定图标框裁图矩形", file=sys.stderr)
        return 1

    im = Image.open(args.image)
    crop = im.crop((args.left, args.top, args.right, args.bottom))
    out = os.path.join(
        os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
        "app", "src", "main", "assets", "icons", f"{args.material_id}.png",
    )
    make_template(crop, out)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
