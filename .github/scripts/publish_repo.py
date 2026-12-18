"""Writes the extension repo index (index.json + index.pb) for this fork.

usage: publish_repo.py <repo branch dir> <signing key sha256> <module build dir> [<module build dir> ...]

Environment: REPO_NAME (owner/name), GITHUB_OUTPUT (optional, set by Actions).
Prints/exports `changed` (true/false) and `releases` (JSON list of new releases) for the workflow.
"""
import gzip
import json
import os
import re
import shutil
import sys
from pathlib import Path

import index_pb2
from google.protobuf import json_format

if len(sys.argv) < 4:
    sys.exit("usage: publish_repo.py <repo branch dir> <signing key sha256> <module build dir> [...]")

repo_dir = Path(sys.argv[1])
signing_key = sys.argv[2].strip().lower()
build_dirs = [Path(arg).resolve() for arg in sys.argv[3:]]
repo_name = os.environ["REPO_NAME"]
REPO_TITLE = "waleed-extension"
LEGACY_PACKAGE = "eu.kanade.tachiyomi.extension.all.mangabakabrowse"

modules = []
for build_dir in build_dirs:
    info_file = build_dir / "keiyoushi-source-info.json"
    if not info_file.exists():
        sys.exit(f"Missing {info_file}. Build the release modules before publishing.")
    info = json.loads(info_file.read_text(encoding="utf-8"))
    apk = next((build_dir / "outputs/apk/release").glob("*.apk"), None)
    jar = next((build_dir / "outputs/jar/release").glob("*.jar"), None)
    if apk is None or jar is None:
        sys.exit(f"Missing release apk/jar in {build_dir}. Build the release modules before publishing.")
    module_path = info["module"].replace(".", "/")
    modules.append(
        {
            "info": info,
            "build_dir": build_dir,
            "apk": apk,
            "jar": jar,
            "module_path": module_path,
            "slug": module_path.rsplit("/", 1)[-1],
        }
    )

modules.sort(key=lambda item: item["info"]["packageName"])

state_file = repo_dir / "state.json"
state = json.loads(state_file.read_text(encoding="utf-8-sig")) if state_file.exists() else {}
if isinstance(state.get("extensions"), dict):
    extensions_state = dict(state["extensions"])
elif "versionCode" in state:
    # Older state files only tracked MangaBaka (the only module at the time)
    if any(item["info"]["packageName"] == LEGACY_PACKAGE for item in modules):
        legacy_package = LEGACY_PACKAGE
    elif len(modules) == 1:
        legacy_package = modules[0]["info"]["packageName"]
    else:
        legacy_package = None
    extensions_state = (
        {
            legacy_package: {
                "versionCode": state.get("versionCode"),
                "contentHash": state.get("contentHash"),
            }
        }
        if legacy_package
        else {}
    )
else:
    extensions_state = {}

index_file = repo_dir / "index.json"
existing_extensions = {}
if index_file.exists():
    existing_index = index_pb2.Index()
    json_format.Parse(index_file.read_text(encoding="utf-8-sig"), existing_index)
    existing_extensions = {ext.packageName: ext for ext in existing_index.extensionList.extensions}

any_changed = False
releases = []
new_extensions = []

for item in modules:
    info = item["info"]
    package_name = info["packageName"]
    version_code = info["versionCode"]
    content_hash = info["contentHash"]
    version_name = info["versionName"]
    previous = extensions_state.get(package_name)

    if previous is None:
        changed = True
    elif previous.get("versionCode") == version_code:
        if previous.get("contentHash") == content_hash:
            changed = False
        else:
            sys.exit(
                f"The code changed but versionCode is still {version_code}. "
                f"Raise versionCode in src/{item['module_path']}/build.gradle.kts, "
                "otherwise apps never see an update."
            )
    else:
        changed = True

    if not changed:
        existing = existing_extensions.get(package_name)
        if existing is None:
            sys.exit(
                f"{package_name} is unchanged but missing from {index_file}; "
                "cannot preserve its existing release URLs."
            )
        new_extensions.append(existing)
        continue

    any_changed = True
    slug = item["slug"]
    asset_dir = item["build_dir"] / "release-assets"
    asset_dir.mkdir(exist_ok=True)
    apk_asset = asset_dir / f"{slug}-v{version_name}.apk"
    jar_asset = asset_dir / f"{slug}-v{version_name}.jar"
    shutil.copyfile(item["apk"], apk_asset)
    shutil.copyfile(item["jar"], jar_asset)

    tag = f"{slug}-v{version_name}"
    title = f"{info['name']} v{version_name}"
    releases.append({"tag": tag, "title": title, "files": [str(apk_asset), str(jar_asset)]})

    extension_icon = (
        f"https://raw.githubusercontent.com/{repo_name}/main/"
        f"src/{item['module_path']}/res/mipmap-xxxhdpi/ic_launcher.png?v={version_code}"
    )
    release = f"https://github.com/{repo_name}/releases/download/{tag}"
    new_extensions.append(
        index_pb2.Extension(
            name=info["name"],
            packageName=package_name,
            resources=index_pb2.Resources(
                apkUrl=f"{release}/{apk_asset.name}",
                iconUrl=extension_icon,
                jarUrl=f"{release}/{jar_asset.name}",
            ),
            extensionLib=info["extensionLib"],
            versionCode=version_code,
            versionName=version_name,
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
    )
    extensions_state[package_name] = {"versionCode": version_code, "contentHash": content_hash}

if any_changed:
    repo_icon_version = max(
        int(extensions_state.get(item["info"]["packageName"], {}).get("versionCode") or item["info"]["versionCode"])
        for item in modules
    )
    repo_icon = f"https://raw.githubusercontent.com/{repo_name}/main/repo-icon.png?v={repo_icon_version}"
    index = index_pb2.Index(
        name=REPO_TITLE,
        badgeLabel="WLD",
        signingKey=signing_key,
        contact=index_pb2.Contact(website=f"https://github.com/{repo_name}"),
        extensionList=index_pb2.ExtensionList(extensions=new_extensions),
        iconUrl=repo_icon,
    )
    index_file.write_text(
        json_format.MessageToJson(index, always_print_fields_with_no_presence=False, preserving_proto_field_name=True),
        encoding="utf-8",
    )
    (repo_dir / "index.pb").write_bytes(gzip.compress(index.SerializeToString(deterministic=True), mtime=0))
    state_file.write_text(json.dumps({"extensions": extensions_state}, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(f"Publishing {len(releases)} updated extension(s).")
else:
    print("Nothing changed, not publishing.")

outputs = {
    "changed": str(any_changed).lower(),
    "releases": json.dumps(releases, separators=(",", ":")),
}
for key, value in outputs.items():
    print(f"{key}={value}")
if "GITHUB_OUTPUT" in os.environ:
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as f:
        for key, value in outputs.items():
            f.write(f"{key}={value}\n")
