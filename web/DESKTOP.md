# BeamRemote desktop app (Windows)

The desktop wrapper uses Tauri 2 and the existing React interface.

## Requirements

- Node.js 20 or newer
- Rust stable (`rustup default stable`)
- Microsoft C++ Build Tools with the “Desktop development with C++” workload
- WebView2 Runtime (included with current Windows 10/11 installations)

## Run in development

```powershell
npm install
npm run desktop:dev
```

## Build an installer

```powershell
npm run desktop:build
```

Installers are written under `src-tauri/target/release/bundle/`.
