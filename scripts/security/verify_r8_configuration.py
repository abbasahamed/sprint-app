#!/usr/bin/env python3
"""Exercise resolved Gradle gates and synthetic backend configuration without network calls."""

import argparse
import base64
import hashlib
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "app/build"
STAGING = "https://staging.example.invalid"
PRODUCTION = "https://production.example.invalid"
PUBLIC = "sb_publishable_" + "synthetic_client_fixture"
BASE = {
    "environment": "offline", "localBackend": "false", "allowHostedDebug": "false",
    "releaseVerification": "false", "allowUnsignedRelease": "false",
    "supabaseUrl": "", "supabaseAnonKey": "",
    "approvedStagingOrigin": "", "approvedProductionOrigin": "", "releaseStoreFile": "",
    "releaseStorePassword": "", "releaseKeyAlias": "", "releaseKeyPassword": "", "releaseCertificateSha256": "",
}
ENV = {k: v for k, v in os.environ.items() if not k.startswith(("SPRINT_", "SUPABASE_", "ORG_GRADLE_PROJECT_"))
       and k not in {"JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "GRADLE_OPTS"}}


def run(command, env=ENV):
    try:
        return subprocess.run(command, cwd=ROOT, env=env, capture_output=True, timeout=420)
    except (OSError, subprocess.TimeoutExpired):
        raise RuntimeError("Verification command could not complete. Output suppressed.") from None


def probe(label, tasks, expected=None, ambient=None, **settings):
    properties = BASE | settings
    cmd = ["./gradlew", "--offline", "--no-configuration-cache", "--console=plain",
           *tasks, *(f"-Psprint.{name}={value}" for name, value in properties.items() if value is not None)]
    result = run(cmd, ENV | (ambient or {}))
    output = result.stdout + result.stderr
    if expected is None:
        assert result.returncode == 0, f"{label}: expected success, got {result.returncode}. Output suppressed."
    else:
        assert result.returncode != 0 and expected.encode() in output, f"{label}: intended refusal missing. Output suppressed."
    print(f"PASS {label}", flush=True)


def build_config(directory, variant, **fields):
    java = directory / f"generated/source/buildConfig/{variant}/com/sprint/health/BuildConfig.java"
    text = java.read_text()
    assert all(re.search(r"\b" + key + " = " + re.escape(value) + ";", text)
               for key, value in fields.items()), f"{variant}: unexpected generated settings"


def jwt(payload):
    def encode(data):
        return base64.urlsafe_b64encode(data).decode().rstrip("=")
    return ".".join((encode(b'{"alg":"HS256","typ":"JWT"}'), encode(payload), encode(bytes(32))))


def verify_signed(temp):
    # Read the fingerprint of a private, temporary verification certificate. Emit no key values.
    password = os.urandom(18).hex()
    env = ENV | {"SPRINT_R8_FIXTURE_PASSWORD": password}
    store = temp / "verification.p12"
    opts = ["-storetype", "PKCS12", "-keystore", str(store), "-storepass:env", "SPRINT_R8_FIXTURE_PASSWORD", "-alias", "verification"]
    generation = run(["keytool", "-genkeypair", *opts, "-keyalg", "RSA", "-keysize", "2048",
                      "-validity", "2", "-dname", "CN=Sprint Verification Only"], env)
    assert generation.returncode == 0, "Disposable verification-key generation failed"
    store.chmod(0o600)
    certificate = run(["keytool", "-exportcert", *opts], env)
    assert certificate.returncode == 0, "Cannot read disposable verification certificate"
    fingerprint = hashlib.sha256(certificate.stdout).hexdigest()
    signing_env = {"SPRINT_VERIFICATION_STORE_FILE": str(store), "SPRINT_VERIFICATION_STORE_PASSWORD": password,
                   "SPRINT_VERIFICATION_KEY_ALIAS": "verification", "SPRINT_VERIFICATION_KEY_PASSWORD": password,
                   "SPRINT_VERIFICATION_CERTIFICATE_SHA256": fingerprint}
    distribution_env = {k.replace("SPRINT_VERIFICATION_", "SPRINT_RELEASE_"): v for k, v in signing_env.items()}
    probe("distribution gate accepts explicit approved origin and matching certificate",
          [":app:validateReleaseOutput"], ambient=distribution_env,
          environment="production", approvedProductionOrigin=PRODUCTION, supabaseUrl=PRODUCTION, supabaseAnonKey=PUBLIC,
          releaseStoreFile=None, releaseStorePassword=None, releaseKeyAlias=None,
          releaseKeyPassword=None, releaseCertificateSha256=None)
    probe("certificate mismatch rejected", [":app:bundleRelease"], "does not match the approved SHA-256",
          ambient=signing_env | {"SPRINT_VERIFICATION_CERTIFICATE_SHA256": "0" * 64}, releaseVerification="true")
    probe("disposable signed verification APK and AAB", [":app:assembleRelease", ":app:bundleRelease"],
          ambient=signing_env, releaseVerification="true")

    location = APP / "verification/outputs"
    apk = location / "apk/release/app-release.apk"
    aab = location / "bundle/release/app-release.aab"
    assert apk.is_file() and aab.is_file(), "Signed verification outputs missing"
    signer = sdk_tool("apksigner")
    digest = run([signer, "verify", "--print-certs", str(apk)])
    assert digest.returncode == 0 and fingerprint.encode() in digest.stdout.lower(), "APK certificate mismatch"
    jar = run(["jarsigner", "-verify", str(aab)])
    assert jar.returncode == 0 and b"jar verified." in jar.stdout.lower(), "AAB signature verification failed"
    certificate = run(["keytool", "-printcert", "-jarfile", str(aab)])
    digest = re.search(rb"SHA256:\s*([A-F0-9:]+)", certificate.stdout)
    assert certificate.returncode == 0 and digest and digest[1].replace(b":", b"").lower() == fingerprint.encode(), "AAB certificate mismatch"
    assert_package(apk)
    assert b"com.sprint.health.verification" in bundle_manifest(aab)
    print("PASS disposable certificate and isolated package verified on both artifacts", flush=True)


def sdk_root():
    local = ROOT / "local.properties"
    if local.is_file():
        for line in local.read_text().splitlines():
            if line.startswith("sdk.dir="):
                return Path(line.partition("=")[2].strip())
    configured = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    return Path(configured) if configured else Path.home() / "Library/Android/sdk"


def sdk_tool(name):
    tools = sorted((sdk_root() / "build-tools").glob(f"*/{name}"), reverse=True)
    tool = next((path for path in tools if path.is_file()), None)
    if tool is None:
        raise RuntimeError(f"Android build-tools does not provide {name}")
    return tool


def assert_package(apk):
    package = run([sdk_tool("aapt2"), "dump", "packagename", str(apk)])
    assert package.returncode == 0 and package.stdout.strip() == b"com.sprint.health.verification", "Verification APK identity missing"


def bundle_manifest(aab):
    with zipfile.ZipFile(aab) as bundle:
        return bundle.read("base/manifest/AndroidManifest.xml")


def main():
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("--artifacts", action="store_true", help="Build and check unsigned and disposable-signed verification outputs")
    options = args.parse_args()
    os.umask(0o077)
    with tempfile.TemporaryDirectory(prefix="sprint-r8-verification-") as directory:
        temp = Path(directory)
        for task in (":app:assembleRelease", ":app:aRel", ":app:assemble", "assemble", ":app:bundleRelease",
                     ":app:packageRelease", ":app:packageReleaseBundle", ":app:signReleaseBundle", ":app:makeApkFromBundleForRelease"):
            probe(f"resolved {task} requires production", [task], "requires explicit production backend configuration")
        production = {"environment": "production", "approvedProductionOrigin": PRODUCTION, "supabaseUrl": PRODUCTION, "supabaseAnonKey": PUBLIC}
        staging = {"environment": "staging", "approvedStagingOrigin": STAGING, "allowHostedDebug": "true", "supabaseUrl": STAGING, "supabaseAnonKey": PUBLIC}
        probe("hosted mode requires explicit approval", [":app:generateDebugBuildConfig"], "origin does not match",
              **(staging | {"approvedStagingOrigin": ""}))
        probe("approval must be an HTTPS origin", [":app:generateDebugBuildConfig"], "origin does not match",
              **(staging | {"approvedStagingOrigin": STAGING + "/", "supabaseUrl": STAGING + "/"}))
        probe("approved environments cannot share an origin", [":app:generateDebugBuildConfig"], "distinct approved backend origins",
              **staging, approvedProductionOrigin=STAGING)
        for task in (":app:bundleRelease", ":app:aRel", ":app:assemble"):
            probe(f"distribution signing required for {task}", [task], "requires explicit signing credentials", **production)
        probe("production without backend is rejected", [":app:packageRelease"], "origin does not match",
              **(production | {"supabaseUrl": "", "supabaseAnonKey": ""}))
        probe("mixed tasks reject production debug opt-in", [":app:lintRelease", ":app:generateDebugBuildConfig"],
              "mode and debug opt-in flags conflict", **production, allowHostedDebug="true")
        probe("mixed production only configures release", [":app:generateDebugBuildConfig", ":app:generateReleaseBuildConfig"], **production)
        build_config(APP, "release", SPRINT_ENVIRONMENT='"production"', SPRINT_PROD_URL=f'"{PRODUCTION}"')
        build_config(APP, "debug", SPRINT_ENVIRONMENT='"offline"', SPRINT_PROD_URL='""', SPRINT_PROD_ANON_KEY='""')
        probe("staging cannot package normal release", [":app:assembleRelease"], "requires explicit production backend configuration", **staging)
        probe("mixed staging only configures debug", [":app:generateDebugBuildConfig", ":app:generateReleaseBuildConfig"], **staging)
        build_config(APP, "debug", SPRINT_ENVIRONMENT='"staging"', SPRINT_PROD_URL=f'"{STAGING}"')
        build_config(APP, "release", SPRINT_ENVIRONMENT='"unconfigured"', SPRINT_PROD_URL='""', SPRINT_PROD_ANON_KEY='""')
        probe("wrong staging origin", [":app:generateDebugBuildConfig"], "origin does not match",
              **(staging | {"supabaseUrl": PRODUCTION}))
        probe("local and staging conflict", [":app:generateDebugBuildConfig"], "mode and debug opt-in flags conflict",
              **staging, localBackend="true")
        probe("unknown mode rejected", [":app:help"], "Unknown Sprint backend environment", environment="unexpected")
        config = temp / "local.backend.properties"
        anon = jwt(b'{ "role" : "anon" }')
        config.write_text(f"anonKey={anon}\n")
        probe("explicit local mode", [":app:generateDebugBuildConfig"], environment="local", localBackend="true", localBackendConfig=str(config))
        build_config(APP, "debug", SPRINT_ENVIRONMENT='"local"', SPRINT_LOCAL_BACKEND="true", SPRINT_PROD_URL='""')
        for label, key in (("privileged role", jwt(b'{"role":"service_role"}')),
                           ("duplicate role", jwt(b'{"role":"anon","role":"anon"}')),
                           ("nested role", jwt(b'{"nested":{"role":"anon"}}')),
                           ("unsupported prefix", "sbp_" + "synthetic_client_fixture"),
                           ("partial key", "")):
            probe(label, [":app:generateDebugBuildConfig"], "requires a Supabase publishable key or anonymous JWT",
                  **(staging | {"supabaseAnonKey": key}))
        probe("valid anonymous JWT", [":app:generateDebugBuildConfig"], **(staging | {"supabaseAnonKey": anon}))
        probe("explicit empty properties override ambient hosted settings", [":app:generateDebugBuildConfig"],
              ambient={"SPRINT_SUPABASE_URL": STAGING, "SPRINT_SUPABASE_ANON_KEY": PUBLIC})
        build_config(APP, "debug", SPRINT_ENVIRONMENT='"offline"', SPRINT_LOCAL_ANON_KEY='""',
                     SPRINT_PROD_URL='""', SPRINT_PROD_ANON_KEY='""')
        probe("contradictory verification signing modes", [":app:assembleRelease"],
              "Choose either signed or unsigned release verification", releaseVerification="true", allowUnsignedRelease="true")
        if options.artifacts:
            def normal_release_outputs():
                return {p.relative_to(APP): hashlib.sha256(p.read_bytes()).digest()
                        for path in ("outputs/apk/release", "outputs/bundle/release")
                        for p in (APP / path).glob("*") if p.is_file()}

            before = normal_release_outputs()
            probe("unsigned verification APK and AAB", [":app:assembleRelease", ":app:bundleRelease"], allowUnsignedRelease="true")
            location = APP / "verification/outputs"
            apk = location / "apk/release/app-release-unsigned.apk"
            aab = location / "bundle/release/app-release.aab"
            assert_package(apk)
            unsigned = run([sdk_tool("apksigner"), "verify", str(apk)])
            assert unsigned.returncode != 0 and b"DOES NOT VERIFY" in unsigned.stderr, "Expected unsigned APK"
            with zipfile.ZipFile(aab) as bundle:
                assert not any(re.fullmatch(r"META-INF/[^/]+\.(RSA|SF|DSA|EC)", name) for name in bundle.namelist()), "Expected unsigned AAB"
            assert b"com.sprint.health.verification" in bundle_manifest(aab)
            build_config(APP / "verification", "release", SPRINT_ENVIRONMENT='"unconfigured"', SPRINT_PROD_URL='""')
            verify_signed(temp)
            assert normal_release_outputs() == before, "Verification changed distribution output files"
            print("PASS normal release output path untouched", flush=True)


if __name__ == "__main__":
    main()
