#!/usr/bin/env python3
"""Regenerate widget_2/widget_3 card rows.

Card = FrameLayout: decor overlay (behind text), content, sun-dot overlay.
Time row alignment: the whole row is bottom-aligned and the condition
text carries bottom padding equal to the descent difference between the
big time digits and the small condition text, so the condition's letter
bottom sits exactly on the time digits' bottom (the preview's textbbox
baseline rule), in both 2-card and 3-card widths.
"""
import os, re
os.chdir(os.path.dirname(os.path.abspath(__file__)))

def card(idx, narrow, margin, example=True):
    pad = 12 if narrow else 14
    decor_w, decor_h = (54, 28) if narrow else (72, 37)
    name_w = 82 if narrow else 128
    name_sp, icon = (15, 15) if narrow else (16, 17)
    meta_sp = 9.5 if narrow else 10
    time_sp = 31
    wicon, wtemp_sp, wcond_sp = (15, 12.5, 8.5) if narrow else (17, 14.5, 9.5)
    # descent(time) - descent(cond): ~0.21em each -> pad cond bottom by diff
    cond_pad = 5 if narrow else 6
    div_h = 30 if narrow else 38
    div_mb = 5 if narrow else 8
    halo, bigicon = (72, 58) if narrow else (108, 88)
    meta_gap = 6 if narrow else 10
    m = ' android:layout_marginStart="8dp"' if margin else ''
    ex = {1: ("BARCELONA","SPAIN","27 DEC · -7H","15:58","14°","CLOUDY","ic_barcelona_day","ic_cloud","bg_card_cloudy"),
          2: ("DEVINE","TEXAS, USA","27 DEC · -14H","08:58","8°","CLEAR","ic_devine_day","ic_sun","bg_card_morning"),
          3: ("KAOHSIUNG","TAIWAN","27 DEC · HOME","22:58","15°","OVERCAST","ic_kaohsiung","ic_cloud","bg_card_home_night")}[idx]
    if narrow and idx == 1:
        ex = ("KAOHSIUNG","TAIWAN","27 DEC · HOME","22:58","15°","OVERCAST","ic_kaohsiung","ic_cloud","bg_card_home_night")
    if narrow and idx == 2:
        ex = ("BARCELONA","SPAIN","27 DEC · -7H","15:58","14°","CLOUDY","ic_barcelona_day","ic_cloud","bg_card_cloudy")
    if narrow and idx == 3:
        ex = ("DEVINE","TEXAS, USA","27 DEC · -14H","08:58","8°","CLEAR","ic_devine_day","ic_sun","bg_card_morning")
    nm,ct,dt,tm,wt,wc,ci,wi,bg = ex
    decor_ex = {"BARCELONA": "decor_clouds", "DEVINE": "decor_sun",
                "KAOHSIUNG": "decor_clouds"}.get(nm, "decor_clouds")
    decor_vis = "visible" if example else "gone"
    if not example:
        nm,ct,dt,tm,wt,wc = "","","-- ---","--:--","--°","—"
        ci = "ic_city_day"; wi = "ic_cloud_day"; bg = "bg_card_cloudy"
    return f'''        <FrameLayout android:id="@+id/card{idx}" android:layout_width="0dp" android:layout_height="match_parent"
            android:layout_weight="1"{m} android:background="@drawable/{bg}">
            <FrameLayout android:id="@+id/c{idx}_decorbox" android:layout_width="match_parent" android:layout_height="match_parent">
                <ImageView android:id="@+id/c{idx}_decor" android:layout_width="{decor_w}dp" android:layout_height="{decor_h}dp"
                    android:layout_gravity="top|end" android:clickable="false" android:focusable="false" android:src="@drawable/{decor_ex}" android:visibility="{decor_vis}"/>
            </FrameLayout>
            <LinearLayout android:id="@+id/c{idx}_content" android:layout_width="match_parent" android:layout_height="match_parent"
                android:orientation="vertical" android:paddingStart="{pad}dp" android:paddingEnd="{pad}dp" android:paddingTop="10dp" android:paddingBottom="8dp">
                <LinearLayout android:id="@+id/c{idx}_namerow" android:layout_width="match_parent" android:layout_height="wrap_content"
                    android:orientation="horizontal" android:gravity="center_vertical" android:layout_marginEnd="{30 if not narrow else 12}dp">
                    <TextView android:id="@+id/c{idx}_name" android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1"
                        android:text="{nm}" android:textSize="{name_sp}sp" android:textStyle="bold" android:maxLines="1" android:singleLine="true" android:ellipsize="end" android:includeFontPadding="false"/>
                    <ImageView android:id="@+id/c{idx}_icon" android:layout_width="{icon}dp" android:layout_height="{icon}dp"
                        android:layout_marginStart="4dp" android:src="@drawable/{ci}"/>
                </LinearLayout>
                <LinearLayout android:id="@+id/c{idx}_metarow" android:layout_width="match_parent" android:layout_height="wrap_content"
                    android:orientation="horizontal" android:gravity="center_vertical" android:layout_marginTop="3dp">
                    <TextView android:id="@+id/c{idx}_country" android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1"
                        android:text="{ct}" android:textSize="{meta_sp}sp" android:textStyle="bold" android:maxLines="1" android:singleLine="true" android:ellipsize="end" android:includeFontPadding="false"/>
                    <TextView android:id="@+id/c{idx}_date" android:layout_width="wrap_content" android:layout_height="wrap_content"
                        android:layout_marginStart="{meta_gap}dp" android:gravity="end" android:text="{dt}" android:textSize="{meta_sp}sp" android:textStyle="bold" android:maxLines="1" android:singleLine="true" android:ellipsize="end" android:includeFontPadding="false"/>
                </LinearLayout>
                <TextView android:id="@+id/c{idx}_divider" android:layout_width="match_parent" android:layout_height="1dp"
                    android:layout_marginTop="6dp" android:layout_marginBottom="1dp" android:background="@drawable/bg_divider_day"/>
                <TextView android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="0.12"/>
                <FrameLayout android:id="@+id/c{idx}_stage" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:visibility="gone" android:clipChildren="false">
                    <TextView android:id="@+id/c{idx}_halo" android:layout_width="{halo}dp" android:layout_height="{halo}dp"
                        android:layout_gravity="center" android:background="@drawable/bg_card_halo"/>
                    <ImageView android:id="@+id/c{idx}_bigicon" android:layout_width="{bigicon}dp" android:layout_height="{bigicon}dp"
                        android:layout_gravity="center" android:alpha="0.20" android:clickable="false" android:focusable="false" android:src="@drawable/{wi}"/>
                </FrameLayout>
                <LinearLayout android:id="@+id/c{idx}_timerow" android:layout_width="match_parent" android:layout_height="wrap_content"
                    android:orientation="horizontal" android:gravity="bottom" android:baselineAligned="false" android:minHeight="{38 if not narrow else 30}dp">
                    <TextView android:id="@+id/c{idx}_time" android:layout_width="wrap_content" android:layout_height="wrap_content"
                        android:layout_gravity="bottom" android:includeFontPadding="false"
                        android:text="{tm}" android:textSize="{time_sp}sp" android:maxLines="1" android:singleLine="true" android:ellipsize="end" android:fontFeatureSettings="tnum"/>
                    <TextView android:id="@+id/c{idx}_vdivider" android:layout_width="2dp" android:layout_height="{div_h}dp"
                        android:layout_gravity="bottom" android:layout_marginBottom="{div_mb}dp" android:layout_marginStart="4dp" android:layout_marginEnd="4dp" android:background="@drawable/bg_accent_day"/>
                    <LinearLayout android:id="@+id/c{idx}_wcol" android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1"
                        android:layout_gravity="bottom" android:orientation="vertical">
                        <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:gravity="center_vertical">
                            <ImageView android:id="@+id/c{idx}_wicon" android:layout_width="{wicon}dp" android:layout_height="{wicon}dp" android:src="@drawable/{wi}"/>
                            <TextView android:id="@+id/c{idx}_wtemp" android:layout_width="wrap_content" android:layout_height="wrap_content"
                                android:layout_marginStart="2dp" android:includeFontPadding="false"
                                android:text="{wt}" android:textSize="{wtemp_sp}sp" android:textStyle="bold" android:maxLines="1" android:singleLine="true" android:ellipsize="end"/>
                        </LinearLayout>
                        <TextView android:id="@+id/c{idx}_wcond" android:layout_width="match_parent" android:layout_height="wrap_content"
                            android:includeFontPadding="false" android:paddingBottom="{cond_pad}dp"
                            android:text="{wc}" android:textSize="{wcond_sp}sp" android:textStyle="bold" android:maxLines="1" android:singleLine="true" android:ellipsize="end"/>
                    </LinearLayout>
                </LinearLayout>
                <LinearLayout android:id="@+id/c{idx}_timerow_v" android:layout_width="match_parent" android:layout_height="wrap_content"
                    android:orientation="vertical" android:visibility="gone">
                    <TextView android:id="@+id/c{idx}_time_v" android:layout_width="match_parent" android:layout_height="wrap_content"
                        android:includeFontPadding="false" android:text="{tm}" android:textSize="{time_sp}sp"
                        android:maxLines="1" android:singleLine="true" android:ellipsize="end" android:fontFeatureSettings="tnum"/>
                    <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content"
                        android:orientation="horizontal" android:gravity="center_vertical" android:layout_marginTop="2dp">
                        <ImageView android:id="@+id/c{idx}_wicon_v" android:layout_width="{wicon}dp" android:layout_height="{wicon}dp" android:src="@drawable/{wi}"/>
                        <TextView android:id="@+id/c{idx}_wtemp_v" android:layout_width="wrap_content" android:layout_height="wrap_content"
                            android:layout_marginStart="2dp" android:includeFontPadding="false"
                            android:text="{wt}" android:textSize="{wtemp_sp}sp" android:textStyle="bold"
                            android:maxLines="1" android:singleLine="true" android:ellipsize="end"/>
                        <TextView android:id="@+id/c{idx}_wcond_v" android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1"
                            android:layout_marginStart="4dp" android:includeFontPadding="false"
                            android:text="{wc}" android:textSize="{wcond_sp}sp" android:textStyle="bold"
                            android:maxLines="1" android:singleLine="true" android:ellipsize="end"/>
                    </LinearLayout>
                </LinearLayout>
                <TextView android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="0.18"/>
            </LinearLayout>
            <FrameLayout android:id="@+id/c{idx}_sunbox" android:layout_width="match_parent" android:layout_height="match_parent">
                <ImageView android:id="@+id/c{idx}_sun" android:layout_width="10dp" android:layout_height="10dp"
                    android:layout_gravity="top|start" android:clickable="false" android:focusable="false" android:src="@drawable/decor_sundot" android:visibility="gone"/>
            </FrameLayout>
        </FrameLayout>'''

EXAMPLE_HEAD = {
    "local_place": "LANTIAN VILLAGE · TAIWAN", "local_temp": "15°",
    "local_lo": "13°", "local_hi": "19°", "local_cond": "OVERCAST · FEELS 14°",
    "local_date": "SUN 27 DEC", "flip_h": "23", "flip_m": "55",
    "chip_feels": "FEELS 14°", "chip_rain": "RAIN 2%",
    "chip_sunset": "SUNSET 17:22",
}
PLACEHOLDERS = [
    ("LANTIAN VILLAGE · TAIWAN", ""), ("15°", "--°"), ("13°", "--°"),
    ("19°", "--°"), ("OVERCAST · FEELS 14°", "—"), ("SUN 27 DEC", "--- -- ---"),
    ('android:text="23"', 'android:text="--"'),
    ('android:text="55"', 'android:text="--"'),
    ("FEELS 14°", "FEELS --°"), ("RAIN 2%", "RAIN --%"),
    ("SUNSET 17:22", "SUNSET --:--"),
]

def head_for(fname, example):
    src = open(fname).read()
    head = src.split('    <LinearLayout android:id="@+id/card_row"')[0]
    if head == src:  # pre-v1.12 layout
        head = src.split('    <LinearLayout android:layout_width="match_parent" android:layout_height="0dp"')[0]
    # ids for responsive control + a weighted spacer so extra height is
    # shared between the top section and the card row, not dumped in one gap
    if 'widget_root' not in head:
        head = head.replace('<LinearLayout xmlns:android=',
                            '<LinearLayout android:id="@+id/widget_root" xmlns:android=', 1)
    # v1.12 compact default: content block is vertically centred in
    # the panel, so extra height becomes balanced top/bottom space
    # instead of stretching the cards.
    head = head.replace('android:orientation="vertical" android:padding="12dp"',
                        'android:orientation="vertical" android:gravity="center_vertical" android:padding="12dp"', 1)
    # Transparent root centres a wrap-content panel: the scrim frame
    # wraps only the content, surplus height stays truly blank (and
    # click-free) instead of stretching the panel background.
    if 'content_panel' not in head:
        head = head.replace(
            'android:orientation="vertical" android:gravity="center_vertical" android:padding="12dp" android:background="@drawable/bg_scrim">',
            'android:orientation="vertical" android:gravity="center_vertical">\n'
            '    <LinearLayout android:id="@+id/content_panel" android:layout_width="match_parent" android:layout_height="wrap_content"'
            ' android:orientation="vertical" android:padding="12dp" android:background="@drawable/bg_scrim">', 1)
    head = head.replace('    <TextView android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="0.22"/>\n', '')
    if 'chips_row' not in head:
        head = head.replace(
            '<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:layout_marginTop="12dp">',
            '    <LinearLayout android:id="@+id/chips_row" android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:layout_marginTop="12dp">')
    if 'local_capsule' not in head:
        head = head.replace('<LinearLayout android:layout_width="34dp"',
                            '<LinearLayout android:id="@+id/local_capsule" android:layout_width="34dp"', 1)
    # Left text column is 0dp+weight=1 (already in XML) and the temp
    # itself is 0dp+weight=1 so the capsule/flip column on the right
    # always keeps its width; key texts get the no-wrap four-piece.
    head = head.replace('android:id="@+id/local_temp" android:layout_width="wrap_content"',
                        'android:id="@+id/local_temp" android:layout_width="0dp" android:layout_weight="1"')
    for vid in ("local_place", "local_temp", "local_cond", "local_lo",
                "local_hi", "local_date", "flip_h", "flip_m",
                "chip_feels", "chip_rain", "chip_sunset"):
        def _fix(m):
            tag = m.group(1)
            for attr in ('android:maxLines="1"', 'android:singleLine="true"',
                         'android:ellipsize="end"',
                         'android:includeFontPadding="false"'):
                if attr.split('=')[0] not in tag:
                    tag += ' ' + attr
            return tag + m.group(2)
        head = re.sub(r'(android:id="@\+id/' + vid + r'"[^>]*?)(/?>)',
                      _fix, head, flags=re.S)
    if example:
        for vid, text in EXAMPLE_HEAD.items():
            head = re.sub(r'(android:id="@\+id/' + vid + r'"[^>]*?android:text=")[^"]*(")',
                          r'\g<1>' + text + r'\g<2>', head, flags=re.S)
    else:
        for a, b in PLACEHOLDERS:
            head = head.replace(a, b)
    return head

for fname, n, narrow, example in [("res/layout/widget_2.xml", 2, False, False),
                                  ("res/layout/widget_3.xml", 3, True, False),
                                  ("res/layout/widget_preview.xml", 2, False, True)]:
    base = "res/layout/widget_2.xml" if fname.endswith("widget_preview.xml") else fname
    head = head_for(base, example)
    cards = "\n".join(card(i + 1, narrow, i > 0, example) for i in range(n))
    out = (head
           + '    <LinearLayout android:id="@+id/card_row" android:layout_width="match_parent" android:layout_height="98dp"'
             ' android:orientation="horizontal" android:layout_marginTop="10dp">\n'
           + cards + "\n    </LinearLayout>\n    </LinearLayout>\n</LinearLayout>\n")
    if example:  # picker preview is the compact 4x2 look: no chips
        out = out.replace('android:id="@+id/chips_row"',
                          'android:id="@+id/chips_row" android:visibility="gone"', 1)
    open(fname, "w").write(out)
    print(fname, "cards", n, "example" if example else "placeholder")
