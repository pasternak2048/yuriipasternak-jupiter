# Jupiter Challenges

Implemented for v0.6.0. See the [rules and limitations](../docs/challenges.md) and [catalog](../docs/challenge-catalog.md).

- Core selects feasible targets against the indexed library and evaluates persisted evidence. Daily and weekly draws each contain up to three goals. All 60 lifetime milestones run together.
- Room 7 adds finish, shuffle and interruption evidence. Backup v2 accepts v1 input. Assignments, streaks and awards stay local. User opt-in is off by default.
- Pixel 9a passed the Challenges flow in English and Ukrainian, portrait and landscape. Checks covered both entry points, active assignments, simulated listening progress, saved tab, history and disabled subscription cleanup. The initial Android placeholder regex failure was fixed before rerunning.
- Room and journal checks passed (13). Both debug editions built. Core, storage, playback and mobile unit tests passed (135). UI lint reported no issues. The engine tests exercise all 120 rotating templates and the 60 achievement IDs with synthetic inputs. They do not simulate every real-world listening sequence.
- Installed and launched Offline debug on Pixel 9a. Restored automatic rotation and the test app’s system locale.
