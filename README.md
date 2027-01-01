# Reverse Beat (Implemented by GitHub Copilot AI)

Reverse Beat is a fast-paced music party game for Android. Listen to a reversed music clip, imitate it, and guess the original track by listening to the reversed version of your imitation. Compete with friends and see who can identify the most songs correctly!

## Inspiration

This game was inspired by ["Barax va Sarotah" (برعکس و سر و ته)](https://youtu.be/FyJVmXF6Sg4?si=bx7TQSkI9u1xRtOp), a game show that aired on Manoto TV.

## Release

- Version: 2.1.2
- Local installable APK: `release/ReverseBeat-v2.1.2.apk` (signed with the local Android debug key;
  for sideload testing, not a production release)

## Download

Download the APK from the GitHub Releases page and install it on your Android device.

## Install

1. Download the APK from the official GitHub Releases page, or use the local debug build
   `release/ReverseBeat-v2.1.2.apk` for testing.
2. Open the file.
3. If prompted, allow installation from unknown sources.
4. Finish the installation and launch the game.

## Notes

- This release is intended for Android devices.
- If your browser warns about APK files, keep the download only if you trust the release source.
- Game audio clips are eight seconds. A game has 2, 4, or 6 complete team cycles; each judge score is based on title (1), artist (1), and excerpt performance (2). Guess timing is managed by the judge. Vocal separation and backend setup are documented in [backend/README.md](./backend/README.md).
- Song suggestions are generated locally using an uncalibrated heuristic and require manual review.
