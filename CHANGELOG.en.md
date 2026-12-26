# Changelog

English version of [CHANGELOG.md](CHANGELOG.md). The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). The CurseForge changelog shows this file's section first, followed by the Japanese one.

## [0.7.0] - Unreleased

You can now draw shapes: arrows, straight lines, rectangles and circles.

### Added

- A Shape tool in the top row of the toolbar (key 6; existing tool positions and keys 1-5 are unchanged). The bottom row offers 3 line widths, 4 shape kinds (arrow, straight line, rectangle, circle) and 10 colors
- Drag from the start point to the end point to define the shape. Rectangles and circles use the two opposite corners (a circle is the ellipse inscribed in the dragged rectangle) and start with no fill (fill can be added later from the edit screen). The shape is previewed while dragging
- Shapes that are too small (under 5 screen pixels in width or height for rectangles and circles, under 5 screen pixels long for arrows and straight lines) are cancelled without creating a note
- Shape notes are stored in the same form as ordinary outlines and lines, so older versions can still read them as outlines and lines. They can also be shared with share codes
- Rectangles and circles without fill are hit only on their outline by the eraser and edit tools (so notes inside them are not deleted by mistake)

## [0.6.0] - 2026-12-23

You can now share handwritten notes with other players using short share codes.

### Added

- "Share…" as the second item in the menu (also usable in singleplayer; setting `shareEnabled` to `false` in `config/mapscribble-ui.json` greys it out as "Off" and stops all network requests)
- The Share Notes screen with three tabs (Export, Import, My Codes). Opening the screen or switching tabs makes no network requests; requests only happen when you press Export, Preview or Delete
- Export: choose "Visible on the map", "All in this dimension" or "Picked notes" to create a share code (`K7QX-M2PD`). "Pick on Map…" returns to the map with a pick band so you can toggle notes by clicking or add them with a drag box. The first export (or after changing the endpoint or consent text version) shows a consent screen before sending. Closing the screen while exporting keeps the request running and reports the result on the hint line
- Import: accepts lowercase, missing hyphens, full-width letters/digits and spaces, normalizes to `K7QX-M2PD`, and previews note counts by type, dimension, area and target before importing. Codes from another dimension cannot be imported until you go there, and the entered code is remembered until you disconnect. Imports are all-or-nothing and can be undone (and redone) in one step from the screen or with Ctrl+Z on the map
- My Codes: stores exported codes (including the endpoint used and deletion key) in `mapscribble/shares.json`, sorted newest first, with copy and confirmed delete. Delete requests go to the endpoint stored for that code. While the ledger is unreadable, exporting is blocked and the file is never overwritten automatically; "Start a New List…" renames it to `shares.json.broken-<timestamp>` and starts empty. Codes that failed to save to disk remain visible and deletable until you close the game
- Added `shareEndpoint`, `shareEnabled`, `shareConsentedEndpoint` and `shareConsentVersion` to `config/mapscribble-ui.json`
- Texts for the Share Notes screen, pick band, consent screen, errors and map hint notices (Japanese and English)

### Fixed

- Minecraft 1.18.2, 1.19.2 and 1.20.1: the background (dimming and panel) of the Notebooks screen was not drawn. On 1.20.1 the note editor had the same problem
- Minecraft 1.18.2 and 1.19.2: the white focus outline could stay on the previous control after clicking another one
- Minecraft 1.21.4 and older: the shapes of text behind a screen or menu could show through it
- Minecraft 1.18.2: the space before "[In use]" in the notebook list appeared as a box

## [0.5.0] - 2026-12-22

Added support for Minecraft 1.19.2 and 1.18.2 (Fabric and Forge).

### Added

- Jars for four new combinations: Minecraft 1.19.2 and 1.18.2 on Fabric and Forge (Java 17). MapScribble now supports 25 combinations
- Map mods that work on these four combinations: JourneyMap (the 5 series; 5.8.4 or later on 1.18.2, 5.9.0beta2 or later on 1.19.2), Xaero's World Map (1.30.0 or later), Xaero's Minimap (24.6.1 or later) and FTB Chunks (1802.3.5-build.128 or later on 1.18.2, 1902.3.9-build.162 or later on 1.19.2). As on the other versions, any one of them is enough. Notes can also be shown on the JourneyMap and Xaero's Minimap minimaps (FTB Chunks' minimap is not supported)

## [0.4.0] - 2026-11-24

Notes can now be kept separately for each backend server behind a proxy such as Velocity. Your existing notes are not removed.

### Added

- Per-server notes behind a proxy (Velocity and the like). When the world seed hash of the same dimension changes within one connection to the same address, that address is split automatically. Each backend server gets its own "notebook", and notes are saved into the notebook of the server you are on (`mapscribble/servers/<address>/nb-…/`, recorded in `notebooks.json` in the same folder). Ordinary servers and singleplayer behave as before. To keep servers that change the seed on every join from creating notebooks endlessly, at most 8 notebooks are created automatically per address
- A menu button on the tool band. Its "Notebooks…" item opens the notebook screen (multiplayer only; in singleplayer it is greyed out and reads "Per world")
- The notebook screen: turn the split on or off for the address (you can also split by hand), switch notebooks by clicking one in the list (with the list focused, Up / Down moves the cursor and Enter switches; focus, cursor and any name being typed are kept when you resize the window, change the GUI scale or come back from the confirmation screen; on an address that is not split, notebooks are shown as greyed-out rows you cannot click; an empty name reads "(no name)", and automatic names are "Notebook N"), rename a notebook (duplicate names are detected ignoring case and full-width / half-width forms), and create a new one. There is no way to delete a notebook
- Moving pre-split notes into the notebook in use, with "Move all here (N)…" (only the pre-split notes of the current dimension) and "Move visible" on the notebook screen (a confirmation screen is shown). A move can be undone from the screen or with Ctrl+Z on the map. Before the first move, the original file is kept once in the same folder as `<file name>.before-split.bak`
- Pre-split notes look the same on the map; only when you hover over one with the eraser or edit tool, it says "Pre-split note (shown on every server)"
- New notices on the hint line below the band ("Notebook: …", "Notes are now split by server", "Notes moved: …", "Moved notes put back", "Move failed", "Imported 0.1.0 notes as notebooks", and so on)
- Importing 0.1.0 notes: when one address has two or more 0.1.0 folders (under JourneyMap's `data/mp/`), each folder is imported as its own notebook

### Changed

- The tool band layout was finalised. The top row gained the menu button, and the bottom row changes with the selected tool (outline: line width, fill opacity, color; line: line width, color; text: text size, color; eraser and edit have no settings and show "No settings for this tool"). The fill opacity of outlines can now be chosen from the band. The band is a little wider (a position saved far to the right in an older version is pulled back so it does not go off screen)
- Rarely used features such as the notebook location are gathered in the menu, so the band is not filled with buttons
- The undo / redo history is now also discarded when you move to another backend server behind a proxy, and the "Ctrl+Z to undo" notice that is showing disappears with it
- The new 0.4.0 texts are available in all 10 languages (German, Spanish, French, Korean, Brazilian Portuguese, Russian, Simplified and Traditional Chinese were added)

### Fixed

- Starting a drag from the margin of the tool band could open the line-note screen. A drag that starts on the band no longer starts drawing a line after you leave the band
- The hint line below the band (button descriptions and notices) was not being drawn in 0.2.0 and 0.3.0. It is back, with a dark background so it stays readable on bright terrain, and it appears above the band when you move the band near the bottom edge of the screen
- After moving the band, the clickable area of the buttons could be off from where the buttons were drawn
- On closing the game, the last changes (within about 1 second of editing) could fail to be saved. Pending notes are now written out when the game closes
- Opening the notebook screen while notebooks were still loading left it stuck on "Loading…" with no rows, even after loading finished. The rows now appear as soon as loading finishes, without any input
- Notes drawn in 0.1.0 were not carried over in 0.2.0 and later. 0.1.0 saved them in JourneyMap's per-world folder (`journeymap/data/{mp,sp}/<folder>/addon-data/mapscribble/`), but the carry-over looked in a different place. The old files are left untouched
- Undoing a move with Ctrl+Z on the map now shows the same "Moved notes put back" notice as the screen's Undo button
- After moving pre-split notes, the count on "Move visible" stayed at the old number. It now shows the number still left (the button is disabled at 0), and the "Notes moved" notice shows the number that actually moved
- On a connection where the world cannot be identified, clicking a notebook in the list did nothing. You can now pick one by hand, and that notebook is used for this connection. "New notebook" also no longer shows a wrong "Notebook: …" notice after closing when the pick failed
- With "Notebook １" (full-width digit) or "Notebook1" already present, "New notebook" proposed a name that duplicated it. Numbers are now counted the same regardless of spaces or full-width / half-width forms, so the next name is "Notebook 2"
- On the notebook screen, clicking a row with the mouse while the list could not be clicked (during a move, or on an address that is not split) left the cursor on that row. The cursor no longer moves

### About your existing notes

- Notes that were in the address folder before the split (those drawn in 0.2.0 and 0.3.0) are not deleted, moved or renamed. After the split they still show on every server and can still be edited (edits are written to the original file)
- If you go back to 0.3.0, the notes in the address folder are still shown. Notes drawn in notebooks, and notes moved into notebooks, are not visible in 0.3.0 (the files stay on disk)

### Known limitations

- Two servers with the same seed cannot be told apart, so they are not split automatically (switch by hand on the notebook screen)
- When a server hides the seed and the value cannot be read, the address is not split automatically (notes are written to the same place as before)

## [0.3.0] - 2026-11-10

### Added

- The pencil button at the top right of the full-screen map in Xaero's World Map, FTB Chunks and JourneyMap 5.10 (when the official JourneyMap plugin is not active) can now be moved. Drag it with the left mouse button, or Shift+click to pick it up and click again to place it. Right-click returns it to the default position, and Esc (or right-click while holding it) cancels the move. The position is remembered per map mod in `config/mapscribble-ui.json` (`toggleButtons`), as the distance from the nearest screen edges. The buttons that the official JourneyMap plugin places in its right-hand column are not affected
- The pencil button's tooltip now explains how to move it (and how to reset it once moved), in all 10 languages

### Changed

- The pencil button now toggles drawing mode when the mouse button is released instead of when it is pressed, since a press alone cannot tell a click from a drag. A simple click works as before

### Fixed

- In Xaero's World Map on Minecraft 1.20.1 and others, the pencil button covered the map's direction overlay (N/E/S/W) and could not be moved
