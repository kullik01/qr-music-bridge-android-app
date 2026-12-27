---
name: google-style-kotlin-velocity
description: Use when creating, editing, refactoring, or reviewing Kotlin or Gradle Kotlin DSL source files in this repository to keep architecture simple, maintain high developer velocity, apply the official Android / Google Kotlin style guide, and enforce BSD 3-Clause license headers.
---

# Android / Google Kotlin Style & Velocity

## Overview

Keep the codebase flat, cohesive, and formatted in the official Android / Google Kotlin style (`https://developer.android.com/kotlin/style-guide`) with automated checks so developers move fast without ceremony or style drift.

## When to Use

- Creating, editing, refactoring, or reviewing any `.kt` or `.kts` file
- Consolidating fragmented files or removing duplicate constants/configuration
- Adding license headers or checking repository style compliance

When NOT to use: non-code assets (images, binary files, third-party vendored code).

## Quick Reference Rules

| Area | Rule |
|---|---|
| **Simplicity & Velocity** | Group cohesive small models/state in one file (`TrackModels.kt`, `Theme.kt`, `ScannerViewModel.kt`). Share cross-client constants/config (`HttpConfig.kt`). Keep manual DI flat—no DI framework for a small app. Isolate domain/data logic in pure Kotlin for fast JVM tests. |
| **Android / Google Kotlin Style** | 4-space indent, 4-space continuation indent, 100-column max line length, LF line endings, single trailing newline, no tabs or trailing whitespace. K&R braces—**always** use braces `{}` on `if`, `else`, `for`, `while` statements (single-line `if (...) a else b` expressions are allowed). Single ASCII-sorted import block with zero wildcard (`*`) imports. Concise KDoc on non-obvious public APIs. |
| **License Header** | Every `.kt` and `.kts` file starts at line 1 with the exact header in `config/license-header.txt`, including `Copyright (c) 2026, Hannah Kullik` and `SPDX-License-Identifier: BSD-3-Clause`. |
| **Developer Convenience** | Rely on `.editorconfig`, `kotlin.code.style=official`, Spotless (`./gradlew spotlessApply` / `./gradlew spotlessCheck` with `ktfmt("0.54").kotlinlangStyle()`), and verify offline with `node .agents/skills/google-style-kotlin-velocity/scripts/check_style_and_headers.mjs`. |

## Example (Before → After)

```kotlin
// Before: missing header, 2-space indent, wildcard import, braceless if statement
import com.qrmusicbridge.domain.model.*

fun parse(raw: String): SpotifyTrack? {
  if (raw.isBlank()) return null
  return parseValid(raw.trim())
}

// After: BSD 3-Clause header, 4-space indent, explicit imports, braced if statement
/*
 * Copyright (c) 2026, Hannah Kullik
 *
 * Licensed under the BSD 3-Clause License (the "License"); you may not use this
 * file except in compliance with the License. You may obtain a copy of the
 * License in the root LICENSE file or at:
 * https://opensource.org/licenses/BSD-3-Clause
 *
 * SPDX-License-Identifier: BSD-3-Clause
 */

import com.qrmusicbridge.domain.model.SpotifyTrack

fun parse(raw: String): SpotifyTrack? {
    if (raw.isBlank()) {
        return null
    }
    return parseValid(raw.trim())
}
```

## Verification

Run after every edit batch:

```bash
node .agents/skills/google-style-kotlin-velocity/scripts/check_style_and_headers.mjs
```

When Android SDK/Gradle are available, also run:

```bash
./gradlew spotlessCheck testDebugUnitTest assembleDebug
```

## Common Mistakes & Red Flags

| Excuse | Reality |
|---|---|
| "2-space indent is more compact" | The official Android / Google Kotlin style guide uses 4 spaces (`ktfmt.kotlinlangStyle()` and Android Studio default). |
| "Single-line `if (x) return null` is cleaner" | Control-flow `if` statements always require braces `{}`. Only single-line `if (...) a else b` expressions omit them. |
| "I'll add license headers in a later pass" | Every new or edited `.kt` or `.kts` file must start with `config/license-header.txt` immediately. |
| "Every data class deserves its own file" | Splitting 10-line models adds navigation friction. Group cohesive models together. |
| "One long line in a test fixture won't hurt" | Wrap or concatenate strings to stay within 100 columns everywhere. |
