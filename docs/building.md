# Build and test Yonaka Reader

[Yonaka Reader](../README.md) · [Native packages](packaging.md)

## Build and test

Install JDK 25 and run the included Gradle wrapper from the repository root.
On Windows, use `.\gradlew.bat` in place of `./gradlew`.

```sh
./gradlew clean test fatJar
```

This runs the JUnit tests and writes the executable JAR to `build/libs/`.
Open `build/reports/tests/test/index.html` for individual results.

## Run

For development, run `./gradlew run`. To use the standalone JAR, open a terminal
in the download folder or `build/libs/` and run it with Java 25.

```sh
java -jar yonaka-reader-0.34.0.jar "/path/to/Volume 1.cbz"
```

Omit the path to start on Home, or pass one image, folder, PDF, ZIP or CBZ.

Gradle's `run`, the shared **Yonaka Reader** IntelliJ configuration, the JAR
and native packages include the required JVM options. If you launch
[`org.dustyroom.Main`](../src/main/java/org/dustyroom/Main.java) directly in your IDE,
add these **VM options**.

- All platforms · `--enable-native-access=ALL-UNNAMED` for SQLite and PDFium
- macOS · `--add-exports=java.desktop/com.apple.eawt.event=ALL-UNNAMED` for pinch zoom

## PDF rendering

Gradle fetches [PDFium 8230](https://github.com/bblanchon/pdfium-binaries/releases/tag/chromium/8230)
without V8 or XFA. Local development, tests and desktop packages use the
library for the current platform. The standalone `fatJar` task includes all
three libraries so the same file works across macOS arm64, Windows x64 and
Linux x64. Unsupported platforms use PDFBox.

The [build](../gradle/pdfium.gradle) checks the [pinned SHA-256 values](../src/main/resources/pdfium.properties)
before unpacking each archive and checks the native library before packaging.
A mismatch fails the build. Gradle caches the archives with its dependencies.
After the first successful build the same tasks can run with `--offline`.
In IntelliJ, delegate build and run to Gradle so `processResources` prepares
the library.

Reader verifies the selected library again before loading it through Java 25
FFM while PDFBox indexes the first PDF. A JAR launch extracts the library into a private
temporary directory and removes it on normal shutdown. Reader never downloads
native code. PDFBox handles the index, passwords and page geometry. It renders
pages with form widgets because the native annotation pass omits these fields.
The remaining pages still use PDFium. Reader falls back to PDFBox for the
document if the library is unavailable or invalid, or if the native renderer
reports an error or disagrees with the page count, rotation or dimensions.
A native crash can still terminate the JVM.

Reader prioritizes the visible page on the single PDFium worker. The sidebar
and grid request only visible thumbnails while retaining nearby icons for
scrolling back. If a turn cancels a shared page read, a still-visible thumbnail
checks for the replacement page before starting a separate render. Reader
continues to prefetch full pages for reading. When a PDF needs a cover in
Recent books and no artwork takes precedence, Reader can scale the displayed
first page without rendering it again.

To force PDFBox, run `./gradlew -Dyonaka.pdfium.path= run` or put
`-Dyonaka.pdfium.path=` before `-jar`. To diagnose restrictions on loading
libraries from temporary storage, set the property to an absolute path to a
regular file with the same pinned digest. A different build will be rejected.
When CI sets `YONAKA_EXPECTED_PDFIUM`, the packaged smoke test rejects any
`yonaka.pdfium.path` override, including an empty value.

### Verifying a PDFium update

Run `./gradlew verifyPdfiumProvenance` with an authenticated GitHub CLI.
CI performs this extra online check for all three archives. It verifies
membership in the pinned release and build provenance for the expected
workflow, branch, commit and GitHub-hosted runners. Normal local builds
require neither the CLI nor a GitHub token.

For an update, review the upstream source revision, packaging recipe, patches,
build flags, security fixes and [third-party notices](../THIRD_PARTY_NOTICES.md#pdfium).
Update the pins and source links together. Run the provenance check, both
rendering test suites and package checks on all supported systems. Do not
replace a pinned hash just because a download failed verification.

## Continuous integration

[GitHub Actions](../.github/workflows/ci.yml) tests and packages pull requests to
`main` and pushes to `main` on macOS, Windows and Linux. Reports, native packages
and one executable JAR are available for 14 days.

| Local check | What it verifies |
| --- | --- |
| `./gradlew pdfBoxTest` | Runs the PDF and navigation tests in a fresh JVM with native rendering disabled. |
| `./gradlew packagedStoreSmoke` | Checks [SQLite persistence, translations and PDF rendering](../src/test/java/org/dustyroom/persistence/PackagedStoreSmoke.java) in the packaged JAR. |
| `./gradlew launchSmoke` | Runs the packaged check, then repeats it with Gradle's Java launch settings and unapproved native calls denied. |

CI runs `pdfBoxTest` and `packagedStoreSmoke`. These checks run headless. Verify native menus,
drag-and-drop and display scaling on each desktop.
