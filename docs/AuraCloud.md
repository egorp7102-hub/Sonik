# Aura Cloud

Aura Cloud uses a folder synchronized by the official OneDrive, Google Drive, or another desktop cloud-drive application. The provider application handles account sign-in and uploads/downloads. Aura does **not** ask for or store the cloud provider password, and this repository does not host a separate Aura-owned cloud server.

## Connect a computer

1. Install the official desktop sync application for the cloud provider you use.
2. Sign in to that provider inside its official application.
3. Wait until the provider shows that its local sync folder is available on this computer.
4. Open Aura Launcher → Tools → **Папка Aura Cloud** and choose the provider's synchronized folder (for example, the OneDrive folder or Google Drive folder).
5. Aura creates an `AuraCloud` folder with `snapshots` and `backups` subfolders. The launcher also writes `config/aura-cloud.json` for the selected Minecraft instance so Aura Client can find the same cloud folder in-game.

## Sync settings and backups

- In Minecraft, open Aura Client → **Aura Cloud** → **Создать копию**. This saves an immutable local snapshot and, when the provider folder is available, a copy in `AuraCloud/snapshots`.
- On another computer, sign into the same cloud provider, choose the same synchronized folder in Aura Launcher, launch the same supported Minecraft profile, then open Aura Cloud → **Восстановить последнюю**.
- In Aura Launcher → Tools → **Создать резервную копию**, create a ZIP backup. Then use **Синхронизировать резервную копию** to copy the ZIP to `AuraCloud/backups` and publish the current `aura.json` settings snapshot.
- To restore a full game backup on another computer, use Tools → **Восстановить резервную копию** and select a ZIP from `AuraCloud/backups`.

## Data and privacy

- Settings snapshots are versioned JSON envelopes with a SHA-256 checksum. Files are written using a temporary file and atomic rename.
- Snapshots are never overwritten by another computer; each device creates a unique immutable file. The in-game screen checks both local and cloud snapshots and offers the newest valid one.
- Full ZIP backups have a SHA-256 sidecar file. Aura checks the ZIP CRC before copying it to the shared folder.
- Aura only synchronizes the Aura Client settings file and ZIP backups you explicitly choose. It does not upload worlds, account tokens, Microsoft/Ely.by credentials, or launcher account files automatically.
- The local link file stores the synchronized folder path, not the provider password.
- Keep the cloud folder private. Anyone who can access that folder can read its Aura settings and any ZIP backups placed there.

## Limitations

The cloud provider's desktop application must be installed, signed in, and actively synchronizing the selected folder. Aura writes to the local synchronized folder; the provider is responsible for transfer to its storage servers and to your other devices. Aura cannot confirm that the provider has finished uploading while its own client is offline or paused.

The first version syncs Aura Client settings and user-selected ZIP backups. It does not synchronize account credentials, launcher secrets, or Minecraft worlds automatically.
