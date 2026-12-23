"""Exercise the Gradle Modrinth release tasks against a local HTTP server, never Modrinth.

The fixture mirrors the repository: a root project with the shared settings and one version project. Example:
python scripts/testModrinthPublishing.py --java-home /path/to/jdk-21 --minecraft 1.20.1
"""

import argparse
import json
import os
import subprocess
import tempfile
import threading
from email import policy
from email.parser import BytesParser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", required=True)
    parser.add_argument("--minecraft", required=True, choices=("1.20.1", "1.21.1"))
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    minecraft = args.minecraft
    loader = {"1.20.1": "forge", "1.21.1": "neoforge"}[minecraft]
    requests = []
    reply = {"status": 200, "body": {"id": "AbCdEfGh"}}

    class Handler(BaseHTTPRequestHandler):
        def do_POST(self):
            body = self.rfile.read(int(self.headers["Content-Length"]))
            message = BytesParser(policy=policy.default).parsebytes(
                ("Content-Type: " + self.headers["Content-Type"] + "\r\nMIME-Version: 1.0\r\n\r\n").encode() + body)
            parts = {part.get_param("name", header="Content-Disposition"): part
                     for part in message.iter_parts()}
            requests.append({"path": self.path, "token": self.headers.get("Authorization"),
                             "agent": self.headers.get("User-Agent"),
                             "data": json.loads(parts["data"].get_payload(decode=True)),
                             "file": parts["file"].get_payload(decode=True),
                             "filename": parts["file"].get_filename()})
            self.send_response(reply["status"])
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(reply["body"] if isinstance(reply["body"], bytes) else json.dumps(reply["body"]).encode())

        def log_message(self, *unused):
            pass

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    wrapper = root / ("gradlew.bat" if os.name == "nt" else "gradlew")
    token = "local-test-token-never-a-real-credential"
    try:
        with tempfile.TemporaryDirectory(prefix="fmu-modrinth-test-") as directory:
            fixture = Path(directory)
            (fixture / "settings.gradle").write_text(
                f"rootProject.name = 'release-fixture'\ninclude 'version'\nproject(':version').projectDir = file('versions/{minecraft}')\n")
            version = fixture / "versions" / minecraft
            version.mkdir(parents=True)
            (fixture / "changelogs/fixturemod").mkdir(parents=True)
            (fixture / "changelogs/fixturemod/2.0.md").write_text("Release notes: Grüße 🚀\n", encoding="utf-8", newline="\n")
            (fixture / "pack-notes.md").write_text("Pack-specific release notes\n", encoding="utf-8", newline="\n")
            script = (root / "gradle/modrinth.gradle").as_posix().replace("'", "\\'")
            build = """
plugins { id 'java' }
version = '2.0'
ext.modrinthModLoader = 'LOADER'
ext.fmuModuleModrinthPublishing = [:]
if (providers.gradleProperty('fixtureModuleDefaults').orElse('false').get() == 'true') {
    fmuModuleModrinthPublishing.privatePackJar = [
        projectUrl: 'https://modrinth.com/mod/module-default',
        projectId: 'modDEF66', changelog: 'pack-notes.md', releaseType: 'beta',
        gameVersions: ['MC', '1.99.9'], requiredDependencies: ['depEEEE5'],
        optionalDependencies: ['optFFFF6']
    ]
}
ext.fmuModuleJars = [tasks.register('officialPacksJar', Jar) {
    archiveBaseName = "[MC] Classic Packs"
    archiveVersion = '1.7'
}, tasks.register('privatePackJar', Jar) { archiveBaseName = 'Private Pack' }]
tasks.named('jar', Jar) {
    archiveBaseName = "[MC] Flan's Mod Ultimate"
    ext.modrinthDisplayName = 'Fixture Mod 2.0'
}
tasks.register('packsManagerJar', Jar) { archiveBaseName = 'Packs Manager' }
REOBF
apply from: 'SCRIPT'
tasks.matching { it.name.startsWith('publishModrinth') && it.name != 'publishModrinth' }.configureEach {
    apiBaseUrl.set('http://127.0.0.1:PORT')
}
"""
            reobf = """
// Mirrors ModDevGradle: the dev jar lands in build/devlibs, its reobfuscated copy in build/libs.
['jar', 'officialPacksJar', 'privatePackJar'].each { name ->
    def devJar = tasks.named(name, Jar)
    devJar.configure { destinationDirectory = layout.buildDirectory.dir('devlibs') }
    def reobf = tasks.register("reobf${name.capitalize()}", Jar) {
        archiveFileName = devJar.flatMap { it.archiveFileName }
        destinationDirectory = layout.buildDirectory.dir('libs')
        from(devJar)
        doLast { Jar task -> task.archiveFile.get().asFile.append('REOBF') }
    }
    devJar.configure { finalizedBy(reobf) }
}
""" if loader == "forge" else ""
            for key, value in {"LOADER": loader, "MC": minecraft, "REOBF": reobf,
                               "SCRIPT": script, "PORT": str(server.server_port)}.items():
                build = build.replace(key, value)
            (version / "build.gradle").write_text(build, encoding="utf-8")
            (fixture / "gradle.properties").write_text(
                "mod_id=fixturemod\nmod_version=2.0\norg.gradle.configuration-cache=true\norg.gradle.daemon.idletimeout=60000\n", encoding="utf-8")
            (version / "gradle.properties").write_text(f"minecraft_version={minecraft}\n", encoding="utf-8")
            mod = ["-PmodrinthModProjectUrl=https://modrinth.com/mod/test-main", "-PmodrinthModProjectId=mainAAA1"]
            pack = ["-PmodrinthOfficialPacksProjectUrl=https://modrinth.com/mod/test-pack",
                    "-PmodrinthOfficialPacksProjectId=packBBB2"]

            def run(*arguments, authenticated=False, succeeds=True):
                env = os.environ.copy()
                env["JAVA_HOME"] = args.java_home
                env.pop("MODRINTH_API_TOKEN", None)
                env.pop("MODRINTH_TOKEN", None)
                if authenticated:
                    env["MODRINTH_API_TOKEN"] = token
                command = [str(wrapper), "-p", str(fixture), "--console=plain", "--daemon", *arguments]
                result = subprocess.run(command, cwd=root, env=env, capture_output=True, text=True,
                                        encoding="utf-8", errors="replace", timeout=180)
                output = result.stdout + result.stderr
                assert (result.returncode == 0) == succeeds, output
                assert token not in output, "Credential appeared in Gradle output"
                return output

            output = run("publishModrinth", "publishModrinthPrivatePack")
            assert "publishModrinthPrivatePack SKIPPED" in output and not requests, output
            assert not (version / "build/libs").exists(), "Disabled release built artifacts"
            output = run("publishModrinthMod", *mod, succeeds=False)
            assert "MODRINTH_API_TOKEN" in output and not requests, output
            assert not (version / "build/libs").exists(), "Missing credentials built a jar before validation"
            output = run("publishModrinthMod", *mod, "-PmodrinthDryRun=true", "-Pminecraft_version=26.2", succeeds=False)
            assert "supports only" in output and not requests, output
            output = run("validateModrinthMod", mod[0], "-PmodrinthDryRun=true", succeeds=False)
            assert "eight-character project ID" in output and not requests, output
            output = run("validateModrinthMod", *mod, "-PmodrinthDryRun=true", "-PmodrinthModProjectUrl=https://example.com/test", succeeds=False)
            assert "Use a Modrinth project URL" in output and not requests, output
            output = run("publishModrinth", *mod, *pack, "-PmodrinthDryRun=true", "-PmodrinthOfficialPacksReleaseType=invalid", succeeds=False)
            assert "release, beta, or alpha" in output and not requests, output
            output = run("validateModrinthMod", *mod, "-PmodrinthDryRun=true", "-PmodrinthModGameVersions=1.19.2", succeeds=False)
            assert "must include this project's Minecraft version" in output and not requests, output
            output = run("validateModrinthMod", *mod, "-PmodrinthDryRun=true", f"-PmodrinthModGameVersions={minecraft},release", succeeds=False)
            assert "comma-separated Minecraft versions" in output and not requests, output
            output = run("validateModrinthMod", *mod, "-PmodrinthDryRun=true", "-PmodrinthModOptionalDependencies=jei", succeeds=False)
            assert "Optional dependencies must be comma-separated" in output and not requests, output
            output = run("validateModrinthMod", *mod, "-PmodrinthDryRun=true", "-PmodrinthModOptionalDependencies=mainAAA1", succeeds=False)
            assert "cannot depend on its own project" in output and not requests, output
            output = run("publishModrinthOfficialPacks", *mod, *pack, "-PmodrinthDryRun=true")
            assert f'"{loader}"' in output, output
            assert not requests and not (version / "build/libs/Private Pack-2.0.jar").exists()
            output = run("publishModrinthOfficialPacks", *mod, *pack, "-PmodrinthDryRun=true")
            assert "Reusing configuration cache" in output and not requests, output
            run("publishModrinthOfficialPacks", *mod, *pack, "-PmodrinthOfficialPacksChangelog=pack-notes.md",
                "-PmodrinthOfficialPacksReleaseType=beta", "-PmodrinthOfficialPacksRequiredDependencies=depEEEE5,mainAAA1",
                "-PmodrinthOfficialPacksOptionalDependencies=optFFFF6,depEEEE5", authenticated=True)
            assert len(requests) == 1, requests
            uploaded = requests[-1]
            assert uploaded["path"] == "/v2/version", uploaded
            assert uploaded["token"] == token
            assert "Flans-Mod-Ultimate" in uploaded["agent"], uploaded
            assert uploaded["filename"] == f"[{minecraft}] Classic Packs-1.7.jar", uploaded
            assert uploaded["file"].startswith(b"PK")
            assert uploaded["file"].endswith(b"REOBF") == (loader == "forge")
            assert uploaded["data"] == {
                "name": f"[{minecraft}] Classic Packs-1.7", "version_number": f"{minecraft}-1.7",
                "changelog": "Pack-specific release notes\n",
                "dependencies": [{"project_id": "mainAAA1", "dependency_type": "required"},
                                 {"project_id": "depEEEE5", "dependency_type": "required"},
                                 {"project_id": "optFFFF6", "dependency_type": "optional"}],
                "game_versions": [minecraft], "version_type": "beta", "loaders": [loader],
                "featured": False, "status": "listed", "project_id": "packBBB2",
                "file_parts": ["file"], "primary_file": "file"}, uploaded
            run("publishModrinth", *mod, *pack, "-PmodrinthFeatured=true", authenticated=True)
            assert [request["path"] for request in requests[-2:]] == ["/v2/version", "/v2/version"]
            assert [request["data"]["project_id"] for request in requests[-2:]] == ["mainAAA1", "packBBB2"]
            assert requests[-2]["data"]["changelog"] == "Release notes: Grüße 🚀\n"
            assert requests[-2]["data"]["name"] == "Fixture Mod 2.0", requests[-2]
            assert requests[-2]["data"]["version_number"] == f"{minecraft}-2.0"
            assert requests[-2]["data"]["dependencies"] == [] and requests[-2]["data"]["featured"] is True
            before = len(requests)
            run("publishModrinthPrivatePack", *mod, "-PmodrinthPrivatePackProjectUrl=https://modrinth.com/mod/private-pack/",
                "-PmodrinthPrivatePackProjectId=privCCC3", authenticated=True)
            assert len(requests) == before + 1 and requests[-1]["data"]["project_id"] == "privCCC3"
            assert requests[-1]["data"]["dependencies"] == [{"project_id": "mainAAA1", "dependency_type": "required"}]
            run("publishModrinthPacksManager", *mod, "-PmodrinthPacksManagerProjectUrl=https://modrinth.com/mod/packs-manager",
                "-PmodrinthPacksManagerProjectId=mngrDDD4", authenticated=True)
            assert requests[-1]["data"]["project_id"] == "mngrDDD4" and not requests[-1]["file"].endswith(b"REOBF")
            defaults = ["publishModrinthPrivatePack", *mod, "-PfixtureModuleDefaults=true"]
            output = run(*defaults, "-PmodrinthDryRun=true")
            assert '"version_type": "beta"' in output and '"depEEEE5"' in output and 'ID modDEF66' in output, output
            assert '"optFFFF6"' in output and '"optional"' in output, output
            assert '"1.99.9"' in output, output
            output = run(*defaults, "-PmodrinthDryRun=true")
            assert "Reusing configuration cache" in output, output
            before = len(requests)
            output = run(*defaults, "-PmodrinthPrivatePackProjectUrl=")
            assert "publishModrinthPrivatePack SKIPPED" in output and len(requests) == before, output
            run(*defaults, authenticated=True)
            assert requests[-1]["data"]["project_id"] == "modDEF66"
            assert requests[-1]["data"]["changelog"] == "Pack-specific release notes\n"
            assert requests[-1]["data"]["game_versions"] == [minecraft, "1.99.9"], requests[-1]
            assert requests[-1]["data"]["dependencies"][-1] == {"project_id": "optFFFF6", "dependency_type": "optional"}
            run(*defaults, "-PmodrinthPrivatePackProjectId=ovrGHI77", "-PmodrinthPrivatePackReleaseType=alpha", authenticated=True)
            assert requests[-1]["data"]["project_id"] == "ovrGHI77" and requests[-1]["data"]["version_type"] == "alpha"
            reply.update(status=403, body={"error": token})
            before = len(requests)
            output = run("publishModrinthMod", *mod, authenticated=True, succeeds=False)
            assert "HTTP 403" in output and len(requests) == before + 1, output
            reply.update(status=200, body={"message": "no version ID"})
            output = run("publishModrinthMod", *mod, authenticated=True, succeeds=False)
            assert "did not return a version ID" in output, output
            reply.update(body=token.encode())
            output = run("publishModrinthMod", *mod, authenticated=True, succeeds=False)
            assert "invalid upload response" in output, output
            print(f"Modrinth publishing checks passed on {minecraft}/{loader}; all requests stayed on localhost.")
    finally:
        server.shutdown()
        server.server_close()


if __name__ == "__main__":
    main()
