# Quick Capture for Obsidian

A small Android app. Tap its icon, type, tap **Send to vault**. The capture is saved as a new `.md` file in the vault and folder you set.

## What it does

- **Three modes**: *Note* (free-form markdown), *Bullets* (every new line is a `- ` bullet), *Tasks* (every new line is a `- [ ] ` checkbox).
- **WYSIWYG editing**: bullets show as dots and tasks as real checkboxes. Headings show at full size. Bold, italic, strikethrough, ==highlight==, `code`, [[links]] and #tags are styled as you type. Markers fade while you edit a line and hide when you leave it.
- **Markdown shortcuts** work like in Obsidian: type `- `, `[ ] `, `# `, `## ` or `> ` at the start of a line.
- **Enter** continues a list. Enter on an empty item leaves the list (or outdents it). Backspace on an empty line removes it.
- **Toolbar** above the keyboard: add bullet, add checkbox, heading, bold, italic, strike, highlight, code, [[link]], quote, outdent, indent.
- **Pop-up mode** (on by default): opens as a floating card over whatever you were doing. Tap outside to close it (the draft is kept). It closes by itself after a send. The ⤢ button switches to full screen. Turn it off in Settings to always open full screen.
- **Settings**:
  - Vault location (any folder you can pick in Android's folder picker)
  - Which vault (folders that contain `.obsidian` are detected)
  - Capture folder (pick one, or type a path; missing folders are created)
  - Default mode
  - File name date format
  - Optional frontmatter with `created` and tags
- **Extras**: long-press the icon for *Task list / Bullet list / New note* shortcuts. Share text from any app into it. The draft survives closing the app. After saving, the snackbar's *Open* button opens the note in Obsidian.

## Get the APK (easiest: GitHub Actions)

1. Create a new **private** GitHub repo and push this folder to it. From Termux:
   ```sh
   cd QuickCapture
   git init && git add . && git commit -m "Quick Capture"
   git branch -M main
   git remote add origin git@github.com:<you>/QuickCapture.git
   git push -u origin main
   ```
2. On GitHub, open the repo, then **Actions → Build APK**. Wait for the green check (about 4 minutes).
3. Open the finished run and download **QuickCapture-apk** under *Artifacts*. Unzip it on your phone.
4. Tap `app-debug.apk` to install it. Android will ask you to allow installs from that app (your browser or file manager) the first time.

To update, push a change, wait for the new run, and install over the old version. Your settings stay.

## Or build with Android Studio

Open the `QuickCapture` folder, let Gradle sync, plug in the phone (USB debugging on), and press **Run**.

## First-run setup

The app opens on Settings the first time.

1. **Vault location → Choose**: pick the folder that holds your vaults (e.g. `Documents/Obsidian`), or a single vault folder. Then tap **Use this folder → Allow**.
   - Android won't let apps pick the storage root or `Download` itself. Pick a subfolder.
   - If your vault lives in Termux's home folder, open the picker's menu (☰) and choose **Termux**.
2. **Vault**: tap your vault (it's picked automatically if there's only one).
3. **Capture folder**: tap a folder, or type one like `Inbox`.

## Files it writes

The file name is the date format plus your title, e.g. `2026-12-21 0748 Grocery run.md`. If the name already exists, a number is added.

```markdown
## Tuesday

- [ ] Call the vendor about the pallet count
- [x] Cycle count aisle 4
	- [ ] Recount bin 4-12
```

Tabs are used for nesting, matching Obsidian.

## Notes

- This is a debug build, signed with the default debug key. That's fine for your own phone.
- minSdk 26 (Android 8), target SDK 35.
- Code: `app/src/main/java/com/sa/quickcapture/`
  - `Editor.kt` – the line rows and toolbar
  - `Markdown.kt` – serializing and the live-preview styling
  - `VaultStorage.kt` – finding vaults and writing files
  - `CaptureViewModel.kt` – editor behavior
