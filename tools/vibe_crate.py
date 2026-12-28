#!/usr/bin/env python3
"""Writes Aurix.Studio's own Vibes into the Vibe Crate (themes/index.json), as the codes the app reads.

A listener's Vibe is shared from the app as a code and added to the index by hand (themes/README.md); entries with an id
that isn't below are kept as they are, after these. Raise EDITION when one here changes, so phones take the newer list.
Run from the repository's root: python3 tools/vibe_crate.py. ThemeGalleryTest checks the result.
"""
import base64, json, pathlib, zlib

EDITION = 1
INDEX = pathlib.Path("themes/index.json")


def argb(color):
    n = 0xFF000000 | color
    return f"i:{n - (1 << 32)}"


def vibe(name, mode, accent, page, backdrop, **more):
    screens = {s: backdrop for s in ("HOME", "SEARCH", "LIBRARY", "SETTINGS")}
    return name, {
        "theme_mode": f"s:{mode}", "color_source": "s:CUSTOM", "accent": argb(accent), "light_style": "s:WHITE",
        "surface_tint": "s:CUSTOM", "surface_color": argb(page), "surface_tint_strength": "f:1.4",
        "backdrops": "s:" + json.dumps(screens, separators=(",", ":")), **more,
    }


SCENE = {"player_background": "s:APPEARANCE", "player_backdrop_show": "f:0.9"}

VIBES = {
    # The painted back of a lorry: scallops, a great flower, every color at once.
    "truck-art": vibe(
        "Truck Art", "DARK", 0xFF6FB0, 0x0F6A72, "TRUCK_ART", **SCENE, font_choice="s:MONTSERRAT", type_weight="s:BOLD",
        corners="s:ROUND", cover_shape_albums="s:COOKIE", button_shape="s:PILL", nav_style="s:DOCKED", scrubber_style="s:WAVE",
        visualizer="s:BARS", player_title_size="s:LARGE"),
    # Punjab's flower-work, stitched diamond by diamond.
    "phulkari": vibe(
        "Phulkari", "LIGHT", 0xB0206A, 0xF4A6BE, "PHULKARI", font_choice="s:ROUNDED", title_font="s:PLAYFAIR_DISPLAY", corners="s:EXTRA",
        cover_shape_albums="s:FLOWER", player_background="s:GRADIENT", player_title_align="s:CENTER", scrubber_style="s:RIBBONS",
        mini_player_style="s:PILL"),
    # Fireflies over the fields after dark.
    "jugnu": vibe(
        "Jugnu", "DARK", 0xD6F25A, 0x24573F, "JUGNU", **SCENE, font_choice="s:AIRY", corners="s:EXTRA", nav_style="s:MINIMAL",
        lyrics_style="s:GLOW", transport_style="s:GLYPHS", mini_player_style="s:SLIM", visualizer="s:GLOW"),
    # A winter morning in fog: hardly anything on the page.
    "kohra": vibe(
        "Kohra", "LIGHT", 0x3D5A73, 0xAEBFCC, "KOHRA", font_choice="s:DM_SANS", corners="s:SUBTLE", nav_style="s:MINIMAL",
        nav_labels="s:WORDS", player_layout="s:MINIMAL", player_background="s:BLUR", lyrics_style="s:CALM", mini_player_style="s:SLIM",
        scrubber_style="s:HAIRLINE", ui_density="s:ROOMY"),
    # The tea stall: clay cups, steam, a radio on the shelf.
    "chai-tapri": vibe(
        "Chai Tapri", "LIGHT", 0x96441A, 0xE2AE78, "CHAI_TAPRI", font_choice="s:GEOMETRIC", title_font="s:SERIF", corners="s:ROUND",
        cover_shape_albums="s:ARCH", player_background="s:BLUR", scrubber_style="s:BOLD", scrubber_color="s:ACCENT", button_shape="s:ROUNDED",
        nav_style="s:DOCKED"),
    # The highway at midnight, a neon sign and a string of bulbs.
    "dhaba": vibe(
        "Dhaba", "DARK", 0xFF6A5C, 0x3A2A5E, "DHABA", **SCENE, font_choice="s:SORA", corners="s:SUBTLE", transport_style="s:OUTLINE",
        nav_style="s:DOCKED", scrubber_color="s:ACCENT", visualizer="s:PULSE", button_shape="s:SQUARE", player_layout="s:VINYL",
        vinyl_tonearm="b:1"),
}


def code(name, values):
    raw = json.dumps({"n": name, "v": values}, ensure_ascii=False, separators=(",", ":")).encode()
    c = zlib.compressobj(9, zlib.DEFLATED, -15)
    return "AURIXLOOK1:" + base64.urlsafe_b64encode(c.compress(raw) + c.flush()).decode().rstrip("=")


def main():
    old = json.loads(INDEX.read_text(encoding="utf-8"))["looks"]
    looks = [{"id": i, "name": n, "code": code(n, v)} for i, (n, v) in VIBES.items()]
    looks += [e for e in old if e["id"] not in VIBES]
    INDEX.write_text(json.dumps({"format": 1, "edition": EDITION, "looks": looks}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
