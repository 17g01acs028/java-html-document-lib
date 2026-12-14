# pdf-filler-lib-java — backup info

> Backed up on **2026-12-13** from a Mac that was being reset. This file was added by the backup; it is not part of the original project.

## Where it came from

| | |
|---|---|
| Original location | `/Volumes/code2/Pdf_filler/pdf-filler-lib-java` |
| What it was | your git repo `17g01acs028/java-html-document-lib` — local commits and uncommitted changes were saved on a `backup/2026-12-13/…` branch. `main` and your other branches were not touched. |
| Backed up to | [17g01acs028/java-html-document-lib](https://github.com/17g01acs028/java-html-document-lib) → branch [`backup/2026-12-13/pdf-filler-lib-java--main`](https://github.com/17g01acs028/java-html-document-lib/tree/backup/2026-12-13/pdf-filler-lib-java--main) |
| Original remote | `17g01acs028/java-html-document-lib` (local branch `main`) |
| Note | this branch holds the local branch `main`, which was never pushed |

## About the project

**PDF Template Studio**

The HTML Template Studio is the main application at `/`. It creates reusable document templates with text variables, image variables, shapes, backgrounds, and API PDF generation.

- **Stack:** Java / Maven, Docker
- **Main languages (files):** Java (22), HTML (10), JavaScript (6), CSS (6), XML (5)
- **Files in backup:** 115
- **Project README:** [`README.md`](README.md)

Top-level layout:

```
.DS_Store
.dockerignore
.idea/
Dockerfile
README.md
data/
docs/
pdf.pdf
pom.xml
src/
target/
```

## How to restore

```bash
cd "/Volumes/code2/Pdf_filler/pdf-filler-lib-java"   # or a fresh clone of 17g01acs028/java-html-document-lib
git fetch origin backup/2026-12-13/pdf-filler-lib-java--main
git checkout -b restore origin/backup/2026-12-13/pdf-filler-lib-java--main
```

Then:

- Reinstall dependencies (`npm install`, `flutter pub get`, `pip install -r requirements.txt`, …). `node_modules`, `vendor`, virtualenvs, build output, logs and IDE folders were **not** backed up.
- Copy back any `.env` / key / credential files from the secrets vault (below).

## Secrets removed from this backup

None found.
