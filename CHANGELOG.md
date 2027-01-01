# Changelog

All notable changes to MediaRenamer, by version. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and the versions follow [Semantic Versioning](https://semver.org/). The section of each version is also the text of its
[GitHub release](https://github.com/AeLui/MediaRenamer/releases). Detailed status and test notes per feature are in
[docs/ROADMAP.md](docs/ROADMAP.md).

## [Unreleased]

## [2.10.1] - 2027-01-01

### Fixed

- *Replace* never deletes the existing file permanently without asking. Where it cannot go to the recycle bin (network
  drives, the bin turned off or too small) the window asks once, with **No** as default, and the command line keeps it as
  `Name.old.mkv`.

## [2.10.0] - 2027-01-01

### Added

- Series are identified directly by their TheTVDB or TheMovieDB id when it is in the file name, the series folder
  (`Dark {tvdb-305288}`) or its `tvshow.nfo`, without searching by name.

### Fixed

- *Replace* only discards the existing file when the new one is in place: if the rename fails (file in use, full disk...),
  the existing file stays. In the recycle bin it is now called `Name.old.mkv`.
- **Revert** in the history now also undoes *Copy*, *Keep link* and *Symbolic link*, and says which files could not be
  undone and why.
- *Keep link* no longer moves the file when Windows does not allow creating links, and neither *Keep link* nor *Symbolic
  link* removes the file it was going to replace in that case.
- Renaming a file onto itself through another path (a mapped drive and its network path, for example) no longer deletes it
  when the existing file is replaced, and a source that has disappeared no longer removes the existing file.

## [2.9.4] - 2026-12-25

### Changed

- Updated bundled libraries (Groovy 6.0.2, RSyntaxTextArea 4.1.0): the format editor is faster with very long lines.

## [2.9.3] - 2026-12-14

### Security

- Java runtime updated to SapMachine 21.0.13.1.
- Includes the changes of 2.9.2, whose release was not published: the bundled libraries are on their latest versions
  (Groovy 6.0.1, FlatLaf 3.8, RSyntaxTextArea 4.0.2, JNA 5.19.1) and formats cannot start programs or run code on
  other threads with the new Groovy 6 features.

## [2.9.2] - 2026-12-14

### Security

- Updated the bundled libraries to their latest versions (Groovy 6.0.1, FlatLaf 3.8, RSyntaxTextArea 4.0.2, JNA 5.19.1);
  no known vulnerabilities in any of them.
- Formats can no longer start programs or run code on other threads with the new Groovy 6 features (`pipeline()`,
  `async`/`await`, generators, parallel collection methods, actors and agents).

## [2.9.1] - 2026-11-04

### Fixed

- Dragging a file in the source list now moves the whole row, with its match and new name, instead of giving the file
  the match of its new position.

## [2.9.0] - 2026-11-03

### Added

- The source file list can be reordered by dragging a file to another position: the matches stay in place, so each
  file takes the match of its new row and the new names are updated.

## [2.8.0] - 2026-11-01

### Added

- Update check: MediaRenamer looks on GitHub for a newer version a few seconds after it starts (at most once a day;
  **Preferences → General → Check for updates at start-up** turns it off) and from **About → Check for updates**. A
  dialog shows the release notes; **Update** downloads, verifies and installs the new version in an installed copy, and
  MediaRenamer reopens after the update. **Skip this version** is also offered.

## [2.7.1] - 2026-11-01

### Fixed

- The third-party notices describe the bundled Java runtime, SapMachine 21.0.13.0.3 (the 2.7.0 release could not be
  built because they still named the previous runtime).

## [2.7.0] - 2026-11-01

### Added

- Open files with MediaRenamer: drop files or folders on the executable or its shortcuts, or use Explorer's
  **Send to → MediaRenamer**; files can be dropped anywhere in the window.
- A second start hands its files to the window that is already open and brings it to the front.
- Explorer context menu (*Show more options* on Windows 11): **MediaRenamer → Add to MediaRenamer** and one entry per
  profile, which adds the selection and fetches its data with that profile.

## [2.6.1] - 2026-11-01

### Added

- Release workflow that builds the executables and the installer on GitHub Actions and attaches them to the release.
- [Release integrity](docs/RELEASE_INTEGRITY.md) and [privacy policy](docs/PRIVACY.md) pages.

### Changed

- The repository is now `AeLui/MediaRenamer`.
- The commercial license offer was removed: MediaRenamer is GPL-3.0-only.

## [2.6.0] - 2026-11-01

### Added

- GNU GPL v3 license, shipped with the executable, the zip and the installer; shown in *About*.
- **♥ Sponsor** link in *About* (GitHub Sponsors).

## [2.5.2] - 2026-11-01

### Changed

- Screenshots and the format editor sample use invented titles and posters instead of real ones.

## [2.5.0] - 2026-10-25

### Added

- **Media type** in profiles (Movies, Series, Music): it filters the data sources and shows only the fields of that type.

### Removed

- OMDb (poor results): profiles and preferences that used it switch to TheMovieDB.
- The action selector in profiles: profiles no longer set the action.

[Unreleased]: https://github.com/AeLui/MediaRenamer/compare/v2.10.1...HEAD
[2.10.1]: https://github.com/AeLui/MediaRenamer/compare/v2.10.0...v2.10.1
[2.10.0]: https://github.com/AeLui/MediaRenamer/compare/v2.9.4...v2.10.0
[2.9.4]: https://github.com/AeLui/MediaRenamer/compare/v2.9.3...v2.9.4
[2.9.3]: https://github.com/AeLui/MediaRenamer/compare/v2.9.2...v2.9.3
[2.9.2]: https://github.com/AeLui/MediaRenamer/compare/v2.9.1...v2.9.2
[2.9.1]: https://github.com/AeLui/MediaRenamer/compare/v2.9.0...v2.9.1
[2.9.0]: https://github.com/AeLui/MediaRenamer/compare/v2.8.0...v2.9.0
[2.8.0]: https://github.com/AeLui/MediaRenamer/compare/v2.7.1...v2.8.0
[2.7.1]: https://github.com/AeLui/MediaRenamer/compare/v2.7.0...v2.7.1
[2.7.0]: https://github.com/AeLui/MediaRenamer/compare/v2.6.1...v2.7.0
[2.6.1]: https://github.com/AeLui/MediaRenamer/compare/v2.6.0...v2.6.1
[2.6.0]: https://github.com/AeLui/MediaRenamer/compare/v2.5.2...v2.6.0
[2.5.2]: https://github.com/AeLui/MediaRenamer/compare/v2.5.0...v2.5.2
[2.5.0]: https://github.com/AeLui/MediaRenamer/releases/tag/v2.5.0
