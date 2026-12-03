# Smooth Paramount

## Branches

- `main` = new builds
- `testing` = test channel
- `release` = public channel

Updates go `main` -> `testing` -> `release`, never straight to `release`.

Run **Update repository** manually from Actions (`workflow_dispatch` on `main`). It publishes the newest testing APK and, when `release` has one, the public APK. Stable URLs: https://github.com/AgreeWithScotty/SmoothParamount-/releases/latest/download/SmoothParamount.apk and https://github.com/AgreeWithScotty/SmoothParamount-/releases/download/testing/SmoothParamount-testing.apk.
