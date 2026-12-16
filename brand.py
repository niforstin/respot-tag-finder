"""Generate the manifest, colours and Brand.java from brand.json into a work directory."""
from pathlib import Path
import json, re, shutil, sys, xml.etree.ElementTree as ET

root = Path(__file__).resolve().parent
work = Path(sys.argv[1])
b = json.loads((root / 'brand.json').read_text())
assert re.fullmatch(r'\d+\.\d+\.\d+', b['version'])
assert isinstance(b['code'], int) and b['code'] > 0

ns = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('android', ns)
m = ET.parse(root / 'AndroidManifest.xml')
for k, v in [('package', b['applicationId']), ('{' + ns + '}versionCode', str(b['code'])), ('{' + ns + '}versionName', b['version'])]:
    m.getroot().set(k, v)
m.getroot().find('application').set('{' + ns + '}label', b['app'])
m.write(work / 'AndroidManifest.xml', encoding='utf-8')

shutil.copytree(root / 'res', work / 'res')
(work / 'res' / 'values' / 'brand.xml').write_text(
    '<resources><color name="deep">' + b['deep'] + '</color><color name="primary">' + b['accent'] + '</color></resources>')

code = ['package app.tagfinder.ap864097;', 'final class Brand {']
for name in ['accent', 'strong', 'ink', 'muted', 'pale', 'pressed', 'faint', 'deep']:
    assert re.fullmatch('#[0-9A-Fa-f]{6}', b[name])
    code.append('    static final int ' + name.upper() + '=0xff' + b[name][1:] + ';')
for name, key in [('VERSION', 'version'), ('ID', 'applicationId'), ('LABEL', 'app')]:
    code.append('    static final String ' + name + '=' + json.dumps(b[key]) + ';')
code += ['    static final int LOGO=R.mipmap.launcher;', '    static final boolean SQUARE=true;', '}']
(work / 'Brand.java').write_text('\n'.join(code) + '\n')

print('Tag-Finder-' + b['version'] + '.apk')
