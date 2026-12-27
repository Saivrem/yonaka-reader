# Native packages

[Download and install](../README.md#install) · [Build and test](building.md) · [Automatic releases](#automatic-releases)

Build on the target OS with JDK 25. Each native package includes Java.
Uninstalling leaves books and [profile data](storage.md) in place.
For portable builds, extract the whole archive and keep its directory intact.

## Standalone macOS application

With Python 3 installed, run the [macOS build](../gradle/macos.gradle).

```sh
./gradlew clean test packageDmg
```

Open the DMG in `build/macos/dmg/`, drag **Yonaka Reader.app** into
**Applications** and eject the image. To uninstall, quit Reader and move the app to Trash.
CI builds for Apple Silicon. Local builds match the JDK architecture.

Finder lists Reader under **Open With** for JPG, JPEG, PNG, GIF, ZIP, CBZ and PDF.
Your defaults stay unchanged. Reader opens the first selected file, even when already running.

The app uses an ad hoc signature and has no Apple notarization. Gatekeeper may
block downloaded builds. The [bundle configuration](../packaging/macos/configure_bundle.py)
keeps `org.dustyroom.mangareader` and displays the Gradle version.
The internal `CFBundleVersion` adds one to the major number so it stays positive.

## Windows packages

On Windows x64, install PowerShell 7 and the Windows SDK (`mt.exe`).
For MSI, put WiX Toolset 3.x `candle.exe` and `light.exe` on `PATH`.

```powershell
.\gradlew.bat clean test packageMsi packageWindowsZip
```

Find both builds under `build/desktop-packages/windows/`.

- **MSI** · Run the installer in `msi/` for the current user. Remove Reader in **Windows Settings → Apps**.
  The [setup wizard](../packaging/windows/ShortcutPromptDlg.wxs) registers ZIP, CBZ,
  PDF, JPG, JPEG, PNG and GIF under **Open with**. All boxes start unchecked.
  Select formats or **Select all** to open Windows Settings at **Finish**.
  Confirm any default changes there. An empty selection or silent install skips Settings.
- **ZIP** · Extract the archive in `portable/` and run `Yonaka Reader.exe`.
  This copy leaves file associations alone. Delete the folder to uninstall.

Both launchers use UTF-8 for names such as `日本語.zip` on Windows 10 version 1903
and later. The binaries are unsigned. Windows may warn or block the launch.

## Ubuntu packages

CI builds on Ubuntu 22.04 x64. From a desktop installation, run the
[Linux build](../gradle/desktop-packages.gradle).

```sh
sudo apt install fakeroot xdg-utils
./gradlew clean test packageDeb packageLinuxTar
```

- **DEB** · `sudo apt install ./build/desktop-packages/linux/deb/*.deb` installs
  the desktop launcher and file associations. Remove with `sudo apt remove yonaka-reader`.
- **TAR.GZ** · Extract the archive in `build/desktop-packages/linux/portable/`.
  From the directory containing the extracted folder, run `"./Yonaka Reader/bin/Yonaka Reader"`.
  Delete the extracted folder to uninstall.

## Package checks

Each desktop package contains a JAR with the host's [verified PDFium library](building.md#pdf-rendering).
The bundled Java runtime renders a synthetic page and checks its size, colors,
rotation, transparency and annotation. On supported systems the check fails
if rendering silently falls back to PDFBox. CI also checks the [extracted MSI and DEB](../packaging/tools/verify_installer.py)
and [installs and removes them](../packaging/tools/verify_uninstall.py) on disposable runners.
Windows CI exercises the wizard, file registrations and ZIP opening in both launchers.
Manually check Finder, Explorer and the handoff to Windows Settings.

## Automatic releases

After all three platforms pass on a push to `main`, the [release job](../.github/workflows/ci.yml)
tags the tested commit as `vMAJOR.MINOR.PATCH` using the [Gradle version](../build.gradle).
Pull requests only run verification. Published versions are skipped.

The [publisher](../packaging/tools/publish_release.py) reuses the five native packages
and runnable JAR from that run. It adds `SHA256SUMS`, links the versioned
[PDFium sources and licenses](../THIRD_PARTY_NOTICES.md#pdfium) in the generated release notes
and verifies every draft asset by size and SHA-256 before publication.

If an upload fails, rerun the failed job to resume the draft for the same commit.
A conflicting draft or tag stops publication. Only the release job receives
`contents: write`. Repository rules must allow `GITHUB_TOKEN` to create release tags.

Run the release automation tests locally with `python3 -m unittest discover -s packaging/tests -v`.
