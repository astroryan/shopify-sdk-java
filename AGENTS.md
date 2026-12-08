# AGENTS.md

This file defines working conventions for the entire repository.

## Purpose
- Maintain a Java Shopify connector with small, targeted changes.
- Prefer fixes at the root cause over local workarounds.
- Keep behavior, naming, and package structure consistent with adjacent code.

## Repository Conventions
- Treat this as a JVM project first: preserve existing build tooling and dependency management.
- Prefer `./mvnw` when the Maven wrapper exists; otherwise use `mvn`.
- Keep production code under `src/main/java` and tests under `src/test/java` unless the repo already uses a different layout.
- Do not commit build outputs, local IDE files, or generated artifacts.

## Editing Rules
- Make the smallest change that fully solves the task.
- Do not rename public APIs, packages, or modules unless the task explicitly requires it.
- Follow the existing code style in the touched files instead of reformatting unrelated sections.
- Avoid adding new dependencies unless they are clearly necessary.
- Add brief comments only when the logic is genuinely non-obvious.

## Testing
- Validate with the narrowest relevant test first.
- If tests are needed, prefer targeted Maven commands such as `./mvnw test -Dtest=ClassName` before broader suites.
- If the project has integration tests that require external services, call that out before running them.

## Safety
- Never commit secrets, API keys, tokens, or store credentials.
- Do not edit generated files unless the task explicitly requires regenerating them.
- Do not remove user changes you did not make.

## Documentation
- Update nearby documentation when behavior, configuration, or developer workflow changes.
- Keep instructions concise and specific to this repository.
