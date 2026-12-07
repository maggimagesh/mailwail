# Signing MailWail so updates install over the old app

Android only installs an update over an app signed with the same key. Without a fixed key, each build gets a new throwaway key and phones need an uninstall first.

Make the key once, on your own computer (needs Java's `keytool`):

```
keytool -genkeypair -keystore mailwail-release.jks -storetype PKCS12 -alias mailwail -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=MailWail"
base64 -w0 mailwail-release.jks > mailwail-release.b64
```

Then on GitHub: Settings → Secrets and variables → Actions → New repository secret, twice:

- `MAILWAIL_KEYSTORE_B64`: the text inside `mailwail-release.b64`
- `MAILWAIL_KEYSTORE_PASSWORD`: the password you typed for keytool

Keep `mailwail-release.jks` and its password somewhere safe and never commit them. If the key is lost, the next build needs one more uninstall.
