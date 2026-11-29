"""Evidence ZIPs left the git tree (docs/evidence/ARCHIVE.json); fetch one back into place when missing.

Callers keep their own digest checks, which still apply to a downloaded copy.
"""
from pathlib import Path
import shutil
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
RELEASE = 'https://github.com/Wayne1145/starbridge/releases/download/qa-evidence-archive/'


def ensure(archive):
    archive = Path(archive)
    if archive.is_file():
        return archive
    relative = archive.resolve().relative_to(ROOT).as_posix()
    archive.parent.mkdir(parents=True, exist_ok=True)
    partial = archive.with_name(archive.name + '.part')
    with urllib.request.urlopen(RELEASE + relative.replace('/', '__'), timeout=300) as source, partial.open('wb') as out:
        shutil.copyfileobj(source, out)
    partial.replace(archive)
    return archive
