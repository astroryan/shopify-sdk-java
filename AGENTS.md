# AGENTS.md

This file defines working conventions for the entire repository.

## Purpose
- Maintain a Java commerce SDK for Shopify, SHOPLINE global, SHOPLINE Asia and Cafe24 with small, targeted changes.
- Prefer fixes at the root cause over local workarounds.
- Keep behavior, naming, and package structure consistent with adjacent code.

## Repository Conventions
- Treat this as a JVM project first: preserve existing build tooling and dependency management.
- This is a Gradle multi-module build. Use the wrapper, `./gradlew`; there is no Maven build.
- Modules: `core`, `shopify`, `shopline-global`, `shopline-asia`, `cafe24`, `spring-boot-starter` (published as `io.github.astroryan:commerce-sdk-<module>`), and the included build `build-logic` (convention plugins and the two client generators, not published).
- Keep production code under `<module>/src/main/java` and tests under `<module>/src/test/java`; the contract kit is `core/src/testFixtures/java`.
- The schema files the native clients are generated from are committed under `<module>/spec/`. The generated code is written to `<module>/build/generated/` at build time and is never committed.
- Do not commit build outputs, local IDE files, or generated artifacts.

## Editing Rules
- Make the smallest change that fully solves the task.
- Do not rename public APIs, packages, or modules unless the task explicitly requires it.
- Follow the existing code style in the touched files instead of reformatting unrelated sections.
- Avoid adding new dependencies unless they are clearly necessary.
- Add brief comments only when the logic is genuinely non-obvious.

## Testing
- Validate with the narrowest relevant test first.
- If tests are needed, prefer targeted Gradle commands such as `./gradlew :core:test --tests ClassName` before broader suites.
- `test` and `integrationTest` use local mock servers only. `liveTest` calls real stores and runs only when their credentials are configured: call that out before running it.

## Safety
- Never commit secrets, API keys, tokens, or store credentials.
- Do not edit generated files unless the task explicitly requires regenerating them.
- Do not remove user changes you did not make.

## Documentation
- Update nearby documentation when behavior, configuration, or developer workflow changes.
- Keep instructions concise and specific to this repository.
