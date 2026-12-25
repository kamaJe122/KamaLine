"""產生給使用者看的更新說明：只有中文重點，沒有提交署名、內部連結。"""
import os
import re
import subprocess

FILE = "更新說明.md"


def changed(before: str) -> bool:
    """這次推送有沒有改到更新說明。"""
    if not re.fullmatch(r"[0-9a-f]{40}", before) or set(before) == {"0"}:
        return os.path.exists(FILE)
    r = subprocess.run(["git", "-c", "core.quotepath=off", "diff", "--name-only", before, "HEAD"], capture_output=True, text=True)
    return FILE in r.stdout.splitlines()


def top_section(text: str) -> str:
    parts = re.split(r"^## .*$", text, flags=re.M)
    return parts[1].strip() if len(parts) > 1 else ""


def clean(message: str) -> str:
    bad = re.compile(r"^[A-Za-z][A-Za-z-]*(-By|-Session|-Id): |Generated with|claude\.ai/|^Merge (pull request|branch)", re.I)
    lines = [x.rstrip() for x in message.splitlines() if not bad.search(x.strip())]
    return re.sub(r"\n{3,}", "\n\n", "\n".join(lines)).strip()


notes = top_section(open(FILE, encoding="utf-8").read()) if changed(os.environ.get("BEFORE", "")) else ""
print(notes or clean(os.environ.get("MESSAGE", "")) or "小幅修正")
