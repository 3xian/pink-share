# Contributing to PinkShare

Thanks for taking the time to help out.

## Opening an Issue

Please include these three things — it saves a round of back-and-forth:

- Phone model and OS version
- Steps to reproduce (what you did → what you expected → what actually happened)
- Your network setup while sharing (Wi-Fi / hotspot / whether AP isolation is enabled on the router)

## Submitting a PR

1. Fork the repo and branch off `main`. Keep changes small and self-contained.
2. Before submitting, run these locally:

   ```bash
   ./gradlew test            # Server unit tests
   ./gradlew :app:lintDebug  # Android Lint
   ./gradlew :app:assembleDebug
   ```

3. Explain the motivation and how you tested it in the PR description; include screenshots if you changed the UI.

## Code Conventions

- Official Kotlin style, 4-space indentation.
- Only comment on counterintuitive or non-obvious logic; let naming and structure explain the rest.
- Don't add Android dependencies to `server/` — it needs to stay unit-testable on the JVM.
- Don't add external resources to the web UI (`assets/web/`) — it has to work on an offline LAN.