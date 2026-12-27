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

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target("app/src/**/*.kt")
        targetExclude("**/build/**/*.kt")
        ktfmt("0.54").kotlinlangStyle()
        licenseHeaderFile(rootProject.file("config/license-header.txt"))
    }

    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts")
        ktfmt("0.54").kotlinlangStyle()
        licenseHeaderFile(rootProject.file("config/license-header.txt"), "(^(?![\\/ ]\\*).*$)")
    }
}
