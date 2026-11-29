"""Console icons (own simple silhouettes, no logos): body filled, details cut out via mask.
Writes <name>.svg (green, for reference) and white PNGs into ../../assets/icons/."""
import os, subprocess

def svg(body, holes):
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="64" height="64" viewBox="0 0 64 64">
<defs><mask id="m"><rect width="64" height="64" fill="#000"/><g fill="#fff">{body}</g><g fill="#000">{holes}</g></mask></defs>
<rect width="64" height="64" fill="COLOR" mask="url(#m)"/></svg>'''

def dpad(cx, cy, s=4.5, w=3):
    return f'<rect x="{cx-s}" y="{cy-w/2}" width="{2*s}" height="{w}"/><rect x="{cx-w/2}" y="{cy-s}" width="{w}" height="{2*s}"/>'

def circ(cx, cy, r): return f'<circle cx="{cx}" cy="{cy}" r="{r}"/>'

icons = {
  # original handheld: tall body, big rounded lower-right corner
  'gb': svg('<path d="M14,3 H50 Q53,3 53,6 V48 Q53,61 40,61 H14 Q11,61 11,58 V6 Q11,3 14,3 Z"/>',
            '<rect x="16" y="8" width="32" height="25" rx="2"/>' + dpad(22, 45) + circ(41, 47, 3) + circ(47, 42, 3)
            + '<rect x="26" y="54" width="5" height="2" rx="1"/><rect x="33" y="54" width="5" height="2" rx="1"/>'),
  # color handheld: shorter body, rounded bottom, centred screen with colour dots
  'gbc': svg('<path d="M15,4 H49 Q52,4 52,7 V44 Q52,60 32,60 Q12,60 12,44 V7 Q12,4 15,4 Z"/>',
             '<rect x="17" y="9" width="30" height="23" rx="2"/>' + dpad(22, 44) + circ(41, 46, 3) + circ(47, 41, 3)
             + circ(25, 55, 1.4) + circ(32, 56, 1.4) + circ(39, 55, 1.4)),
  # wide handheld with rounded ends
  'gba': svg('<path d="M14,14 H50 Q62,14 62,32 Q62,50 50,50 H14 Q2,50 2,32 Q2,14 14,14 Z"/>',
             '<rect x="19" y="19" width="26" height="19" rx="2"/>' + dpad(10, 30, 4, 2.6) + circ(54, 28, 2.6) + circ(49, 33, 2.6)
             + '<rect x="27" y="43" width="4" height="2" rx="1"/><rect x="33" y="43" width="4" height="2" rx="1"/>'),
  # wide handheld, screen centre, start button
  'gg': svg('<path d="M12,16 H52 Q62,16 62,32 Q62,48 52,48 H12 Q2,48 2,32 Q2,16 12,16 Z"/>',
            '<rect x="18" y="20" width="28" height="22" rx="2"/>' + dpad(10, 32, 4, 2.6) + circ(55, 34, 2.4) + circ(50, 30, 2.4)
            + circ(55, 23, 1.6)),
  # flat rectangular pad
  'nes': svg('<rect x="3" y="20" width="58" height="24" rx="3"/>',
             dpad(14, 32, 5.5, 3.4) + '<rect x="25" y="34" width="6" height="3" rx="1.5"/><rect x="33" y="34" width="6" height="3" rx="1.5"/>'
             + circ(46, 34, 3.4) + circ(55, 34, 3.4)),
  # dog-bone pad, four buttons in a diamond
  'snes': svg('<path d="M18,18 H46 Q61,18 61,32 Q61,46 46,46 H18 Q3,46 3,32 Q3,18 18,18 Z"/>',
              dpad(17, 32, 5.5, 3.4) + '<rect x="26" y="33" width="5" height="2.6" rx="1.3"/><rect x="33" y="33" width="5" height="2.6" rx="1.3"/>'
              + circ(47, 25, 2.8) + circ(47, 39, 2.8) + circ(41, 32, 2.8) + circ(53, 32, 2.8)),
  # crescent three-button pad
  'md': svg('<path d="M6,26 Q6,14 20,14 H44 Q58,14 58,26 L56,44 Q54,52 46,50 L38,46 H26 L18,50 Q10,52 8,44 Z"/>',
            dpad(18, 28, 5.5, 3.4) + circ(38, 31, 3) + circ(45, 29, 3) + circ(52, 27, 3) + '<rect x="28" y="20" width="7" height="2.6" rx="1.3"/>'),
  # square pad with two buttons
  'sms': svg('<rect x="6" y="18" width="52" height="28" rx="4"/>',
             dpad(18, 32, 6, 3.6) + '<rect x="38" y="28" width="7" height="7" rx="1"/><rect x="48" y="28" width="7" height="7" rx="1"/>'),
}

base = os.path.dirname(os.path.abspath(__file__))
out = os.path.join(base, '..', '..', 'assets', 'icons')
for name, s in icons.items():
    open(os.path.join(base, name + '.svg'), 'w').write(s.replace('COLOR', '#33ff33'))
    tmp = os.path.join(base, '_w.svg')
    open(tmp, 'w').write(s.replace('COLOR', '#ffffff'))
    subprocess.check_call(['rsvg-convert', '-w', '96', '-h', '96', tmp, '-o', os.path.join(out, 'sys_' + name + '.png')])
    os.remove(tmp)
print('ok', sorted(icons))
