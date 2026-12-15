# Shiguang (拾光)

A small private forum for teams: share interesting projects, articles and links you come across, and browse what others have shared.

It is adapted from the open-source project [Hundun-Bone](https://github.com/luofengwuqi/Hundun-Bone). The login, admin console and profile pages come from the original project; external services that a small team does not need (email and object storage) were removed, and a sharing feature was added.

The full documentation is in Chinese: see [README.md](README.md) and [docs/API.md](docs/API.md).

## Stack

- Backend: Java 17, Spring Boot 3, MyBatis, MySQL 8, Redis
- Frontend: Vue 3, Element Plus, Vite, pnpm
- Deployment: Docker Compose (scripts for running without Docker are in `deploy/native/`)

## License

Licensed under the [Mulan Permissive Software License, Version 2 (Mulan PSL v2)](LICENSE).
