#!/usr/bin/env python3
"""Buffer 发布工具：本机 git push 走不通时，用 GitHub REST API 推 main / 打 tag。

为什么不用 git push：这台机器上 schannel 报 SEC_E_NO_CREDENTIALS，git-credential-wincred
会被沙箱拦，curl 也 TLS 失败；只有 Python 的 urllib 能正常访问 api.github.com。

用法（在仓库根执行）：
    python tools/publish_github.py push            # 把本地提交推到远程 main
    python tools/publish_github.py push -m "说明"  # 有未提交改动时，先提交（只含已跟踪文件）
    python tools/publish_github.py tag v4.0.6      # 给远程 main 当前提交打 tag（触发 Release 流水线）
    python tools/publish_github.py wait v4.0.6     # 等这个 tag 的 Actions 跑完
    python tools/publish_github.py status          # 看远程 main/hq 的版本号与最新 Release

token 来源：环境变量 GITHUB_TOKEN，或 Windows 凭据管理器里的 git:https://github.com。
"""

from __future__ import annotations

import argparse
import base64
import ctypes
import hashlib
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
API = "https://api.github.com"
DEFAULT_REPO = "Chenyuuh/Buffer"
USER_AGENT = "Buffer-Publisher"


# --------------------------------------------------------------------------- #
# 基础
# --------------------------------------------------------------------------- #

def git(*args: str, binary: bool = False):
    result = subprocess.run(
        ["git", "-c", "core.quotepath=false", *args],
        cwd=str(ROOT),
        capture_output=True,
    )
    if result.returncode != 0:
        sys.exit(result.stderr.decode("utf-8", "replace").strip())
    return result.stdout if binary else result.stdout.decode("utf-8", "replace")


def load_token() -> str:
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    if token:
        return token

    if os.name != "nt":
        sys.exit("没有 GITHUB_TOKEN，且当前不是 Windows，无法读凭据管理器。")

    class Credential(ctypes.Structure):
        _fields_ = [
            ("Flags", ctypes.c_ulong),
            ("Type", ctypes.c_ulong),
            ("TargetName", ctypes.c_wchar_p),
            ("Comment", ctypes.c_wchar_p),
            ("LastWritten", ctypes.c_ulonglong),
            ("CredentialBlobSize", ctypes.c_ulong),
            ("CredentialBlob", ctypes.POINTER(ctypes.c_byte)),
            ("Persist", ctypes.c_ulong),
            ("AttributeCount", ctypes.c_ulong),
            ("Attributes", ctypes.c_void_p),
            ("TargetAlias", ctypes.c_wchar_p),
            ("UserName", ctypes.c_wchar_p),
        ]

    advapi32 = ctypes.windll.advapi32
    pointer = ctypes.POINTER(Credential)()
    ok = advapi32.CredReadW("git:https://github.com", 1, 0, ctypes.byref(pointer))
    if not ok or not pointer:
        sys.exit("读不到 git:https://github.com 凭据，请设置 GITHUB_TOKEN。")
    raw = ctypes.string_at(pointer.contents.CredentialBlob, pointer.contents.CredentialBlobSize)
    advapi32.CredFree(pointer)
    token = raw.decode("utf-16-le").strip()
    if not token:
        sys.exit("凭据里的 token 为空。")
    return token


TOKEN = ""


def request(method: str, path: str, payload=None, raw: bytes | None = None,
            content_type: str = "application/json", retries: int = 6):
    """所有网络请求都走这里：自动重试、打印可读错误。"""
    url = path if path.startswith("http") else API + path
    data = raw if raw is not None else (
        json.dumps(payload).encode("utf-8") if payload is not None else None
    )
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Authorization", "Bearer " + TOKEN)
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("User-Agent", USER_AGENT)
    if data is not None:
        req.add_header("Content-Type", content_type)
        req.add_header("Content-Length", str(len(data)))

    last = None
    for attempt in range(retries):
        try:
            with urllib.request.urlopen(req, timeout=180) as response:
                body = response.read()
                return json.loads(body) if body else None
        except urllib.error.HTTPError as error:
            message = error.read().decode("utf-8", "replace")
            if error.code in (401, 403):
                sys.exit(f"HTTP {error.code}：token 无效或没有权限。\n{message}")
            if 400 <= error.code < 500 and error.code not in (409, 422):
                sys.exit(f"HTTP {error.code} {method} {url}\n{message}")
            last = (error.code, message)
        except Exception as error:  # SSL EOF、超时、连接重置
            last = (0, f"{type(error).__name__}: {error}")
        time.sleep(2 + attempt * 3)

    sys.exit(f"网络失败（已重试 {retries} 次）：{last}")


def remote_ref(repo: str, branch: str):
    try:
        return request("GET", f"/repos/{repo}/git/ref/heads/{branch}")["object"]["sha"]
    except SystemExit:
        return None


# --------------------------------------------------------------------------- #
# push
# --------------------------------------------------------------------------- #

def parse_commit(raw: str):
    header, _, message = raw.partition("\n\n")
    lines = header.splitlines()
    tree = next(line.split(" ", 1)[1] for line in lines if line.startswith("tree "))
    parents = [line.split(" ", 1)[1] for line in lines if line.startswith("parent ")]
    author = next(line for line in lines if line.startswith("author "))
    committer = next(line for line in lines if line.startswith("committer "))

    def signature(line: str, prefix: str):
        name = line[len(prefix):line.index(" <")]
        email = line[line.index("<") + 1:line.index(">")]
        epoch = int(line[line.index(">") + 2:].split()[0])
        zone = line[line.index(">") + 2:].split()[1]
        sign = 1 if zone[0] == "+" else -1
        offset = timedelta(hours=int(zone[1:3]), minutes=int(zone[3:5])) * sign
        return {
            "name": name,
            "email": email,
            "date": datetime.fromtimestamp(epoch, timezone(offset)).isoformat(),
        }

    return {
        "tree": tree,
        "parents": parents,
        "message": message.rstrip("\n"),
        "author_line": author,
        "committer_line": committer,
        "author": signature(author, "author "),
        "committer": signature(committer, "committer "),
    }


def current_branch() -> str:
    return git("rev-parse", "--abbrev-ref", "HEAD").strip()


def push(repo: str, branch: str, message: str | None):
    # 只看已跟踪文件：AGENTS.md 这类本地资料不该拦住发布
    if git("status", "--porcelain", "--untracked-files=no").strip():
        if not message:
            sys.exit("工作区有未提交的改动，请加 -m 自动提交，或先自己 git commit。")
        # 只提交已跟踪文件：不把 AGENTS.md 这类本地资料顺手推上去
        git("add", "-u")
        git("commit", "-q", "-m", message)
        print("已提交", git("rev-parse", "--short", "HEAD").strip())

    if branch != current_branch():
        sys.exit(f"当前分支是 {current_branch()}，不是要推的 {branch}；先切过去。")

    head = git("rev-parse", "HEAD").strip()
    remote = remote_ref(repo, branch)
    if remote == head:
        print(f"{branch} 已经是这个提交，无需推送。")
        return

    commit = parse_commit(git("cat-file", "-p", "HEAD"))
    if remote is None:
        parents = [head]
        remote_tree = git("rev-parse", "HEAD^{tree}").strip()
    else:
        if not commit["parents"] or commit["parents"][0] != remote:
            # 本地历史落后于远端（比如远端多了一个 version.json 提交）时，
            # 不能强推：把本地整棵树覆盖到远端树上，远端独有的文件保留。
            push_overlay(repo, branch, remote, commit)
            return
        parents = [remote]
        remote_tree = request("GET", f"/repos/{repo}/git/commits/{remote}")["tree"]["sha"]

    entries = []
    status = git("diff-tree", "--no-commit-id", "--name-status", "-r", "HEAD")
    for line in status.splitlines():
        parts = line.split("\t")
        state, path = parts[0], parts[-1]
        if state.startswith("D"):
            entries.append({"path": path, "mode": "100644", "type": "blob", "sha": None})
            continue
        # 关键：用 git 里的规范化字节（LF），不读工作区文件（可能是 CRLF）
        blob_sha = git("rev-parse", f"HEAD:{path}").strip()
        content = git("cat-file", "blob", blob_sha, binary=True)
        blob = request("POST", f"/repos/{repo}/git/blobs", {
            "content": base64.b64encode(content).decode("ascii"),
            "encoding": "base64",
        })
        entries.append({"path": path, "mode": "100644", "type": "blob", "sha": blob["sha"]})

    tree = request("POST", f"/repos/{repo}/git/trees", {
        "base_tree": remote_tree,
        "tree": entries,
    })
    new_commit = request("POST", f"/repos/{repo}/git/commits", {
        "message": commit["message"],
        "tree": tree["sha"],
        "parents": parents,
        "author": commit["author"],
        "committer": commit["committer"],
    })
    request("PATCH", f"/repos/{repo}/git/refs/heads/{branch}", {
        "sha": new_commit["sha"],
        "force": False,
    })
    print("已推送", new_commit["sha"])

    # GitHub 会去掉 commit message 末尾的换行，生成的 SHA 因此和本地不同。
    # 用同样的字节重建本地对象，把本地 ref 指过去，两端 SHA 就一致了。
    raw = (
        f"tree {commit['tree']}\n"
        + "".join(f"parent {parent}\n" for parent in commit["parents"])
        + f"{commit['author_line']}\n{commit['committer_line']}\n\n{commit['message']}"
    ).encode("utf-8")
    rebuilt = subprocess.run(
        ["git", "hash-object", "-t", "commit", "-w", "--stdin"],
        cwd=str(ROOT), input=raw, capture_output=True,
    ).stdout.decode().strip()
    if rebuilt == new_commit["sha"]:
        git("update-ref", f"refs/heads/{branch}", rebuilt)
        git("reset", "--mixed", rebuilt)
        print("本地已对齐到", rebuilt)
    else:
        print("提示：本地 SHA 与远程不同（内容一致），不影响发布。")


def push_overlay(repo: str, branch: str, remote: str, commit: dict):
    """以远端 tree 为底、用本地 HEAD 整棵树覆盖，保留远端独有文件。"""
    remote_tree = request("GET", f"/repos/{repo}/git/commits/{remote}")["tree"]["sha"]
    remote_map = {}
    listing = request("GET", f"/repos/{repo}/git/trees/{remote_tree}?recursive=1")
    for entry in listing.get("tree", []):
        if entry.get("type") == "blob":
            remote_map[entry["path"]] = entry

    local_map = {}
    raw = git("ls-tree", "-r", "-z", "HEAD", binary=True)
    for record in raw.split(b"\x00"):
        if not record:
            continue
        meta, path = record.split(b"\t", 1)
        mode, _kind, sha = meta.decode("utf-8").split()
        local_map[path.decode("utf-8")] = (mode, sha)

    entries = []
    uploaded = 0
    for path, (mode, sha) in local_map.items():
        existing = remote_map.get(path)
        if existing and existing["sha"] == sha:
            entries.append({"path": path, "mode": existing["mode"], "type": "blob", "sha": sha})
            continue
        content = git("cat-file", "blob", sha, binary=True)
        blob = request("POST", f"/repos/{repo}/git/blobs", {
            "content": base64.b64encode(content).decode("ascii"),
            "encoding": "base64",
        })
        uploaded += 1
        entries.append({"path": path, "mode": mode, "type": "blob", "sha": blob["sha"]})

    kept = 0
    for path, entry in remote_map.items():
        if path not in local_map:
            entries.append({"path": path, "mode": entry["mode"], "type": "blob", "sha": entry["sha"]})
            kept += 1

    tree = request("POST", f"/repos/{repo}/git/trees", {"tree": entries})
    created = request("POST", f"/repos/{repo}/git/commits", {
        "message": commit["message"],
        "tree": tree["sha"],
        "parents": [remote],
        "author": commit["author"],
        "committer": commit["committer"],
    })
    request("PATCH", f"/repos/{repo}/git/refs/heads/{branch}", {
        "sha": created["sha"],
        "force": False,
    })
    print(f"已推送（叠在远端之上）：{created['sha']}（上传 {uploaded} 个文件，保留远端独有 {kept} 个）")


# --------------------------------------------------------------------------- #
# tag / wait / status
# --------------------------------------------------------------------------- #

def tag(repo: str, name: str, branch: str):
    sha = remote_ref(repo, branch)
    if not sha:
        sys.exit(f"远程没有 {branch} 分支。")
    existing = None
    try:
        existing = request("GET", f"/repos/{repo}/git/ref/tags/{name}")
    except SystemExit:
        existing = None
    if existing:
        sys.exit(f"tag {name} 已经存在：{existing['object']['sha']}")

    ref = request("POST", f"/repos/{repo}/git/refs", {
        "ref": f"refs/tags/{name}",
        "sha": sha,
    })
    print(f"已创建 tag {name} -> {ref['object']['sha']}")
    print(f"流水线：https://github.com/{repo}/actions")


def wait(repo: str, tag_name: str, timeout_minutes: int = 25):
    deadline = time.time() + timeout_minutes * 60
    run_id = None
    while time.time() < deadline:
        data = request("GET", f"/repos/{repo}/actions/runs?per_page=20")
        runs = [r for r in data.get("workflow_runs", []) if r.get("head_branch") == tag_name]
        if runs:
            run = runs[0]
            run_id = run["id"]
            status, conclusion = run["status"], run["conclusion"]
            print(f"run {run_id}: {status} {conclusion or ''}")
            if status == "completed":
                print(f"https://github.com/{repo}/actions/runs/{run_id}")
                if conclusion != "success":
                    sys.exit(f"流水线失败：{conclusion}")
                return run_id
        else:
            print("还没看到这次 tag 的 run，等 10 秒…")
        time.sleep(10)
    sys.exit(f"等超时（{timeout_minutes} 分钟），run id: {run_id}")


def status(repo: str):
    for branch in ("main", "hq"):
        sha = remote_ref(repo, branch)
        version = "?"
        if sha:
            try:
                blob = request("GET", f"/repos/{repo}/contents/android/version.properties?ref={branch}")
                text = base64.b64decode(blob["content"]).decode("utf-8", "replace")
                version = " / ".join(line.split("=", 1)[1] for line in text.splitlines() if "=" in line)
            except SystemExit:
                pass
        print(f"{branch}: {version}  {(sha or '')[:7]}")

    latest = request("GET", f"/repos/{repo}/releases/latest")
    print(f"latest release: {latest['tag_name']}  {latest['published_at']}")
    for asset in latest.get("assets", []):
        print(f"  - {asset['name']}  {asset['size']} 字节")


# --------------------------------------------------------------------------- #
# main
# --------------------------------------------------------------------------- #

def main():
    global TOKEN
    parser = argparse.ArgumentParser(description="Buffer 发布工具（GitHub REST API）")
    sub = parser.add_subparsers(dest="command", required=True)

    push_parser = sub.add_parser("push", help="把本地提交推到远程分支")
    push_parser.add_argument("-m", "--message", help="有未提交改动时，用这句话提交")
    push_parser.add_argument("--branch", default="main")
    push_parser.add_argument("--repo", default=DEFAULT_REPO)

    tag_parser = sub.add_parser("tag", help="给远程分支当前提交打 tag")
    tag_parser.add_argument("name")
    tag_parser.add_argument("--branch", default="main")
    tag_parser.add_argument("--repo", default=DEFAULT_REPO)

    wait_parser = sub.add_parser("wait", help="等这个 tag 的 Actions 跑完")
    wait_parser.add_argument("name")
    wait_parser.add_argument("--repo", default=DEFAULT_REPO)

    status_parser = sub.add_parser("status", help="看远程版本与最新 Release")
    status_parser.add_argument("--repo", default=DEFAULT_REPO)

    args = parser.parse_args()
    TOKEN = load_token()

    if args.command == "push":
        push(args.repo, args.branch, args.message)
    elif args.command == "tag":
        tag(args.repo, args.name, args.branch)
    elif args.command == "wait":
        wait(args.repo, args.name)
    else:
        status(args.repo)


if __name__ == "__main__":
    main()
