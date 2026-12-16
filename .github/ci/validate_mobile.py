"""Fast source/resource gate, not an Android compilation or device rendering test."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[2]
app = root / 'app/src/main'
source = app / 'java/com/prism/music'
res = app / 'res'
xml_count = 0
for f in res.rglob('*.xml'):
    ET.parse(f)
    xml_count += 1
ET.parse(app / 'AndroidManifest.xml')
base_names = set()
for f in (res / 'values').glob('*.xml'):
    for node in ET.parse(f).getroot():
        if node.tag in ('string', 'plurals', 'string-array') and node.get('name'):
            key = (node.tag, node.get('name'))
            assert key not in base_names, f'duplicate resource {key} in {f}'
            base_names.add(key)
for name in ('bp_top_picks', 'bp_find_your_mood', 'bp_discover_music', 'bp_top_picks_empty', 'bp_podcast_download_empty', 'podcast'):
    assert ('string', name) in base_names, f'missing string {name}'
activity = (source / 'MainActivity.kt').read_text()
player = (source / 'ui/player/NowPlaying.kt').read_text()
library = (source / 'ui/screens/LibraryScreen.kt').read_text()
home = (source / 'ui/screens/HomeScreen.kt').read_text()
assert 'NavTab.PODCASTS -> Tab(Routes.PODCASTS, label, PrismIcons.Radio, PrismIcons.Radio)' in activity
assert 'collectionComposable(Routes.PODCAST_DOWNLOADS)' in activity
assert 'collectionComposable(Routes.TOP_PICKS)' in activity
assert 'HorizontalPager(' not in library
assert 'HomeSections.TOP_PICKS -> TopPicksShelf' in home
assert 'HomeSections.MOODS ->' in home
assert 'Box(Modifier.fillMaxSize().glassSource(playerHaze' not in activity
assert 'Modifier.glassSource(menuHaze, true, PlayerFallbackBackdrop)' in player
assert 'NowPlayingScreen(menuHaze = playerHaze.takeIf { playerSamples })' in activity
for line in (root / '.github/ci/mobile-targeted-tests.txt').read_text().splitlines():
    line = line.strip()
    if not line or line.startswith('#'):
        continue
    cls = line.rsplit('.', 1)[1]
    f = root / 'app/src/test/java' / Path(*line.split('.')).with_suffix('.kt')
    assert f.is_file() and re.search(r'\bclass\s+' + re.escape(cls) + r'\b', f.read_text()), f'missing targeted test {line}'
print(f'PASS: {xml_count} resource XML files, manifest, discovery resources, route and underlay source contracts, targeted test inventory')
