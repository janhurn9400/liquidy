# Plugin signing keys

`TEST-ONLY-ed25519.pk8.b64` is a **TEST-ONLY** Ed25519 private key (PKCS#8, base64). It is public in this repository,
so a signature made with it proves nothing. It exists only so `./gradlew :plugin-test:pluginZip` works out of the box
for the phase-1 spike (docs/PLUGINS.md).

Its public key (raw, hex) is `11b11ecbad4468f576044fd0442c296d18ef1100dff0b4383d7c70488425b4ef`; debug builds of the
app accept it (`PluginKeys.TEST`), release builds must not.

The real release key will live only in the CI secrets (phase 4); its public key gets baked into the app.
Override the key for a build with `-PpluginSigningKey=<path to a base64 PKCS#8 file>`.
