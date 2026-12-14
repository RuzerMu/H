# LetterSurvival Plugin (v2.0.0 — Paper 1.21.11 Void Edition)

A Minecraft **Paper 1.21.11** plugin:
1. Every **5 minutes**, a random letter spins on screen (`Spinning...`).
2. The search countdown scales by **how difficult it is to find a block starting with that letter in Minecraft**:
   - **Easy (10s):** `B, C, D, G, O, S, T, W`
   - **Medium (20s):** `A, F, I, L, M, P, R`
   - **Hard (30s):** `E, H, J, K, N, V, Y`
   - **Extreme (40s):** `Q, U, X, Z` (`U` and `X` are excluded by default in `config.yml`)
3. When the countdown ends (`Gone!`), all non-matching blocks within a **10-block radius** are cleared all the way down to the **void** (including bedrock), while matching blocks stay intact.
4. After **10 seconds**, all removed blocks are **restored back** automatically.

## Commands
- `/lettersurvival start` (alias `/ls start`) — Start the repeating 5-minute challenge loop.
- `/lettersurvival stop` — Stop the challenge loop and immediately restore blocks.
- `/lettersurvival spin` — Trigger a single round immediately.
- `/lettersurvival reload` — Reload `config.yml`.

## Building the `.jar`
Upload to GitHub to auto-build via **Actions** (JDK 21), or run `mvn clean package` locally with Java 21+.
