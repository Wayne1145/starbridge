"""Fly one station voyage on a disposable copy of a prepared dedicated server, then reopen its save."""
import argparse
import json
import re
import shutil
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def start(run, java, heap, mode, limit):
    args = next((run / 'libraries/net/minecraftforge/forge').glob('*/win_args.txt' if java.endswith('.exe') else '*/unix_args.txt'))
    command = [java, f'-Xmx{heap}', f'-Dstarbridge.stationVoyageQa={mode}', f'@{args.relative_to(run).as_posix()}', 'nogui']
    with (run / f'console-{mode}.log').open('wb') as console:
        subprocess.run(command, cwd=run, stdin=subprocess.DEVNULL, stdout=console, stderr=subprocess.STDOUT, timeout=limit)
    result = run / f'station-voyage-{mode}.json'
    if not result.is_file():
        raise SystemExit(f'{mode}: the server stopped without a result, see {run / f"console-{mode}.log"}')
    proof = json.loads(result.read_text(encoding='utf-8'))
    print(mode, json.dumps(proof, ensure_ascii=False, indent=2))
    if proof['result'] != 'PASS':
        raise SystemExit(1)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--server', type=Path, required=True, help='prepared server with Forge, the original mods and eula.txt')
    parser.add_argument('--run', type=Path, required=True, help='new directory for the disposable copy')
    parser.add_argument('--java', required=True)
    parser.add_argument('--mod', type=Path, default=ROOT / 'build/libs/starbridge-1.20.1-0.3.0-dev.jar')
    parser.add_argument('--dock', type=Path, default=ROOT / 'build/libs/starbridge-dock-1.7.10-0.3.0-dev.jar')
    parser.add_argument('--heap', default='2g')
    parser.add_argument('--limit', type=int, default=900, help='seconds per server start')
    parser.add_argument('--crew', action='store_true', help='fly the survival crew instead')
    parser.add_argument('--seats', action='store_true', help='only leave and rejoin the game in every Galacticraft vehicle')
    parser.add_argument('--faults', action='store_true', help='only check what goes wrong around the helm')
    parser.add_argument('--storm', action='store_true', help='press everything in random order, then stop and resume in the middle of a voyage')
    parser.add_argument('--monsters', action='store_true', help='check that the monsters of the Moon survive there')
    options = parser.parse_args()
    if options.run.exists():
        raise SystemExit(f'{options.run} already exists')
    shutil.copytree(options.server, options.run, ignore=shutil.ignore_patterns('world', 'logs', 'crash-reports'))
    for folder in ('mods', 'retrofit/mods'):
        for old in (options.run / folder).glob('starbridge-*.jar'):
            old.unlink()
    shutil.copy2(options.mod, options.run / 'mods')
    shutil.copy2(options.dock, options.run / 'retrofit/mods')
    shutil.copy2(ROOT / 'build/qa/station-voyage/starbridge-station-voyage-qa-1.0.jar', options.run / 'mods')
    (options.run / 'starbridge-disposable-station.fixture').touch()
    settings = options.run / 'server.properties'
    text = re.sub(r'(?m)^server-ip=.*$', 'server-ip=127.0.0.1', settings.read_text(encoding='utf-8'))
    settings.write_text(text, encoding='utf-8')
    for mode in ('crew',) if options.crew else ('seats',) if options.seats else ('faults',) if options.faults else ('monsters',) if options.monsters else ('storm', 'resume') if options.storm else ('fly', 'reopen'):
        start(options.run, options.java, options.heap, mode, options.limit)


if __name__ == '__main__':
    main()
