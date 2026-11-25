"""Warning-zone decal (textures/entity/warning_zone.png, 64x64), drawn by client/WarningZoneRenderer.

The renderer builds every shape (circle, ring, line, cone, square) from flat fans and strips of constant world
width, so the rim stays the same thickness on a 1-block spot and a 12-block circle. The texture therefore holds
soft 1-D masks across a strip instead of a picture of a ring. Each band repeats one profile over 16 rows; u runs
from the outside of the strip (u = 0) to the inside (u = 1). White texels take the boss's accent colour (vertex
colour), black texels stay black: that dark outer edge keeps the zone readable on snow, sand and quartz, and the
bright rim inside it carries it on dark stone and at night.

  rim    rows  0-15  dark outer halo | bright rim line | glow fading into the zone
  front  rows 16-31  faint shadow ahead | bright crest | glow trailing into the filled part
  solid  rows 32-47  plain white: the fill body and the unfilled base (their alpha is the vertex alpha)
  rows 48-63 stay empty.

The preview (preview/warning_zone.png) layers a circle at 60 % fill the way the renderer does, on grass, snow,
sand, end stone and abyssal stone by day and at night, to judge the read before going in-game. Its layer
constants mirror WarningZoneRenderer; keep the two in step.
"""
import zipfile

from common import *

SIZE = 64
BAND = 16
# u span of the bright line in the rim strip and of the crest in the front strip (the renderer maps the strip so
# that the zone edge / fill front falls inside these: WarningZoneRenderer.RIM / FRONT widths)
RIM_LINE = (0.30, 0.44)
FRONT_CREST = (0.22, 0.32)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def coverage(u, a, b):
    """Share of the texel around u (one texel wide) that lies inside [a, b]: antialiased band edges."""
    h = 0.5 / SIZE
    return np.clip((np.minimum(u + h, b) - np.maximum(u - h, a)) / (2 * h), 0, 1)


def rim_profile(u):
    """(value, alpha) across the rim strip: value 0 is black, 1 takes the tint."""
    lo, hi = RIM_LINE
    line = coverage(u, lo, hi)
    halo_a = 0.82 * smooth(0.0, lo, u) ** 1.4          # dark edge, densest right outside the line
    glow_a = 0.62 * np.exp(-np.maximum(u - hi, 0) * 5.5) * smooth(1.0, 0.86, u)
    outside = u < lo
    value = np.where(outside, 0.0, 1.0)
    alpha = np.where(outside, halo_a, glow_a)
    value = value * (1 - line) + line
    alpha = alpha * (1 - line) + line
    return value, alpha


def front_profile(u):
    lo, hi = FRONT_CREST
    crest = coverage(u, lo, hi)
    shade_a = 0.42 * smooth(0.0, lo, u) ** 1.6
    trail_a = 0.78 * np.exp(-np.maximum(u - hi, 0) * 4.2) * smooth(1.0, 0.8, u)
    ahead = u < lo
    value = np.where(ahead, 0.0, 1.0) * (1 - crest) + crest
    alpha = np.where(ahead, shade_a, trail_a) * (1 - crest) + crest
    return value, alpha


def texture():
    cv = Canvas(SIZE, SIZE)
    u = (np.arange(SIZE) + 0.5) / SIZE
    for band, fn in ((0, rim_profile), (1, front_profile)):
        v, a = fn(u)
        row = np.stack([v * 255, v * 255, v * 255, a * 255], axis=1).round().astype(np.uint8)
        cv.a[band * BAND:(band + 1) * BAND] = row[None, :, :]
    cv.a[2 * BAND:3 * BAND] = (255, 255, 255, 255)
    return cv


# ------------------------------------------------------------------ preview (mirrors WarningZoneRenderer)
RIM_OUT, RIM_IN = 0.26, 0.62          # blocks outside / inside the zone edge covered by the rim strip
FRONT_OUT, FRONT_IN = 0.2, 0.75       # blocks ahead of / behind the fill front
BASE_DARK, BASE_ALPHA = 0.22, 0.42    # unfilled area: accent darkened to this, at this alpha
FILL_ALPHA = (0.26, 0.55)             # fill body alpha at the centre and at the front
RIM_WHITE, FRONT_WHITE = 0.3, 0.45    # how far the rim line / crest colour is lifted toward white


def _over(dst, rgb, a):
    a = a[..., None]
    return dst * (1 - a) + rgb * a


def _strip(r, edge, out, inner, profile, rgb, alpha=1.0):
    """Composite inputs for a strip straddling radius `edge` (out blocks beyond, inner blocks within)."""
    s = r - edge
    inside = (s <= out) & (s >= -inner)
    # where the strip is cut to its own band in the texture: u from the outer end (0) to the inner end (1)
    u = np.where(inside, (out - s) / (out + inner), 0)
    v, a = profile(u)
    a = np.where(inside, a * alpha, 0)
    return v[..., None] * np.array(rgb, float), a


def preview_circle(ground, accent, fill=0.6, radius=3.0, px_per_block=32, night=False):
    acc = np.array(hexc(accent)[:3], float)
    white = np.array([255.0, 255, 255])
    img = ground.astype(float)
    if night:
        img = img * 0.18
    n = img.shape[0]
    yy, xx = np.mgrid[0:n, 0:n]
    r = np.hypot(xx - n / 2 + 0.5, yy - n / 2 + 0.5) / px_per_block
    rf = fill * radius
    # base: whole zone, darkened accent
    img = _over(img, acc * BASE_DARK, np.where(r <= radius, BASE_ALPHA, 0))
    # fill body: centre to the front
    a = np.where(r <= rf, FILL_ALPHA[0] + (FILL_ALPHA[1] - FILL_ALPHA[0]) * np.clip(r / max(rf, 1e-6), 0, 1), 0)
    img = _over(img, acc, a)
    # front strip
    rgb, a = _strip(r, rf, FRONT_OUT, FRONT_IN, front_profile, acc + (white - acc) * FRONT_WHITE)
    a = np.where(r <= radius, a, 0)
    img = _over(img, rgb, a)
    # rim strip
    rgb, a = _strip(r, radius, RIM_OUT, RIM_IN, rim_profile, acc + (white - acc) * RIM_WHITE)
    img = _over(img, rgb, a)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), 'RGB')


VANILLA = os.path.join(ROOT, 'build', 'moddev', 'artifacts', 'neoforge-21.1.219-client-extra-aka-minecraft-resources.jar')


def _block(name, tint=None):
    """A block texture (vanilla from the dev resources jar, else ours), tinted like the biome would."""
    path = os.path.join(ASSETS, 'textures', 'block', name + '.png')
    if os.path.exists(path):
        im = Image.open(path).convert('RGB')
    else:
        with zipfile.ZipFile(VANILLA) as z:
            with z.open('assets/minecraft/textures/block/' + name + '.png') as f:
                im = Image.open(f).convert('RGB').crop((0, 0, 16, 16))
    a = np.array(im, float)
    if tint:
        a = a * np.array(hexc(tint)[:3], float) / 255
    return a


def ground(name, tint=None, blocks=8, px_per_block=32):
    tile = _block(name, tint)
    tile = np.kron(tile, np.ones((px_per_block // 16, px_per_block // 16, 1)))
    return np.tile(tile, (blocks, blocks, 1))


def preview():
    grounds = [('grass', 'grass_block_top', '#91BD59', '#FF8228'),
               ('snow', 'snow', None, '#7FE6F5'),
               ('sand', 'sand', None, '#FFECAA'),
               ('end stone', 'end_stone', None, '#C77DFF'),
               ('abyssal stone', 'abyssal_stone', None, '#963CFF')]
    items = []
    for label, block, tint, accent in grounds:
        g = ground(block, tint)
        items.append((label, preview_circle(g, accent)))
    for label, block, tint, accent in grounds:
        g = ground(block, tint)
        items.append((label + ' night', preview_circle(g, accent, night=True)))
    return contact_sheet(items, 'warning_zone.png', scale=1, cols=5)


def main():
    cv = texture()
    print(cv.save('textures/entity/warning_zone.png'))
    if os.path.exists(VANILLA):
        print(preview())
    else:
        print('preview skipped: no dev resources jar (run a gradle build first)')


if __name__ == '__main__':
    main()
