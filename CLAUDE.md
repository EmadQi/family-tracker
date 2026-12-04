# سجل العائلة (Family Tracker)

An Arabic, right-to-left web app where a family logs each day and gets summaries
over time. Live at https://emadqi.github.io/family-tracker/ (GitHub Pages from
`main`). It is in a tester phase (see `APP_VERSION` in `app.js`).
`README.md` (Arabic) explains the idea, features and version history: read it first.

## Talking to the owner
- Reply in Arabic, in the same plain Gulf dialect the app and README use
  (e.g. «وش»، «تبغى»، «عشان»). Keep explanations short and non-technical.
- All UI text is in that dialect too, not formal فصحى. Code comments may be
  Arabic or English; commit messages are English.

## Stack and files
Plain HTML/CSS/JS, no libraries, no build step, no package.json.
- `index.html` — page shell and bottom tabs (اليوم، الملخص، الفكرة، المشاركة، الإعدادات).
- `app.js` — everything UI: storage, migrations, entry screens, summaries, settings,
  sample family, tester tasks, feedback link, welcome and "what's new" dialogs.
- `analytics.js` — pure summary math (`window.Analytics` / `module.exports`). No item
  names are hard-coded: sick days come from items with `sickIndicator: true`.
- `analytics.test.js` + `tests.html` — tests for `analytics.js`.
- `styles.css` — light and dark themes, RTL.

## Run and test
- Serve locally: `python3 -m http.server 8744`, then open http://localhost:8744
  (`.claude/launch.json` has this as `family-tracker`).
- Tests: open http://localhost:8744/tests.html, or `node analytics.test.js` where Node
  exists (it is not installed on the owner's Mac).
- Check changes on a phone-sized viewport too: most users are on iPhone. Inputs must
  stay at 16px on phones so iOS Safari does not zoom in.

## Data rules
- Everything lives in `localStorage`; there are no accounts or servers. Keys:
  `family-tracker-v1` (the user's data), `family-tracker-demo` (sample family),
  `family-tracker-space` (which of the two is active), plus tester and
  seen-version keys. Never mix the user's data with the sample family.
- Changing the stored shape means bumping the data `version` and adding a step to
  `migrate()` in `app.js`, so testers' existing data keeps working.
- Medicines, vitamins and body temperature do not count as sick days.

## Shipping a new version
1. Bump `APP_VERSION` in `app.js` (e.g. `v0.9.1` → `v0.9.2`).
2. Replace the `WHATS_NEW` list in `app.js` with this version's changes, written for
   testers in the app's dialect (it shows once per version to returning users).
3. Add a row to «سجل النسخ» and update «النسخة الحالية» in `README.md`.
4. Commit and push to `main`; GitHub Pages deploys it (only after the owner
   approves, see below).

## Never publish to testers without approval
`main` is what testers see, so nothing reaches it until the owner says so.
- Work on a side branch (e.g. `claude/<short-name>`), commit there and push that
  branch. Never commit to or push `main`, and never merge into it, on your own.
- When the work is done, tell the owner what changed and how to check it. Offer to
  open a Pull Request so they can see the changed lines.
- Merge into `main` only after the owner gives a clear command such as «ادمجه في main».
  An earlier approval for other work does not carry over to this one.
