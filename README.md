# Shaun's Locked Patches

A modified build of [Morphe Patches](https://github.com/MorpheApp/morphe-patches) in which
Reddit's NSFW block is always on and cannot be turned off. This is not an official Morphe
project. All other patches are the same as Morphe's.

## What is changed

[`lock/apply_lock.py`](lock/apply_lock.py) changes Morphe's code before each build:

- **Permanently disable NSFW content** no longer reads a saved setting. It is on whenever the
  patch is in the app, so clearing Reddit's app data does not turn it off.
- Its toggle in Reddit's Morphe settings shows as on and is greyed out.
- The NSFW patches are dependencies of Morphe's Reddit settings patch, so they are applied even
  if they are unticked in Morphe Manager.
- Every post Reddit tags NSFW is removed from all feeds, including posts in communities that
  are not NSFW, which Reddit otherwise shows blurred with media that can still be played. This
  filter ([`lock/files`](lock/files)) has no setting and cannot be unticked.
- Posts are also removed when their title, text, flair or community name contains a word from
  the `BLOCKLIST` repository secret (Settings > Secrets and variables > Actions), one word or
  phrase per line. A word also matches longer words that start with it, and matches anywhere
  in community names. The list is never in this repo; it is added to the app when it is built.
  After editing the secret, run the workflow (Actions > Build locked patches > Run workflow).
- Patching fails on Reddit versions older than 2026.40.0, where the block would not work.

## How releases are made

[`build-locked.yml`](.github/workflows/build-locked.yml) runs every 6 hours. When Morphe has a
new release, it applies the lock, builds the bundle, publishes it as a release and updates
`patches-bundle.json`, which Morphe Manager reads. If Morphe changes the code the lock edits,
the lock script fails and nothing is published until it is fixed.

## Use in Morphe Manager

Add this repo as a patch source: `https://github.com/Shaun9631/locked-reddit-patches`

## License

GNU General Public License v3.0, with the additional terms in [NOTICE](NOTICE).
