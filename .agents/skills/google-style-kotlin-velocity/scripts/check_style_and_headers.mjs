#!/usr/bin/env node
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

import fs from "node:fs";
import path from "node:path";

const ROOT = process.cwd();
const HEADER_PATH = path.join(ROOT, "config", "license-header.txt");
const IGNORED_DIRS = new Set([".git", "build", ".gradle", ".idea", "node_modules"]);
const TARGET_EXTS = new Set([".kt", ".kts"]);
const MAX_LINE_LENGTH = 100;

const expectedHeader = fs.readFileSync(HEADER_PATH, "utf8").replace(/\r\n/g, "\n").trimEnd();

function walk(dir, out = []) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
        if (entry.isDirectory()) {
            if (!IGNORED_DIRS.has(entry.name)) {
                walk(path.join(dir, entry.name), out);
            }
            continue;
        }
        const ext = path.extname(entry.name);
        if (TARGET_EXTS.has(ext)) {
            out.push(path.join(dir, entry.name));
        }
    }
    return out;
}

const files = walk(ROOT).sort();
const errors = [];

const bracelessIfRegex = /^\s*if\s*\([^)]*\)\s*(?:return\b|continue\b|break\b)/;

for (const file of files) {
    const rel = path.relative(ROOT, file);
    const raw = fs.readFileSync(file, "utf8");

    if (raw.includes("\r")) {
        errors.push(`${rel}:1: uses CRLF line endings (expected LF)`);
    }

    const content = raw.replace(/\r\n/g, "\n");
    if (!content.startsWith(expectedHeader + "\n")) {
        errors.push(`${rel}:1: missing or mismatched BSD 3-Clause license header`);
    }
    if (!content.endsWith("\n")) {
        errors.push(`${rel}: missing trailing newline`);
    } else if (content.endsWith("\n\n")) {
        errors.push(`${rel}: has extra blank line at EOF`);
    }

    const lines = content.split("\n");
    if (lines.length > 0 && lines[lines.length - 1] === "") {
        lines.pop();
    }

    const imports = [];
    let inImports = false;
    let importsFinished = false;
    let inBlockComment = false;
    let inRawString = false;

    for (let i = 0; i < lines.length; i++) {
        const lineNum = i + 1;
        const line = lines[i];

        if (line.includes("\t")) {
            errors.push(`${rel}:${lineNum}: contains tab character (use 4 spaces)`);
        }
        if (/[ \t]+$/.test(line)) {
            errors.push(`${rel}:${lineNum}: trailing whitespace`);
        }
        if (line.length > MAX_LINE_LENGTH) {
            errors.push(`${rel}:${lineNum}: line length ${line.length} exceeds ${MAX_LINE_LENGTH}`);
        }

        const trimmed = line.trim();
        if (inBlockComment) {
            if (trimmed.includes("*/")) {
                inBlockComment = false;
            }
            continue;
        }

        const tripleQuoteCount = (line.match(/"""/g) || []).length;
        if (inRawString) {
            if (tripleQuoteCount % 2 === 1) {
                inRawString = false;
            }
            continue;
        }

        if (trimmed.startsWith("/*")) {
            if (!trimmed.includes("*/")) {
                inBlockComment = true;
            }
            continue;
        }
        if (trimmed.startsWith("//")) {
            continue;
        }

        if (trimmed !== "" && !trimmed.startsWith("*")) {
            const leadingSpaces = line.length - line.trimStart().length;
            if (leadingSpaces === 2) {
                errors.push(
                    `${rel}:${lineNum}: 2-space indentation detected (use 4-space Kotlin style)`,
                );
            }
        }

        if (tripleQuoteCount % 2 === 1) {
            inRawString = true;
        }

        if (trimmed.startsWith("import ")) {
            if (importsFinished) {
                errors.push(`${rel}:${lineNum}: import appears outside single import block`);
            }
            inImports = true;
            if (/\.\*/.test(trimmed)) {
                errors.push(`${rel}:${lineNum}: wildcard import is forbidden: ${trimmed}`);
            }
            imports.push({ lineNum, text: trimmed });
        } else if (inImports && trimmed !== "") {
            inImports = false;
            importsFinished = true;
        }

        if (bracelessIfRegex.test(line)) {
            errors.push(`${rel}:${lineNum}: braceless if statement (always use braces)`);
        }
    }

    for (let i = 1; i < imports.length; i++) {
        if (imports[i].text < imports[i - 1].text) {
            errors.push(
                `${rel}:${imports[i].lineNum}: import out of ASCII order: "${imports[i].text}" after "${imports[i - 1].text}"`,
            );
        }
    }
}

if (errors.length > 0) {
    console.error(`Style & header check FAILED (${errors.length} issue(s) across ${files.length} file(s)):`);
    for (const err of errors) {
        console.error(`  ${err}`);
    }
    process.exit(1);
}

console.log(`Style & header check PASSED (${files.length} file(s) checked).`);
