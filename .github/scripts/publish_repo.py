"""Writes the extension repo index (index.json + index.pb) for this single-extension fork.

usage: publish_repo.py <module build dir> <repo branch dir> <signing key sha256>

Environment: REPO_NAME (owner/name), GITHUB_OUTPUT (optional, set by Actions).
Prints/exports `changed` (true/false), `tag`, `apk` and `jar` for the workflow's release step.
"""
import gzip
import json
import os
import sys
from pathlib import Path

import index_pb2
from google.protobuf import json_format

build_dir = Path(sys.argv[1])
repo_dir = Path(sys.argv[2])
signing_key = sys.argv[3].strip().lower()
repo_name = os.environ["REPO_NAME"]

info = json.loads((build_dir / "keiyoushi-source-info.json").read_text(encoding="utf-8"))
apk = next((build_dir / "outputs/apk/release").glob("*.apk"))
jar = next((build_dir / "outputs/jar/release").glob("*.jar"))

package_name = info["packageName"]
version_code = info["versionCode"]
content_hash = info["contentHash"]
tag = f"v{info['versionName']}"
title = f"{info['name']} v{info['versionName']}"

state_file = repo_dir / "state.json"
state = json.loads(state_file.read_text()) if state_file.exists() else {}
if state.get("versionCode") == version_code:
    if state.get("contentHash") == content_hash:
        print("Nothing changed, not publishing.")
        changed = False
    else:
        sys.exit(
            f"The code changed but versionCode is still {version_code}. "
            "Raise versionCode in src/all/mangabaka/build.gradle.kts, otherwise apps never see an update."
        )
else:
    changed = True

if changed:
    raw = f"https://raw.githubusercontent.com/{repo_name}/main/src/all/mangabaka/res/mipmap-xxxhdpi/ic_launcher.png"
    release = f"https://github.com/{repo_name}/releases/download/{tag}"
    extension = index_pb2.Extension(
        name=info["name"],
        packageName=package_name,
        resources=index_pb2.Resources(
            apkUrl=f"{release}/{apk.name}",
            iconUrl=raw,
            jarUrl=f"{release}/{jar.name}",
        ),
        extensionLib=info["extensionLib"],
        versionCode=version_code,
        versionName=info["versionName"],
        contentWarning=info["contentWarning"],
        sources=[
            index_pb2.Source(
                id=int(s["id"]),
                name=s["name"],
                language=s["lang"],
                homeUrl=s["baseUrl"],
                mirrorUrls=s.get("mirrorUrls", []),
            )
            for s in info["sources"]
        ],
    )
    index = index_pb2.Index(
        name=info["name"],
        badgeLabel="WLD",
        signingKey=signing_key,
        contact=index_pb2.Contact(website=f"https://github.com/{repo_name}"),
        extensionList=index_pb2.ExtensionList(extensions=[extension]),
        iconUrl=raw,
    )
    (repo_dir / "index.json").write_text(
        json_format.MessageToJson(index, always_print_fields_with_no_presence=False, preserving_proto_field_name=True),
        encoding="utf-8",
    )
    (repo_dir / "index.pb").write_bytes(gzip.compress(index.SerializeToString(deterministic=True), mtime=0))
    state_file.write_text(json.dumps({"versionCode": version_code, "contentHash": content_hash}) + "\n")

outputs = {"changed": str(changed).lower(), "tag": tag, "title": title, "apk": str(apk), "jar": str(jar)}
for key, value in outputs.items():
    print(f"{key}={value}")
if "GITHUB_OUTPUT" in os.environ:
    with open(os.environ["GITHUB_OUTPUT"], "a") as f:
        for key, value in outputs.items():
            f.write(f"{key}={value}\n")
