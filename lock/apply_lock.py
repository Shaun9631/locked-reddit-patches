"""Locks Morphe's Reddit NSFW block on in a checkout of MorpheApp/morphe-patches.

Usage: python apply_lock.py <path to morphe-patches checkout>

Every edit must match exactly once. If Morphe changes the code an edit targets,
this script fails, so the build stops instead of publishing an unlocked bundle.
"""

import base64
import os
import sys
from pathlib import Path

REDDIT_PATCHES = "patches/src/main/kotlin/app/morphe/patches/reddit"
REDDIT_EXTENSION = "extensions/reddit/src/main/java/app/morphe/extension/reddit"

SETTINGS_IMPORT = "import app.morphe.patches.reddit.misc.settings.settingsPatch\n"
LOCK_IMPORTS = (
    "import app.morphe.patches.all.misc.resources.addResourcesPatch\n"
    "import app.morphe.patches.reddit.misc.extension.sharedExtensionPatch\n"
)

EDITS = {
    # 1. The block no longer reads a saved setting, so clearing app data cannot turn it off.
    f"{REDDIT_EXTENSION}/patches/PermanentNsfwPatch.java": [
        (
            "return isPatchIncluded() && Settings.PERMANENTLY_DISABLE_NSFW.get();",
            "return isPatchIncluded(); // Locked build: NSFW content is always disabled.",
        ),
    ],
    # 2. The toggle shows as on. It is greyed out because its availability
    #    (NSFW_NOT_PERMANENTLY_DISABLED) is false whenever the block is on.
    f"{REDDIT_EXTENSION}/settings/Settings.java": [
        (
            'new BooleanSetting("morphe_permanently_disable_nsfw", FALSE,',
            'new BooleanSetting("morphe_permanently_disable_nsfw", TRUE,',
        ),
    ],
    "patches/src/main/resources/addresources/values/reddit/strings.xml": [
        (
            "Disables NSFW content and NSFW search results for all accounts and anonymous browsing. "
            "This cannot be undone</string>",
            "Locked on in this build. NSFW content and NSFW search results are disabled "
            "for all accounts and anonymous browsing</string>",
        ),
    ],
    # 3. The NSFW patches no longer depend on the settings patch. The settings patch,
    #    which nearly every Reddit patch needs, depends on them instead (step 4),
    #    so they are applied even when they are unticked in Morphe Manager.
    f"{REDDIT_PATCHES}/nsfw/PermanentNsfwPatch.kt": [
        (SETTINGS_IMPORT, LOCK_IMPORTS + "import app.morphe.patcher.patch.PatchException\n"),
        (
            "dependsOn(settingsPatch, versionCheckPatch)",
            "dependsOn(sharedExtensionPatch, addResourcesPatch, versionCheckPatch)",
        ),
        # Older Reddit versions would silently skip the block, so refuse to patch them.
        (
            "return@execute Logger.getLogger(this::class.java.name).warning(\n"
            "                \"'Permanently disable NSFW content' requires Reddit 2026.40.0+\"\n"
            "            )",
            "throw PatchException(\n"
            "                \"This locked build requires Reddit 2026.40.0 or newer\"\n"
            "            )",
        ),
    ],
    f"{REDDIT_PATCHES}/nsfw/PreventNsfwFlashingPatch.kt": [
        (SETTINGS_IMPORT, LOCK_IMPORTS),
        (
            "dependsOn(settingsPatch, versionCheckPatch)",
            "dependsOn(sharedExtensionPatch, addResourcesPatch, versionCheckPatch)",
        ),
    ],
    f"{REDDIT_PATCHES}/nsfw/FixNsfwWarningPatch.kt": [
        (SETTINGS_IMPORT, LOCK_IMPORTS),
        (
            "dependsOn(settingsPatch, versionCheckPatch, preventNsfwFlashingPatch)",
            "dependsOn(sharedExtensionPatch, addResourcesPatch, versionCheckPatch, preventNsfwFlashingPatch)",
        ),
    ],
    # 4. Every Reddit patch that uses Morphe settings now pulls in the NSFW block.
    f"{REDDIT_PATCHES}/misc/settings/SettingsPatch.kt": [
        (
            "import app.morphe.patches.reddit.misc.version.versionCheckPatch\n",
            "import app.morphe.patches.reddit.misc.version.versionCheckPatch\n"
            "import app.morphe.patches.reddit.nsfw.fixNsfwWarningPatch\n"
            "import app.morphe.patches.reddit.nsfw.lockedNsfwFeedFilterPatch\n"
            "import app.morphe.patches.reddit.nsfw.permanentNsfwPatch\n",
        ),
        (
            "    dependsOn(\n        sharedExtensionPatch,\n",
            "    dependsOn(\n        permanentNsfwPatch,\n        fixNsfwWarningPatch,\n"
            "        lockedNsfwFeedFilterPatch,\n        sharedExtensionPatch,\n",
        ),
    ],
    # 5. The feed filter (lock/files) reads Reddit's NSFW tag of posts. Reddit's post model has
    #    this method, Morphe's compile-only stub of it does not.
    "extensions/reddit/stub/src/main/java/com/reddit/domain/model/Link.java": [
        (
            "    public String getKindWithId() {\n",
            "    public boolean getOver18() {\n"
            "        throw new UnsupportedOperationException(\"Stub\");\n"
            "    }\n\n"
            "    public String getKindWithId() {\n",
        ),
    ],
}

# New files, copied from lock/files to the same path in the checkout. They must not exist there yet.
NEW_FILES_DIR = Path(__file__).resolve().parent / "files"


BLOCKLIST_FILE = "extensions/reddit/src/main/java/app/morphe/extension/reddit/patches/LockedBlocklist.java"
BLOCKLIST_PLACEHOLDER = '"" /* BLOCKLIST */'


def insert_blocklist(root: Path) -> None:
    """Writes the BLOCKLIST environment variable (the repo secret) into the app, as Base64.

    The words are never printed. Without the variable the blocklist stays empty.
    """
    path = root / BLOCKLIST_FILE
    text = path.read_text(encoding="utf-8")
    if text.count(BLOCKLIST_PLACEHOLDER) != 1:
        sys.exit("Lock not applied: the blocklist placeholder is missing")
    blocklist = os.environ.get("BLOCKLIST", "")
    encoded = base64.b64encode(blocklist.encode("utf-8")).decode("ascii")
    path.write_text(text.replace(BLOCKLIST_PLACEHOLDER, f'"{encoded}"'), encoding="utf-8", newline="\n")
    words = sum(1 for line in blocklist.splitlines() if line.strip() and not line.strip().startswith("#"))
    print(f"Blocklist: {words} words.")


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    root = Path(sys.argv[1])
    failures = []
    for relative_path, edits in EDITS.items():
        path = root / relative_path
        if not path.is_file():
            failures.append(f"{relative_path}: file not found")
            continue
        text = path.read_text(encoding="utf-8")
        for old, new in edits:
            count = text.count(old)
            if count != 1:
                failures.append(f"{relative_path}: expected 1 match, found {count}: {old[:70]!r}")
                continue
            text = text.replace(old, new)
        path.write_text(text, encoding="utf-8", newline="\n")
    for source in sorted(NEW_FILES_DIR.rglob("*")):
        if not source.is_file():
            continue
        relative_path = source.relative_to(NEW_FILES_DIR)
        target = root / relative_path
        if target.exists():
            failures.append(f"{relative_path.as_posix()}: Morphe now has a file with this name")
            continue
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(source.read_bytes())
    if not failures:
        insert_blocklist(root)
    if failures:
        sys.exit("Lock not applied, Morphe's code changed:\n  " + "\n  ".join(failures))
    print("Lock applied.")


if __name__ == "__main__":
    main()
