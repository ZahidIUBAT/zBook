#!/usr/bin/env python3
"""Rebuilds docs/ZBOOK-FULL.md: the prose, then every source file, then the report.

Why this exists: the document is generated, and the generator used to live in /tmp, so
every session that needed it rewrote it from scratch — and each rewrite risked dropping a
section or renumbering the listing. It is a tool in the repository now, for the same
reason `tools/block-smoke.js` is: the thing that is easy to lose is the thing that has
already been lost twice.

What it does, in order:

1. **Keeps the prose.** Everything above `## 6. The source, file by file` is hand-written
   (§0 through §5) and is copied through untouched. The §6 heading and its own intro
   sentence are kept too; only the file listing under it is regenerated.
2. **Regenerates the source listing.** Every tracked text file, in `git ls-files` order,
   as a `### \\`path\\`` heading and a fenced block. Binary files and the keystore are
   named by their absence — one of them is a secret, and a release needs none of them.
   The fence language comes from the old listing where it already had one, so a
   regenerated block does not silently change from `kotlin` to `text`.
3. **Appends docs/RESEARCH_REPORT.md verbatim**, under §7, because that file is the
   history: the ecosystem survey, every release's reasoning, and the sources.

Run from the repository root:

    python3 tools/gen-full-doc.py

It is idempotent: running it twice produces the same bytes.
"""

import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DOC = os.path.join(ROOT, "docs/ZBOOK-FULL.md")
REPORT = os.path.join(ROOT, "docs/RESEARCH_REPORT.md")
ANCHOR = "## 6. The source, file by file"

REPORT_HEADING = """## 7. The research report, verbatim

The document below is `docs/RESEARCH_REPORT.md` exactly as it stands, and it is the other
half of the story: the survey of what already exists, every release's reasoning in its own
section, the measured sizes, and the sources. It is included whole rather than summarised
because a summary of a report is a second opinion nobody asked for.

---

"""

LANG = {
    ".yml": "yaml", ".yaml": "yaml", ".java": "java", ".js": "js", ".md": "markdown",
    ".kts": "kotlin", ".xml": "xml", ".json": "json", ".properties": "properties",
    ".pro": "text", ".gradle": "groovy", ".txt": "text", ".sh": "bash", ".py": "python",
}

BINARY = (".zip", ".jar", ".png", ".jpg", ".jpeg", ".webp", ".p12", ".keystore", ".apk")

# The document cannot contain itself, and it must not contain the signing keystore.
SKIP_EXACT = {"docs/ZBOOK-FULL.md"}


def tracked_files():
    listed = subprocess.run(["git", "ls-files"], cwd=ROOT, capture_output=True, text=True)
    if listed.returncode != 0:
        sys.exit("gen-full-doc: git ls-files failed — run this from the repository")
    paths = [p for p in listed.stdout.split("\n") if p]
    return [p for p in paths if not p.endswith(BINARY) and p not in SKIP_EXACT]


def main():
    doc = open(DOC, encoding="utf-8").read()
    if ANCHOR not in doc:
        sys.exit("gen-full-doc: the §6 heading is missing; refusing to guess a structure")

    front = doc[:doc.index(ANCHOR)]
    section = doc[doc.index(ANCHOR):]

    # The §6 heading plus its intro paragraph, up to the first file block.
    intro = section.split("\n### `")[0].rstrip("\n")

    # Fence languages already in use, keyed by path, so a rewrite keeps them.
    tags = dict(re.findall(r"^### `(.+?)`\n\n```(\S*)", doc, re.M))

    blocks = []
    for path in tracked_files():
        full = os.path.join(ROOT, path)
        try:
            with open(full, encoding="utf-8") as handle:
                text = handle.read()
        except UnicodeDecodeError:
            print("gen-full-doc: skipping non-UTF-8 file " + path, file=sys.stderr)
            continue
        language = tags.get(path) or LANG.get(os.path.splitext(path)[1], "text")
        if text.endswith("\n"):
            text = text[:-1]
        blocks.append("### `%s`\n\n```%s\n%s\n```\n" % (path, language, text))

    report = open(REPORT, encoding="utf-8").read().strip("\n")

    out = front + intro + "\n\n" + "\n".join(blocks) + "\n" + REPORT_HEADING + report + "\n"
    with open(DOC, "w", encoding="utf-8") as handle:
        handle.write(out)

    print("gen-full-doc: %d files, %d bytes" % (len(blocks), len(out.encode())))


if __name__ == "__main__":
    main()
