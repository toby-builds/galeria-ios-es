import re, subprocess, sys, unicodedata

def plain(t):
    t = unicodedata.normalize('NFKD', t)
    return ''.join(c for c in t if not unicodedata.combining(c)).lower()

needle = plain(sys.argv[1])
subprocess.run(['adb','shell','uiautomator','dump','/sdcard/ui.xml'], capture_output=True)
subprocess.run(['adb','pull','/sdcard/ui.xml','/tmp/ui.xml'], capture_output=True)
try:
    xml = open('/tmp/ui.xml', encoding='utf-8', errors='ignore').read()
except OSError:
    print('NOXML'); sys.exit(1)
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    vals = []
    for attr in ('text','content-desc'):
        a = re.search(attr + r'="([^"]*)"', tag)
        if a: vals.append(a.group(1))
    if any(needle in plain(v) for v in vals):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if b:
            x = (int(b.group(1)) + int(b.group(3))) // 2
            y = (int(b.group(2)) + int(b.group(4))) // 2
            print(x, y); sys.exit(0)
print('NOFOUND'); sys.exit(1)
