# Smooth Paramount 0.12.1 — watched state

Install `SmoothParamount-0.12.1-watched.apk`. Native Android TV, original application ID/key, versionCode 21.

Restores cached viewing under the saved active profile before network access, retains session cookies through transient connection failures, and retries recovery and pending completions. Retains watched evidence independently of current resume position; resolves actual video runtimes for ID-only account history; accepts account progress at that full runtime as completion; removes completed current episodes from In Progress; clears refresh throttles on explicit history refresh. Episode details offer Mark watched, saving locally before queued account sync. No guessed earlier episodes, near-end percentage or fabricated runtime.

See [ACCOUNT_VIEWING.md](../../../docs/ACCOUNT_VIEWING.md) and [COMPLETION_SYNC.md](../../../docs/COMPLETION_SYNC.md). Source/checksums included. Main/testing only.
