# Third-party notices

## Ayu colors

The application's Ayu Dark and Ayu Light palettes are inspired by the
[Ayu color scheme](https://github.com/ayu-theme/ayu-colors).
Palette reference: `themes/dark.yaml` and `themes/light.yaml` in that repository.
The application adapts these colors for Swing controls and readable foregrounds.

## FlatLaf

The application uses [FlatLaf](https://github.com/JFormDesigner/FlatLaf),
Copyright FormDev Software GmbH, under the
[Apache License 2.0](https://github.com/JFormDesigner/FlatLaf/blob/main/LICENSE).
FlatLaf provides Swing control rendering and platform menu integration;
the application supplies its own two palettes and retains native window decorations.

## SQLite JDBC

The application uses [Xerial SQLite JDBC](https://github.com/xerial/sqlite-jdbc)
for its embedded database, under the [Apache License 2.0](https://github.com/xerial/sqlite-jdbc/blob/master/LICENSE).
SQLite is embedded; a separate database server or SQLite installation is not required.

## Gson

JSON language catalogs are read using [Gson](https://github.com/google/gson),
Copyright Google Inc., under the
[Apache License 2.0](https://github.com/google/gson/blob/main/LICENSE).

## PDFium

Reader renders PDF pages with [PDFium 162.0.8230.0](https://pdfium.googlesource.com/pdfium/+/2be387ab2df44893ceeafda0a692c20c48bad941/),
copyright 2014 The PDFium Authors. Original code copyright 2014 Foxit
Software Inc. The JAR includes the shared libraries from
[Benoît Blanchon's chromium/8230 release](https://github.com/bblanchon/pdfium-binaries/releases/tag/chromium/8230)
without V8 or XFA. Reader uses Java's Foreign Function & Memory API.

This software is based in part on the work of the Independent JPEG Group.
This software is based in part on the work of the FreeType Team.
Portions of this software are copyright © 2026 The FreeType Project
([www.freetype.org](https://freetype.org/)). All rights reserved.

In the JAR, see `META-INF/licenses/pdfium/<platform>/` for each bundled
platform. Desktop packages contain the library for the host. The standalone
JAR includes `mac-arm64`, `linux-x64` and `win-x64`. The MIT license in `LICENSE`
covers the packaging project. The BSD 3-Clause and Apache 2.0 terms for
PDFium are in `licenses/pdfium.txt`. The remaining files in `licenses/`
cover components including Anti-Grain Geometry, FreeType, HarfBuzz, ICU,
Little CMS, libjpeg-turbo, OpenJPEG, Brotli, zlib, libyuv, Abseil, Dragonbox,
fast_float, Highway, simdutf, LLVM and the Rust standard library.
`META-INF/licenses/pdfium/` also contains `OpenJPEG.txt` with additional
codec notices, including the HT decoder, and the LLVM project licenses
`libcxx.txt` and `libcxxabi.txt`.

### Corresponding source

1. Download the [Reader source](https://github.com/Saivrem/yonaka-reader/releases)
   for the same release. It includes the FFM binding, Gradle build and
   `src/main/resources/pdfium.properties` with the expected SHA-256 values.
2. Get the [PDFium source tree](https://pdfium.googlesource.com/pdfium/+/2be387ab2df44893ceeafda0a692c20c48bad941/)
   and its [pinned dependencies](https://pdfium.googlesource.com/pdfium/+/2be387ab2df44893ceeafda0a692c20c48bad941/DEPS).
   Each platform directory above contains `VERSION`, the GN build arguments
   in `args.gn` and the source manifest `revinfo.json`. Each Git entry gives
   its checkout path, public repository URL and exact commit in `rev`.
   Entries with a null revision point to tool packages. The
   [Rust source](https://github.com/rust-lang/rust/tree/b8794ab3b96cbe1cd0698ecec35b7ffcedc9e995)
   and [Chromium Rust build scripts](https://chromium.googlesource.com/chromium/src/tools/rust/+/5c306afeefcedba65b2980abbb312c3d7422bd4e/)
   correspond to the toolchain in `DEPS`.
3. Use the [packaging source and patches](https://github.com/bblanchon/pdfium-binaries/tree/1534a5845fe94615e981afcc3eb3bc1663c89c80)
   from the [build workflow](https://github.com/bblanchon/pdfium-binaries/blob/1534a5845fe94615e981afcc3eb3bc1663c89c80/.github/workflows/build.yml).
   Work in a fresh, disposable build environment. The scripts install
   system tools and clean existing checkouts. In `steps/02-checkout.sh`,
   pin the `gclient sync -r` revision to
   `2be387ab2df44893ceeafda0a692c20c48bad941` instead of a moving branch.
   Run the shared build with `PDFium_VERSION=162.0.8230.0` and the matching
   target (`./build.sh mac arm64`, `./build.sh linux x64` or
   `./build.sh win x64`). Compare the resulting checkout revisions and GN
   arguments with the files in the JAR. To use a rebuilt library, update
   the archive location and hashes in the Reader source and rebuild it.

## Apache PDFBox

[Apache PDFBox](https://pdfbox.apache.org/) reads PDF structure and page
geometry and renders pages and previews when PDFium is unavailable or fails.
PDFBox and FontBox are distributed under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

## JPEG 2000

[jpx-imageio 0.1.0](https://github.com/pcorless/jpx-imageio/tree/v0.1.0) decodes
JPEG 2000 images embedded in PDFs. Copyright 2026 Patrick Corless, licensed under
Apache License 2.0. The decoder includes code derived from OpenJPEG 2.5.4 under
the BSD 2-Clause license. The application JAR contains the decoder’s LICENSE,
NOTICE and OpenJPEG copyright and license under `META-INF/licenses/jpx-imageio-0.1.0/`.

## Other bundled components

Logback Classic and Core 1.6.6, copyright QOS.ch, are distributed here under
the GNU Lesser General Public License 2.1. The JAR includes the upstream
notice and license in `META-INF/licenses/logback/`. The
[corresponding source](https://github.com/qos-ch/logback/tree/v_1.6.6)
and the application's Gradle build are available to rebuild the combined JAR.

SLF4J API is distributed under the MIT license. Apache Commons Lang, Apache
Commons Logging, the Apache JBIG2 ImageIO decoder and Google's Error Prone
annotations are distributed under the Apache License 2.0. The JAR includes
the Apache license in `META-INF/licenses/flatlaf-3.8/LICENSE` and the
component notices supplied by their publishers.
