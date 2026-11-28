# Contributing

Use a focused change with an explanation, reproducible steps and evidence from the relevant tests. Start with [local development](docs/development.md).

- Use synthetic users and records. Remove credentials, account identifiers, screenshots with personal data and local paths from attachments.
- Preserve Room migrations, account isolation, revocable leases and explicit fitness consent.
- Exercise failure paths when changing persistence, auth or sync. Use disposable local backends only.
- Include emulator/API and test scope in the PR. Mark checks you could not run.
- Keep Classic Glass changes focused and include cleared comparison images for visible changes.
