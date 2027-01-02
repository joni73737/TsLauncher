"""Builds every launcher image from one master logo, sized for each screen density.

Run from the repo root:  python3 tools/make_icons.py
Needs Pillow (pip install pillow). Writes:
  app/src/main/res/mipmap-*/ic_launcher.png   app icon (48 dp at each density)
  app/src/main/res/drawable-*/tv_banner.png   TV banner (320x180 dp at each density)
"""
import os
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
MASTER = os.path.join(os.path.dirname(os.path.abspath(__file__)), "master", "ts_logo.png")

# density name -> pixels per dp
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
BANNER_BG = (11, 16, 32, 255)  # #0B1020, the banner's dark background


def main():
    master = Image.open(MASTER).convert("RGBA")
    for name, f in DENSITIES.items():
        # App icon: 48 dp.
        icon_px = round(48 * f)
        out_dir = os.path.join(ROOT, f"mipmap-{name}")
        os.makedirs(out_dir, exist_ok=True)
        master.resize((icon_px, icon_px), Image.LANCZOS).save(
            os.path.join(out_dir, "ic_launcher.png"), optimize=True)

        # TV banner: 320x180 dp, logo centred at 72% of the height.
        w, h = round(320 * f), round(180 * f)
        banner = Image.new("RGBA", (w, h), BANNER_BG)
        logo_h = round(h * 0.72)
        logo = master.resize((logo_h, logo_h), Image.LANCZOS)
        banner.alpha_composite(logo, ((w - logo_h) // 2, (h - logo_h) // 2))
        out_dir = os.path.join(ROOT, f"drawable-{name}")
        os.makedirs(out_dir, exist_ok=True)
        banner.save(os.path.join(out_dir, "tv_banner.png"), optimize=True)
        print(name, icon_px, (w, h))


if __name__ == "__main__":
    main()
