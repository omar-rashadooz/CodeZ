# CodeZ

A lightweight Android code editor by [omar-rashadooz](https://github.com/omar-rashadooz).

## Features
- Syntax colors: C, C++, Python, HTML, CSS, JavaScript, Java, Kotlin, Assembly, C#, Rust, Go
- Tabs, session restore, find and replace, file manager
- Termux terminal and Ollama AI chat

## Setup for the terminal
    mkdir -p ~/.termux
    echo "allow-external-apps=true" >> ~/.termux/termux.properties
    termux-reload-settings

For AI chat run `ollama serve` in Termux.

## Known limits
- Coloring is basic (pattern based), files up to 2 MB (90 KB through Termux).
- Interactive terminal programs (vim, REPLs) are not supported.

## Build
Add the secrets `KEYSTORE_B64` and `KEY_PASS`, then push. GitHub Actions builds the APK.

## License
GPL-2.0-or-later. Uses sora-editor (LGPL-2.1).
