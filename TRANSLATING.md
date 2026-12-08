# Translating Autospot

Thank you for helping! Autospot is translated with plain Android string files. You only need a **GitHub account and a web browser**: no Android Studio, no build tools.

English is the default language. Italian is maintained by the author.

## Add a new language (in the browser)

1. Open [`app/src/main/res/values/strings.xml`](app/src/main/res/values/strings.xml) and click **Copy raw file** (the copy icon above the file).
2. Go back to the repository's [`app/src/main/res`](app/src/main/res) folder, click **Add file › Create new file** and name it

   ```
   app/src/main/res/values-XX/strings.xml
   ```

   where `XX` is your [language code](https://en.wikipedia.org/wiki/List_of_ISO_639_language_codes): `de`, `fr`, `es`, `pt-rBR` (Brazilian Portuguese), `zh-rCN` (Simplified Chinese)…
   GitHub will automatically create your own copy (*fork*) of the project.
3. Paste the file and translate **only the text between the tags**, not the `name="…"` attributes.
4. Delete the lines marked `translatable="false"`. They are not translated.
5. Click **Commit changes…** and then **Create pull request**. That's it!

You don't need to translate everything in one go: missing strings are shown in English.

Your language is picked up automatically: it appears in **Settings › Language** inside the app and in the system's per-app language settings (Android 13+). There is nothing else to configure.

## Update an existing translation

Open `app/src/main/res/values-XX/strings.xml`, click the pencil icon (**Edit this file**), compare it with the English file, add or fix strings, and open a pull request.

## Rules for the string files

| You see | Meaning | What to do |
|---|---|---|
| `%1$s`, `%2$d` | Placeholders for names, numbers… | Keep them exactly; you may move them inside the sentence |
| `%%` | A literal percent sign | Keep it as `%%` |
| `\'` and `\"` | Apostrophe and quote | Always write them with the backslash |
| `\n` | Line break | Keep it |
| `<plurals>` | Different text for 1 / many | Translate every `<item>`; add the quantities your language needs (`zero`, `one`, `two`, `few`, `many`, `other`) |
| `…` | Ellipsis character | Prefer it to three dots |

Keep texts short: many of them are buttons and switches. Use the tone of the system settings of your language. Use the same name as your phone does for "Quick Settings", "Hotspot", "Do Not Disturb" and similar terms, so users recognize them.

## Store description (optional)

The texts shown on F-Droid are in [`fastlane/metadata/android`](fastlane/metadata/android). To translate them, create a folder with your locale (for example `de-DE`) containing:

- `short_description.txt`: max 80 characters
- `full_description.txt`: HTML is allowed (`<p>`, `<b>`, `<ul><li>`)
- `changelogs/<versionCode>.txt`: optional, max 500 characters

## Questions

Open an [issue](https://github.com/lorisilbagnino/autospot/issues) if anything is unclear or if a text needs context.

---

**Italiano** – Per tradurre Autospot basta il browser: copia `app/src/main/res/values/strings.xml` in `app/src/main/res/values-XX/strings.xml` (dove `XX` è il codice della lingua), traduci il testo tra i tag lasciando invariati `name` e segnaposto come `%1$s`, poi apri una pull request. GitHub crea il fork per te.
