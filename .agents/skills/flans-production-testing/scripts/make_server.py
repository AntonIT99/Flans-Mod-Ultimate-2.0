#!/usr/bin/env python3
"""Set up a dedicated server from files already on this computer, without downloading anything.

Runs the loader installer's own steps with the libraries of a launcher that has the loader installed and the
Minecraft server JAR from the Gradle cache. Creates only <root>, which must not exist yet.

Usage: make_server.py <version> <root> --libraries <launcher libraries folder> --java <java.exe> --loader <version>
Afterwards add mods, eula.txt (the user accepts the terms) and server.properties, then use run_server.py.
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import zipfile

INSTALLERS = {
    "1.20.1": "net/minecraftforge/forge/1.20.1-{0}/forge-1.20.1-{0}-installer.jar",
    "1.21.1": "net/neoforged/neoforge/{0}/neoforge-{0}-installer.jar",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("version", choices=INSTALLERS)
    parser.add_argument("root")
    parser.add_argument("--libraries", required=True)
    parser.add_argument("--java", required=True)
    parser.add_argument("--loader", required=True, help="the version players use, see versions/<version>/gradle.properties")
    args = parser.parse_args()
    root, source = args.root.replace("\\", "/").rstrip("/"), args.libraries.replace("\\", "/").rstrip("/") + "/"
    path = source + INSTALLERS[args.version].format(args.loader)
    if not os.path.isfile(path):
        sys.exit("The launcher has no such loader installed: " + path)
    cache = os.path.expanduser("~").replace("\\", "/") + "/.gradle/caches/neoformruntime/artifacts/"
    libraries = root + "/libraries"
    os.makedirs(libraries)
    installer = zipfile.ZipFile(path)
    profile, version = json.loads(installer.read("install_profile.json")), json.loads(installer.read("version.json"))
    bundled = set(installer.namelist())
    for library in profile["libraries"] + version["libraries"]:
        path = library["downloads"]["artifact"]["path"]
        os.makedirs(os.path.dirname(f"{libraries}/{path}"), exist_ok=True)
        if "maven/" + path in bundled:
            with open(f"{libraries}/{path}", "wb") as file:
                file.write(installer.read("maven/" + path))
        else:
            shutil.copy2(source + path, f"{libraries}/{path}")

    def artifact(coordinate):
        coordinate, _, extension = coordinate.partition("@")
        group, name, number, *classifier = coordinate.split(":")
        suffix = "-" + classifier[0] if classifier else ""
        return f"{libraries}/{group.replace('.', '/')}/{name}/{number}/{name}-{number}{suffix}.{extension or 'jar'}"

    minecraft = profile["serverJarPath"].replace("{LIBRARY_DIR}", libraries).replace("{MINECRAFT_VERSION}", args.version)
    os.makedirs(os.path.dirname(minecraft), exist_ok=True)
    shutil.copy2(f"{cache}minecraft_{args.version}_server.jar", minecraft)
    os.makedirs(root + "/tmp")
    values = {"INSTALLER": installer.filename, "ROOT": root, "MINECRAFT_JAR": minecraft, "SIDE": "server", "LIBRARY_DIR": libraries, "MINECRAFT_VERSION": args.version}
    for key, sides in profile["data"].items():
        value = sides["server"]
        if value[0] == "[":
            values[key] = artifact(value[1:-1])
        elif value[0] == "'":
            values[key] = value[1:-1]
        else:
            values[key] = f"{root}/tmp/{os.path.basename(value)}"
            with open(values[key], "wb") as file:
                file.write(installer.read(value.lstrip("/")))

    def expand(argument):
        if argument[0] == "[":
            return artifact(argument[1:-1])
        for key, value in values.items():
            argument = argument.replace("{" + key + "}", value)
        return argument

    for step in profile["processors"]:
        if "server" not in step.get("sides", ["server"]):
            continue
        arguments = [expand(argument) for argument in step["args"]]
        if "DOWNLOAD_MOJMAPS" in arguments:
            os.makedirs(os.path.dirname(values["MOJMAPS"]), exist_ok=True)
            # The Gradle cache holds the client mappings; the server ones are a subset of them.
            shutil.copy2(f"{cache}minecraft_{args.version}_client_mappings.txt", values["MOJMAPS"])
            continue
        jar = artifact(step["jar"])
        with zipfile.ZipFile(jar) as tool:
            manifest = tool.read("META-INF/MANIFEST.MF").decode().replace("\r\n ", "")
        main_class = manifest.split("Main-Class: ")[1].split()[0]
        classpath = ";".join([jar] + [artifact(entry) for entry in step["classpath"]])
        result = subprocess.run([args.java, "-cp", classpath, main_class, *arguments], capture_output=True, text=True, check=False)
        if result.returncode:
            sys.exit(f"{step['jar']} failed:\n{(result.stdout + result.stderr)[-1500:]}")
    with open(values["PATCHED"], "rb") as file:
        actual = hashlib.sha1(file.read()).hexdigest()
    expected = values.get("PATCHED_SHA")
    print(f"Server ready in {root}; patched JAR {actual}, installer expects {expected or 'no particular hash'}")
    if expected and expected != actual:
        sys.exit("The patched JAR differs from the one the installer expects")


if __name__ == "__main__":
    main()
