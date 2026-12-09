# Build Report — APK Builder V1

## Local verification (this machine, fresh project — nothing copied from earlier projects)

| Check | Result |
|---|---|
| aapt2 compile of `:app` resources | ✅ OK |
| aapt2 link of `:app` manifest + resources (R generated from this project's own resources) | ✅ OK |
| aapt2 link of `:shell` manifest | ✅ OK |
| Standalone Kotlin compile-check of `:shell` (android.jar + kotlin-stdlib) | ✅ 0 errors (deprecation warnings only) |
| Standalone Kotlin compile-check of `:app` (android.jar + stdlib + androidx-core classes.jar + real apksig 8.5.2 jar) | ✅ 0 errors, all classes produced |
| ZipRewriter JVM harness: resources.arsc written STORED, data offset 4-byte aligned | ✅ dataStart=828, aligned4=true |
| apksig JVM harness: sign rewritten template with bundled builder_key.p12 | ✅ signed APK produced |
| Official `apksigner verify` on the harness-signed APK | ✅ "Verifies" — v2 ✅, v3 ✅ |
| `zipalign -c 4` on the harness-signed APK | ✅ Verification successful |

The harness used the aapt2-linked shell APK as a stand-in template; in CI the
real template is the Gradle-built `:shell` debug APK, copied to
`app/src/main/assets/template.apk` by the workflow before `:app` is built.

## Not yet done

- GitHub repo creation + push + Actions run: no GitHub credential is present
  in this environment (see the handoff report). The local git repo is
  committed and ready to push as-is.
- On-device install test of the builder and of a generated app (needs the
  GitHub-built APK, then a phone).
