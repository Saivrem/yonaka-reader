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
java -jar yonaka-reader-0.29.0.jar "/path/to/Volume 1.cbz"
```

Omit the path to start on Home, or pass one image, folder, PDF, ZIP or CBZ.

Gradle's `run`, the shared **Yonaka Reader** IntelliJ configuration, the JAR
and native packages include the required JVM options. If you launch
[`org.dustyroom.Main`](../src/main/java/org/dustyroom/Main.java) directly in your IDE,
add these **VM options**.

- All platforms · `--enable-native-access=ALL-UNNAMED` for SQLite
- macOS · `--add-exports=java.desktop/com.apple.eawt.event=ALL-UNNAMED` for pinch zoom

## Continuous integration

[GitHub Actions](../.github/workflows/ci.yml) tests and packages pull requests to
`main` and pushes to `main` on macOS, Windows and Linux. Reports, native packages
and one executable JAR are available for 14 days.

| Local check | What it verifies |
| --- | --- |
| `./gradlew packagedStoreSmoke` | Checks [SQLite persistence, translations and PDF image decoders](../src/test/java/org/dustyroom/persistence/PackagedStoreSmoke.java) in the packaged JAR. |
| `./gradlew launchSmoke` | Runs the packaged check, then repeats it with Gradle's Java launch settings and unapproved native calls denied. |

CI runs `packagedStoreSmoke`. Both checks run headless. Verify native menus,
drag-and-drop and display scaling on each desktop.
