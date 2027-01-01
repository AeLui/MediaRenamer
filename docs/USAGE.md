# User guide

![Main window](img/screenshot-main.png)

The labels below are the English ones; the interface can be shown in other languages
(see [Interface language](#interface-language)).

## First run: setup wizard

The first time MediaRenamer is opened (when there is no preferences file yet) a short wizard appears:

1. **Language** of the interface (the system language is preselected). Choosing one switches the wizard to it at once.
2. **Data services**: the API keys of TheMovieDB, TheTVDB, AcoustID and AniDB. The ⓘ icon next to each one
   explains what it is used for, and **Get** opens the page where the key is requested. All are optional:
   ID3 tags (music) and File mode work without a key.
3. **Media servers** (optional): **Jellyfin** (server URL and API Key; with the URL written, **Get** opens the API
   keys page of your server) and, below a separator, **Plex** (server URL and token; **Sign in…** fills both for you,
   see [CONFIGURATION.md](CONFIGURATION.md#plex)). Each one has **Test connection** and the option to scan its
   libraries after each rename. The page scrolls if it does not fit.

**Finish** saves everything; **Skip setup** (or closing the window) saves only the language. Everything can be
changed later in **Preferences**, which shows the same ⓘ icons. To see the wizard again, delete (or rename)
`%APPDATA%\MediaRenamer\settings.properties`.

| Language | Data services | Media servers |
|---|---|---|
| ![](img/screenshot-wizard-language.png) | ![](img/screenshot-wizard-services.png) | ![](img/screenshot-wizard-servers.png) |

## Basic flow

1. **Add files**: drag files or folders onto the window, or press **Add**
   (or click the empty area). They can also be dropped on `MediaRenamer.exe` or its desktop/Start menu shortcut,
   or sent with **Send to → MediaRenamer** in Explorer: MediaRenamer opens with them, or adds them to the window
   that is already open. (Windows does not open programs from files dropped on a *taskbar* icon; with the window
   open, hold the drag over its taskbar button until it comes forward and drop it there.)
   In Explorer, right-click files or folders → **MediaRenamer** (on Windows 11 under **Show more options**, or
   Shift + right-click): **Add to MediaRenamer**, or the name of a **profile**, which adds them and applies that
   profile at once (it fetches the data; nothing is renamed until you press **Apply**). The menu follows your profiles
   and the interface language. Explorer only shows it for up to 15 selected files; for more, use *Send to*. Folders are walked including their subfolders. If no row was selected, the first one
   is selected in both lists; a selection you made is kept when you add more files or fetch data.
2. **Identify**: choose one of these two options.
   - **Profiles**: applies a saved profile. It sets the target folder, format, data source, episode
     order, mode, language and, if specified, whether Jellyfin and/or Plex are scanned at the end; then it
     fetches the data.
   - **Fetch data**: choose the source (*Movies*: TheMovieDB; *Series*: TheMovieDB TV, TheTVDB, AniDB;
     *Music*; *File*). The same menu changes the matching mode
     (strict/opportunistic), the episode order and the data language. Choosing a source here stops using the active profile.
3. **Review** the *Target files* list and fix whatever is needed (see below).
4. Choose the **Action** and **If it exists** options and press **Apply** (✓).
   Actions: *Move / rename*, *Copy*, *Keep link* (move and leave a symbolic link), *Symbolic link* and *Test*
   (nothing is touched). In Windows, *Keep link* and *Symbolic link* need permission to create links (Developer Mode or
   running as administrator). Without it they show an error and the file stays where it was. In Windows a
   *Keep link* that only changes the case of the name leaves no link: the old name still works.

While data is being fetched or files renamed, a layer dims the window and blocks the application. It shows the
progress (file *n* of *N* and its name) and a **Cancel** button (or the Esc key).

![Progress](img/screenshot-progress.png)

Cancelling finishes the current file and stops. Whatever was already renamed stays in the **History** and can be undone (see [History](#history)).

If *Scan the Jellyfin libraries after each operation* or *Scan the Plex libraries after each operation* is enabled
(in **Preferences → Media servers**, or in the active profile, which takes precedence), once all files have been moved
the bar moves on to an extra step, **Scanning libraries…**, which asks each enabled server to scan its libraries (see
[CONFIGURATION.md](CONFIGURATION.md#jellyfin) and [Plex](CONFIGURATION.md#plex)). Jellyfin goes first, then Plex.
This step cannot be cancelled and lasts as long as the servers take to accept the request; if one fails, the other is
still asked, and a warning per failed server is shown without undoing anything.

## Preferences

**Preferences** (top right) groups the options by category in a sidebar; one **Save** applies to all of them, and the
last category opened is shown again:

| Category | Options |
|---|---|
| General | interface language, dark theme, **Check for updates at start-up** |
| Data services | API keys (with **Get** to request each one) and the data language |
| Target folders | default folder per type (Movies, Series, Anime, Music, Other) |
| Media servers | **Jellyfin**: server URL, API Key (**Get** opens the API keys page of your server once the URL is written), **Test connection**, automatic scan. **Plex** (below a separator): server URL, token (**Sign in…** gets it from plex.tv), **Test connection**, automatic scan |
| Tools | MediaInfo and fpcalc paths, each with **Choose…** |

Every option has an **ⓘ** icon: hover over it (or over the field) to see what it is for. The *Data services* and
*Media servers* pages are the same ones the setup wizard shows.

- **Data language**: a list of every language and language-country pair (*Español (España)*, *English (United
  States)*…), shown in the interface language with its tag on the side. Type to filter it by name or tag (`espa`,
  `es-MX`; case and accents do not matter) and press Enter or leave the field to pick the match; text that matches
  nothing goes back to the previous value. The first entry, *Automatic*, uses the system language.
- **Tools**: empty = the tool is searched automatically, and the line under the field says where it was found.
  **Choose…** opens a file chooser limited to the tool's files (`MediaInfo.dll`/`MediaInfo.exe`, `fpcalc.exe`); a
  folder that holds them can also be typed. The line checks the path as you type: ✓ found, the file does not exist, or
  it is not that tool. The tool is not run to check it. A new MediaInfo path is used after saving, without restarting
  (unless MediaInfo was already loaded from another place: then on the next start).
- **Unsaved changes**: changes are kept while you move between categories. A category with changes is shown in
  orange with a dot. Closing the window (Cancel, Esc or ✕) with unsaved changes asks: **Save**, **Discard** or
  **Cancel** (back to Preferences).

![Preferences](img/screenshot-preferences.png)

![Preferences: media servers](img/screenshot-preferences-servers.png)

## Interface language

In **Preferences → General → Interface language** you can choose *Automatic* (the system language; English if it
is not one of the available ones), English, Español, Français, Deutsch, Português or Italiano. After saving, the
following dialogs already use the new language and the application asks whether to **reload the window** right
away: the file list is kept, but the data has to be fetched again. If you answer no, it applies the next time
MediaRenamer is opened. Do not confuse it with the *data language* (titles, overviews), which is chosen in
*Fetch data* or in *Data and tools*.

![Preferences](img/screenshot-preferences.png)

## Series by id

A TheTVDB or TheMovieDB id takes the files straight to that series, without searching by name or asking. It can be in
the file name, in the series folder (`Dark {tvdb-305288}`, `Dark [tmdbid-70523]`) or in the `tvshow.nfo` of that
folder (as written by Jellyfin, Emby or Kodi). It must be of the chosen source; otherwise, or if no series has that id,
the name is searched as usual. **Manual search** wins over the id. Details: [MATCHING.md](MATCHING.md#3-series--movie-name).

## Fixing before renaming

| I need… | How |
|---|---|
| Another movie or series for some files | Select them and press **Manual search** (also in the context menu). If none is selected, the unidentified ones are used. It shows posters and, on mouse hover, the full details |
| Another episode for a row | Select the row and press **Episode** (or right click → *Choose episode…*). Filter by number (`1x02`, `S01E02`, `12`) or by title. Ctrl/Shift + click selects several for a file with two episodes |
| Moving the match of one row to another | **Drag** the name in *Target files* to its correct position. The other matches shift and the original files do not move |
| Reordering the list | **Drag** a file in *Source files* to another position. The whole row moves (the file with its match and new name) and the others shift; nothing is reassigned |
| Changing only the name of a row | Double click the new name, or right click → *Edit name* |
| Removing the match of a row | Right click → *Clear match* |
| Seeing the format variables of a row | **Bindings** (or right click → *Show bindings*) |
| Changing the format | **Format** opens the editor with live preview. The **ⓘ Variables** link (top right) lists every variable by group and the common methods in its tooltip; clicking it shows the value of each variable for the sample file. Without a selected match the preview uses an invented sample (movie *Glass Harbor (2024)*, series *Lanterns of Vell*, song *Marlow Reyes - Northbound Static*); it has no online ids, so variables that need online data (director, genres…) stay empty there |

![Choose episode](img/screenshot-episode.png)

## Profiles

**Profiles → Edit profiles…** creates, edits and deletes profiles: name, **media type**, data source, target folder,
format, episode order, matching mode, language and the Jellyfin/Plex scans (*(don't change)* = the current or
Preferences option is used). The rename action is not part of a profile: it is always the one chosen in the main window.

- **Media type** (*Movies*, *Series*, *Music*) decides which data sources are offered (Movies: TheMovieDB; Series:
  TheMovieDB::TV, TheTVDB, AniDB; Music: ID3, AcoustID) and which fields are shown: *Episode order* only for series,
  *Matching mode* and *Language* not for music. Changing the type selects that type's default source, clears the
  fields that no longer apply and, if the format was still the previous type's, puts the new type's format.
  Profiles saved with the *file* source (or the removed OMDb) open as *Movies* with TheMovieDB.

- **Format → Editor…** opens the same format editor as the main window, with live preview, starting from the
  profile's format. Its mode is fixed by the profile's data source (TheMovieDB → Movies, TheMovieDB::TV → Series,
  ID3 → Music…), with the invented sample file of that mode. **Use format** copies the result to the profile.
- **Language** is the same searchable list as in Preferences; its first entry is *(don't change)*.
- **New** adds an untitled profile to the list. It is not stored until you save it.
- **Unsaved changes** are kept while you move from one profile to another. A profile with changes is shown in orange
  with a dot, and **Save** stores all of them at once (a profile without a name or format is shown and nothing is
  saved). Closing (Close, Esc or ✕) with unsaved changes asks: **Save**, **Discard** or **Cancel**.

![Profiles](img/screenshot-presets.png)

![Format editor opened from a profile](img/screenshot-format.png)

## Name pre-check

When **Apply** is pressed the new names are checked. If something is wrong the check dialog appears, with
a suggested clean name for each case:

| Type | Examples | Suggestion |
|---|---|---|
| **Error** (the rename would fail) | characters not allowed on Windows `: ? * < > \| "`, reserved names (`CON`, `NUL`, `COM1`…), ending with a dot or a space, names longer than 255 characters | `:` → ` - `; the others are removed; `CON` → `CON_`; trailing dots and spaces are trimmed; shortened keeping the extension |
| **Warning** | emojis and symbols, odd or invisible spaces, homoglyphs of forbidden characters (`∶` `⁄` `？`), double spaces, paths longer than 259 characters, two files with the same target | they are cleaned (**accents and ñ are kept**); ` (1)` is added to the duplicate |

Options: **Clean up and rename** (uses the suggestions), **Rename without changes** or **Back**.

![Name check](img/screenshot-validate.png)

## If the target already exists

Whatever the option, a file whose target is that same file under another path (a mapped drive and its network path, a
link or a hard link to it) is skipped: it is never replaced by itself. A replaced file is only discarded when the new one
is in place; in the recycle bin it is called `Name.old.mkv`.

Default option: **Ask each time**. It shows both files with their quality (resolution, codec, HDR,
bitrate, audio, duration) and size, and lets you keep the existing one, replace it, keep both
or cancel everything, with the option *Do the same for the remaining conflicts*. The other options are described in
[CLI.md](CLI.md#if-the-target-already-exists---conflict).

Two files of the list that end up with the same target never replace each other, whatever the option: the second one
is reported as an error and stays untouched (the name pre-check already warns about it). *Replace* sends the existing
file to the recycle bin; where that is not possible (network and removable drives, the bin turned off, smaller than the
file or with unknown settings) one question at the end covers all of them before they are deleted permanently.
The default answer is **No**, which keeps them next to the new ones as `Name.old.mkv`.

![Conflict](img/screenshot-conflict.png)

## History

**History** (header) lists every renamed file in a single table, most recent first: **Date**, **Source** (the
original path) and **Target** (the new path). It shows 50 rows per page; the buttons « ‹ › » at the bottom left
move between pages, next to *Page n of N · total renames*.

![History](img/screenshot-history.png)

- **Revert**: select one or more rows (Ctrl/Shift + click) and press it to undo what was done to those files. The
  window then says how many were undone and, for the rest, which file and why.
- **Export CSV…**: saves the whole history (all pages) to a `.csv` file with the columns Date, Source, Target
  (UTF-8, comma separator; it opens directly in Excel).

What **Revert** does depends on the action used to rename:

| Action | Revert |
|---|---|
| Move | Moves the file back |
| Copy | Sends the copy to the recycle bin; the original stays |
| Keep link | Removes the link at the original path and moves the file back |
| Symbolic link | Deletes only the link |

- A copy is **kept** if its original no longer exists or is no longer the same file, or if the copy has changed since
  it was made (size or modification time).
- A link is only removed if it is still the link that was created, and a file is never moved over another one.
- Where the recycle bin cannot be used (network and removable drives, turned off or smaller than the file), one question
  covers all the affected copies before they are deleted permanently. The default answer is **No**, which keeps them.
- With very long paths (over 260 characters) Windows may not be able to use the recycle bin; then the copy is kept and
  the reason shown.
- Entries saved by versions up to 2.9 do not record the action: the file is moved back if nothing is at the original
  path.

## Updates

A few seconds after the window opens, MediaRenamer asks GitHub whether a newer release exists. It does so at most once
every 24 hours, and you can turn it off in **Preferences → General → Check for updates at start-up**. You can also
check at any time with **Check for updates** in *About MediaRenamer*. Only one request is made, to the latest release
of the repository (see [PRIVACY.md](PRIVACY.md)).

When there is a newer version, a dialog shows its number and release notes with three buttons: **Update**, **Later**
and, for the automatic check only, **Skip this version** (the automatic check will not offer it again; a manual check
still does, and so does a later version).

- **Installed copy** (from the installer): **Update** downloads `MediaRenamer-<version>-setup.exe` from GitHub, checks
  its size and SHA-256 against the digest GitHub publishes for it, and runs it silently with the same install mode as
  before (Windows asks for permission if it was installed for all users). MediaRenamer closes, is updated and opens
  again.
- **Portable zip or a development build**: **Update** opens the release page in your browser to download it.
- If anything fails (no connection, a file that does not match, the installer missing from the release), a message is
  shown and the release page is offered instead.

Releases are not code-signed yet, so Windows may warn about the installer; the download is protected by HTTPS and the
SHA-256 check.

## About MediaRenamer

The discreet **ⓘ** button at the top right (or a click on the version at the bottom right) opens *About MediaRenamer*:
version, author (AeLiu), license (**GNU GPL v3**: click it to read the full text, the same as `LICENSE.txt` next to the
exe), Java version, data folder (with a button to open it), libraries and the notices of the data services. **Third-party licenses**
(bottom left) shows the licenses and notices of the bundled libraries and Java runtime (the same text as
`THIRD-PARTY-NOTICES.txt` next to the exe; the Java runtime notices are also in the `runtime\legal` folder).
**♥ Sponsor**, next to it, opens the author's GitHub Sponsors page in the browser (the address is shown in its tooltip).
**Check for updates** looks for a newer version now (see [Updates](#updates)).

![About](img/screenshot-about.png)

![Third-party licenses](img/screenshot-licenses.png)

## Where the files are placed

Target = `<folder>/<format>`, with the original extension added automatically. The folder is:

1. the one of the active **profile** (*Profile: …* chip at the bottom right; click it to stop using it),
2. if it has none, the one from **Preferences** for that type (Movies, Series, Anime, Music, Other),
3. if there is none either, the **file's own folder**.

The format can create subfolders (`{ny}/{n} - {sxe} - {t}`). If the format is already a full path, it is used as is.
