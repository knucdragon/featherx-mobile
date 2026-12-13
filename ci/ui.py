#!/usr/bin/env python3
"""uiautomator 화면 정보에서 글자를 찾아 가운데 좌표를 출력 (자동 시험용).
사용: ui.py dump.xml find "글자"      → "x y" (없으면 아무것도 출력 안 함)
      ui.py dump.xml code              → 화면의 6자리 숫자 (페어링 코드)
"""
import re
import sys
import xml.etree.ElementTree as ET

path, cmd = sys.argv[1], sys.argv[2]
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)
nodes = list(root.iter('node'))
if cmd == 'find':
    want = sys.argv[3].lower()
    for n in nodes:
        t = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
        if want in t.lower():
            m = re.findall(r'\d+', n.get('bounds', ''))
            if len(m) == 4:
                x1, y1, x2, y2 = map(int, m)
                print((x1 + x2) // 2, (y1 + y2) // 2)
                break
elif cmd == 'exact':
    want = sys.argv[3].lower()
    for n in nodes:
        if (n.get('text') or '').strip().lower() == want:
            m = re.findall(r'\d+', n.get('bounds', ''))
            if len(m) == 4:
                x1, y1, x2, y2 = map(int, m)
                print((x1 + x2) // 2, (y1 + y2) // 2)
                break
elif cmd == 'code':
    for n in nodes:
        t = (n.get('text') or '').replace(' ', '')
        if re.fullmatch(r'\d{6}', t):
            print(t)
            break
