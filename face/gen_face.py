"""Claude Óra – Watch Face Format (v2) óralap generálása a választott minta alapján.

Elrendezés = mintak/mintak4.py (Fényív + pixel-figura fent). A Claude-adatokat a
hu.feri.claudeora segédapp két adatforrása adja (RANGED_VALUE):
  value = %, title = „63%”, text = nullázás ideje, min = -1 a nullázás utáni percben.
"""
import math, os, shutil
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
S, C = 450, 225
APP = "hu.feri.claudeora"

CORAL, AMBER_FROM, AMBER = "#FFE27856", "#FFB24E3A", "#FFF6B070"
SAND, SAND_FROM = "#FFDEC8AA", "#FF968470"
INK, MUTE, GREY = "#FFF4F0EA", "#FF807A74", "#FFA09A92"

R5, T5 = 214, 15            # 5 órás gyűrű középvonala / vastagsága (a kijelző széléig)
RW, TW = 195, 5             # heti gyűrű

# Barlow (SIL OFL) – res/font; a vastagságot a betűcsalád-fájl adja
FAMILY = {"THIN": "barlow_light", "LIGHT": "barlow_light", "NORMAL": "barlow_regular",
          "MEDIUM": "barlow_medium", "SEMI_BOLD": "barlow_semibold"}

def arc(r, th, color=None, gradient=None, transform=None, cap="ROUND", t_after=False):
    d = 2 * r
    inner = ""
    if gradient:
        inner = (f'<SweepGradient centerX="{C}" centerY="{C}" startAngle="0" endAngle="360" '
                 f'colors="{gradient[0]} {gradient[1]}" positions="0 1"/>')
    t = f'<Transform target="endAngle" value="{transform}"/>' if transform else ""
    st = f'<Stroke color="{color or "#FFFFFFFF"}" thickness="{th}" cap="{cap}">{inner}</Stroke>'
    body = st + t if t_after else t + st
    return f'<Arc centerX="{C}" centerY="{C}" width="{d}" height="{d}" startAngle="0" endAngle="360">{body}</Arc>' 

def draw(content):
    return f'<PartDraw x="0" y="0" width="{S}" height="{S}">{content}</PartDraw>'

def image(name, x, y, w, h, tint=None):
    t = f' tintColor="{tint}"' if tint else ""
    return f'<PartImage x="{x}" y="{y}" width="{w}" height="{h}"{t}><Image resource="{name}"/></PartImage>'

def text(x, y, w, h, tpl, params, size, color, weight="NORMAL", align="CENTER"):
    ps = "".join(f'<Parameter expression="{p}"/>' for p in params)
    inner = f"<Template>{tpl}{ps}</Template>" if params else tpl
    return (f'<PartText x="{x}" y="{y}" width="{w}" height="{h}"><Text align="{align}">'
            f'<Font family="{FAMILY[weight]}" size="{size}" color="{color}">{inner}</Font>'
            f'</Text></PartText>')

def group(name, body, active_only=False, aod_only=False, alpha=None):
    a = ' alpha="0"' if aod_only else (f' alpha="{alpha}"' if alpha is not None else "")
    v = ""
    if active_only:
        v = '<Variant mode="AMBIENT" target="alpha" value="0"/>'
    if aod_only:
        v = '<Variant mode="AMBIENT" target="alpha" value="255"/>'
    return f'<Group name="{name}" x="0" y="0" width="{S}" height="{S}"{a}>{v}{body}</Group>'

VAL = "clamp([COMPLICATION.RANGED_VALUE_VALUE], 0, 100) * 3.6"

def pill(cy, dot_color, label_param_y_shift=0):
    """Kapszula a kerethez: pötty, „63%”, nullázás-ikon + idő."""
    x0, w, h = C - 98, 196, 34
    y0 = cy - h // 2
    body = draw(f'<RoundRectangle x="{x0}" y="{y0}" width="{w}" height="{h}" cornerRadiusX="17" cornerRadiusY="17">'
                f'<Fill color="#FF1A1614"/><Stroke color="#FF362E2A" thickness="1"/></RoundRectangle>'
                f'<Ellipse x="{x0 + 11.5}" y="{cy - 3.5}" width="7" height="7"><Fill color="{dot_color}"/></Ellipse>')
    body += text(x0 + 26, y0, 80, h, "%s", ["[COMPLICATION.TITLE]"], 18, INK, "MEDIUM", "START")
    body += image("ic_reset", 238, cy - 7, 14, 14, tint=GREY)
    body += text(256, y0, 60, h, "%s", ["[COMPLICATION.TEXT]"], 15, GREY, "NORMAL", "START")
    return body

def slot(sid, provider, bbox, body):
    bx, by, bw, bh = bbox
    return (f'<ComplicationSlot slotId="{sid}" x="0" y="0" width="{S}" height="{S}" '
            f'supportedTypes="RANGED_VALUE" isCustomizable="TRUE">'
            f'<DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="RANGED_VALUE" '
            f'primaryProvider="{APP}/{APP}.{provider}" primaryProviderType="RANGED_VALUE"/>'
            f'<BoundingBox x="{bx}" y="{by}" width="{bw}" height="{bh}"/>'
            f'<Complication type="RANGED_VALUE">{body}</Complication></ComplicationSlot>')

CRIT_X, CRIT_Y, CRIT_W, CRIT_H = C - 45, 48, 90, 56

def five_hour_slot():
    active = draw(arc(R5, T5, gradient=(AMBER_FROM, AMBER), transform="[COMPLICATION.RANGED_VALUE_VALUE] * 3.6", t_after=True))
    # izzó csúcs: a gyűrű végével együtt forog
    active += (f'<Group name="tip" x="0" y="0" width="{S}" height="{S}" pivotX="0.5" pivotY="0.5" angle="0">'
               f'<Transform target="angle" value="{VAL}"/>'
               + image("tip_glow", C - 20, C - R5 - 20, 40, 40) + '</Group>')
    # címke a gyűrűn: sötét, ha alatta már kitöltött az ív
    labels = ('<Condition><Expressions>'
              '<Expression name="full"><![CDATA[[COMPLICATION.RANGED_VALUE_VALUE] >= 88]]></Expression>'
              '</Expressions>'
              f'<Compare expression="full">{image("label_5ora_dark", 0, 0, S, S)}</Compare>'
              f'<Default>{image("label_5ora", 0, 0, S, S)}</Default></Condition>')
    critter = ('<Condition><Expressions>'
               '<Expression name="jump"><![CDATA[[COMPLICATION.RANGED_VALUE_MIN] < 0]]></Expression>'
               '<Expression name="sleep"><![CDATA[[COMPLICATION.RANGED_VALUE_VALUE] >= 100]]></Expression>'
               '</Expressions>'
               f'<Compare expression="jump">{image("critter_jump", CRIT_X, CRIT_Y, CRIT_W, CRIT_H)}</Compare>'
               f'<Compare expression="sleep">{image("critter_sleep", CRIT_X, CRIT_Y, CRIT_W, CRIT_H)}</Compare>'
               f'<Default>{image("critter_awake", CRIT_X, CRIT_Y, CRIT_W, CRIT_H)}</Default></Condition>')
    def crit_alpha(name, expr):
        return (f'<Group name="{name}" x="0" y="0" width="{S}" height="{S}" alpha="255">'
                f'<Transform target="alpha" value="{expr}"/>'
                + image(name, CRIT_X, CRIT_Y, CRIT_W, CRIT_H) + '</Group>')
    MIN, V = "[COMPLICATION.RANGED_VALUE_MIN]", "[COMPLICATION.RANGED_VALUE_VALUE]"
    critter = (crit_alpha("critter_jump", f"{MIN} &lt; 0 ? 255 : 0")
               + crit_alpha("critter_sleep", f"{MIN} &gt;= 0 &amp;&amp; {V} &gt;= 100 ? 255 : 0")
               + crit_alpha("critter_awake", f"{MIN} &gt;= 0 &amp;&amp; {V} &lt; 100 ? 255 : 0"))
    body = (group("h5_on", active + group("lab", labels) + pill(264, CORAL), active_only=True)
            + group("h5_aod", draw(arc(R5, 3, color="#FF82462F", transform=VAL)), aod_only=True)
            + group("critter", critter, alpha=255).replace(
                '<Group name="critter" x="0" y="0" width="450" height="450" alpha="255">',
                '<Group name="critter" x="0" y="0" width="450" height="450" alpha="255">'
                '<Variant mode="AMBIENT" target="alpha" value="110"/>'))
    return slot(0, "FiveHourComplication", (0, 0, S, S), body)

def weekly_slot():
    active = draw(arc(RW, TW, gradient=(SAND_FROM, SAND), transform=VAL)) + pill(306, SAND)
    return slot(1, "WeeklyComplication", (0, 0, S, S), group("wk_on", active, active_only=True))

def static_back():
    tracks = draw(arc(R5, T5, color="#FF221C19") + arc(RW, TW, color="#FF201C1A"))
    return image("bg", 0, 0, S, S) + group("tracks", tracks, active_only=True) + \
        group("tracks_aod", draw(arc(R5, 3, color="#FF1A1614")), aod_only=True)

def static_front():
    date = text(0, 104, S, 28, "%s %s %s", ["[DAY_OF_WEEK_S]", "[DAY_Z]", "[MONTH_S]"], 17, CORAL, "SEMI_BOLD")
    bottom = (image("ic_bat", 157, 346, 20, 12, tint=MUTE)
              + text(176, 338, 30, 28, "%s", ["[BATTERY_PERCENT]"], 15, MUTE, "NORMAL", "END")
              + text(206, 338, 14, 28, "%", [], 15, MUTE, "NORMAL", "START")
              + image("ic_steps", 232, 345, 14, 14, tint=MUTE)
              + text(250, 338, 90, 28, "%s", ["[STEP_COUNT]"], 15, MUTE, "NORMAL", "START"))
    clock_on = (f'<DigitalClock x="0" y="140" width="{S}" height="110">'
                f'<TimeText format="hh:mm" hourFormat="24" align="CENTER" x="0" y="0" width="{S}" height="110">'
                f'<Font family="barlow_light" size="112" color="{INK}"/></TimeText></DigitalClock>')
    clock_aod = clock_on.replace(f'color="{INK}"', 'color="#FF969290"')
    return (group("info", date + bottom, active_only=True)
            + group("clock_on", clock_on, active_only=True)
            + group("clock_aod", clock_aod, aod_only=True))

def watchface_xml():
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f'<WatchFace width="{S}" height="{S}" clipShape="CIRCLE">\n'
            '  <Metadata key="CLOCK_TYPE" value="DIGITAL"/>\n'
            '  <Metadata key="PREVIEW_TIME" value="10:08:32"/>\n'
            '  <Scene backgroundColor="#FF000000">\n'
            + static_back() + weekly_slot() + five_hour_slot() + static_front() +
            '\n  </Scene>\n</WatchFace>\n')

# --- statikus ívre írt címkék (TextCircular helyett kép: biztosan így jelenik meg) ---
def curved_label(path, items):
    Q = 4
    im = Image.new("RGBA", (S * Q, S * Q), (0, 0, 0, 0))
    for r, center, txt, size, col, wght in items:
        f = ImageFont.truetype(os.path.join(HERE, "res", "font", "barlow_semibold.ttf" if wght else "barlow_medium.ttf"), int(size * Q))
        tr = 2.4
        d0 = ImageDraw.Draw(im)
        widths = [d0.textlength(ch, font=f) / Q + tr for ch in txt]
        ang = center - math.degrees((sum(widths) - tr) / r) / 2
        for ch, cw in zip(txt, widths):
            mid = ang + math.degrees((cw - tr) / 2 / r)
            tile = Image.new("RGBA", (int(size * 2 * Q),) * 2, (0, 0, 0, 0))
            ImageDraw.Draw(tile).text((tile.width / 2, tile.height / 2), ch, font=f, fill=col, anchor="mm")
            tile = tile.rotate(-mid, resample=Image.BICUBIC)
            a = math.radians(mid - 90)
            x, y = C + r * math.cos(a), C + r * math.sin(a)
            im.paste(tile, (int(x * Q - tile.width / 2), int(y * Q - tile.height / 2)), tile)
            ang += math.degrees(cw / r)
    im.resize((S * 2, S * 2), Image.LANCZOS).save(path)

def main():
    draw_dir = os.path.join(HERE, "res", "drawable")
    for sub in ("raw", "xml", "drawable"):
        os.makedirs(os.path.join(HERE, "res", sub), exist_ok=True)
    # ívfeliratok: angol az alapértelmezett, magyar a drawable-hu mappában (az óra nyelvét követi)
    for folder, h5, wk in (("drawable", "5 HOUR", "WEEK"), ("drawable-hu", "5 ÓRA", "HETI")):
        d = os.path.join(HERE, "res", folder)
        os.makedirs(d, exist_ok=True)
        curved_label(os.path.join(d, "label_5ora.png"),
                     [(R5, -36, h5, 10, (196, 156, 134, 255), True), (RW - 10.5, -36, wk, 10, (150, 138, 124, 255), False)])
        curved_label(os.path.join(d, "label_5ora_dark.png"),
                     [(R5, -36, h5, 10, (70, 34, 20, 255), True), (RW - 10.5, -36, wk, 10, (150, 138, 124, 255), False)])
    prev = os.path.join(HERE, "preview_src.png")
    Image.open(prev).convert("RGBA").save(os.path.join(draw_dir, "preview.png"))
    with open(os.path.join(HERE, "res", "raw", "watchface.xml"), "w", encoding="utf-8") as f:
        f.write(watchface_xml())
    with open(os.path.join(HERE, "res", "xml", "watch_face_info.xml"), "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<WatchFaceInfo>\n  <Preview value="@drawable/preview"/>\n'
                '  <Editable value="true"/>\n  <MultipleInstancesAllowed value="false"/>\n</WatchFaceInfo>\n')
    with open(os.path.join(HERE, "AndroidManifest.xml"), "w", encoding="utf-8") as f:
        f.write(f'''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="{APP}.face" android:versionCode="3" android:versionName="1.0.0">
  <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="34"/>
  <uses-feature android:name="android.hardware.type.watch"/>
  <uses-permission android:name="android.permission.ACTIVITY_RECOGNITION"/>
  <application android:label="Claude Watch" android:hasCode="false">
    <meta-data android:name="com.google.android.wearable.standalone" android:value="true"/>
    <property android:name="com.google.wear.watchface.format.version" android:value="2"/>
    <property android:name="com.google.wear.watchface.format.publisher" android:value="feri"/>
  </application>
</manifest>
''')
    print("ok")

if __name__ == "__main__":
    main()
