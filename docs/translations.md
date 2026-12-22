# Interface translations

[Yonaka Reader](../README.md) · [Profile locations](storage.md#profile-locations)

Open this guide from **Help → Translation guide**. Reader links to the latest copy on GitHub.

Choose **Options → Settings → Appearance → Language**, then **Apply** or **OK**.
Reader updates the interface immediately and saves the selection.
English (`en-US`), Russian (`ru-RU`) and Japanese (`ja-JP`) are included.

## Create, edit and share a translation

Open **Settings → Translations**.

| Action | Result |
| --- | --- |
| **Add translation…** | Enter a filename such as `de-AT`. Reader saves a copy of the English messages and opens the editor. |
| **Edit translation…** | Select an English label, enter its translation and choose **Save translation**. Editing a bundled language creates a local override. Saving the active language updates the interface immediately. |
| **Export JSON…** | Save the selected catalog to share or move to another profile. |
| **Import JSON…** | Install a catalog in the active profile. If a local name is taken, choose another to keep both. |

Local catalogs live in `translations/` inside the active data folder.
You can also put a JSON file there before startup. The filename determines
the local language ID, so `ru-RU.json` overrides bundled Russian.
Choose **Apply** or **OK** to switch to the selected language.

## Formatting

Each UTF-8 JSON catalog needs a nonempty `id`, a display `name` and a `messages` object.

```json
{
  "id": "de-AT",
  "name": "Deutsch (Österreich)",
  "messages": {
    "reading.progress": "Seite %1$d von %2$d"
  }
}
```

Translate message values only. Keep shortcut names, file extensions, Yonaka Reader
and Ayu unchanged. You can reorder placeholders while keeping their indexes and types.
Here `%1$d` is the current page and `%2$d` is the total. Use `%1$s` for a text argument,
`%%` for a percent sign and `\n` for a line break.

Reader uses English for missing messages and invalid format strings.
At startup it logs and skips malformed catalogs.

## Contribute a bundled language

1. Copy [en-US.json](../src/main/resources/i18n/en-US.json) beside the original.
   Use the same unique regional language tag for the filename stem and `id`, such as `de-AT`.
   Write `name` in that language. Gradle indexes the files automatically.
2. Translate the messages and run `./gradlew clean test fatJar`.
   [Tests](../src/test/java/org/dustyroom/be/i18n/I18nTest.java) check keys and placeholders.
3. [Launch Reader](building.md#run) and switch languages in both Ayu themes.
   Check menus, dialogs, Home and Library. Submit the JSON file in a pull request.

## Maintain translations

Add each new interface key to all three bundled catalogs. Use `I18n.text` for
messages created on demand. For live updates, use [UiText](../src/main/java/org/dustyroom/ui/i18n/UiText.java)
on the Swing event dispatch thread, including tooltips and accessible names.
In a `UiText.bind` callback, use its widget argument to preserve the weak reference.
