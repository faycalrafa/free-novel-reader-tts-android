pass
slice 1: pass — prepare.sh, :phonon:testDebugUnitTest and :phonon:assembleDebug exit 0; debug APK holds the model, 107 voices and the libraries
slice 2: pass — :phonon:testDebugUnitTest, :phonon:assembleDebug and :phonon:assembleDebugAndroidTest exit 0
slice 3: pass — :phonon:testDebugUnitTest, :phonon:assembleDebug and :phonon:assembleRelease exit 0; screens not run on a device
- Slice 4: pass — `./gradlew :app:testDebugUnitTest :app:assembleDebug` exit 0.
- Slice 5: pass — release_plan.py --self-test, workflow jobs ['build', 'phonon'], :app:testDebugUnitTest :app:assembleRelease :phonon:assembleRelease, links, caps and ICM checks exit 0; the workflow has not run in CI.
