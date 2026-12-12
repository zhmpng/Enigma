"""Build and test with JDK 17+. Optional portable runtime packaging."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent
BUILD = ROOT / "build"


def tool(name):
    if os.environ.get("JAVA_HOME"):
        return Path(os.environ["JAVA_HOME"]) / "bin" / (name + ".exe" if os.name == "nt" else name)
    return name


def compile_java(source, destination, *extra):
    destination.mkdir(parents=True, exist_ok=True)
    subprocess.run([tool("javac"), "--release", "17", "-encoding", "UTF-8", *extra,
                    "-d", destination, *sorted(source.glob("*.java"))], check=True)


def windows_bundle(runtime, jar):
    archive = BUILD / "Enigma-Windows-x64.zip"
    # Preserve the vendor's complete runtime, including native DLLs and licenses.
    with ZipFile(runtime) as vendor:
        launchers = [n for n in vendor.namelist() if n.endswith("/bin/javaw.exe")]
        if len(launchers) != 1:
            raise ValueError("Expected one Temurin Windows JRE in the supplied zip")
        prefix = launchers[0].removesuffix("bin/javaw.exe")
        release = vendor.read(prefix + "release").decode()
        if 'OS_ARCH="x86_64"' not in release or 'OS_NAME="Windows"' not in release:
            raise ValueError("Expected a Windows x64 runtime")
        with ZipFile(archive, "w", ZIP_DEFLATED) as out:
            for info in vendor.infolist():
                if info.filename.startswith(prefix) and not info.is_dir():
                    dest = "Enigma/runtime/" + info.filename[len(prefix):]
                    with vendor.open(info) as src, out.open(dest, "w") as dst:
                        shutil.copyfileobj(src, dst)
            out.write(jar, "Enigma/Enigma.jar")
            out.write(ROOT / "assets" / "enigma.ico", "Enigma/Enigma.ico")
            out.writestr("Enigma/Enigma.cmd", '@echo off\r\nstart "" "%~dp0runtime\\bin\\javaw.exe" -jar "%~dp0Enigma.jar"\r\n')
    print(archive)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--windows-runtime", type=Path, help="Temurin Windows x64 JRE zip")
    parser.add_argument("--mac", action="store_true", help="Build a macOS application on this Mac")
    parser.add_argument("--mac-runtime", type=Path, help="JRE Contents/Home for the macOS app")
    args = parser.parse_args()
    if args.mac_runtime and not args.mac:
        parser.error("--mac-runtime requires --mac")
    if args.mac and sys.platform != "darwin":
        parser.error("Build the macOS application on macOS")
    BUILD.mkdir(exist_ok=True)
    jar = BUILD / "Enigma.jar"
    with TemporaryDirectory(dir=BUILD) as tmp:
        stage = Path(tmp)
        classes, tests = stage / "classes", stage / "tests"
        compile_java(ROOT / "src", classes)
        compile_java(ROOT / "test", tests, "-cp", classes)
        subprocess.run([tool("java"), "-cp", os.pathsep.join(map(str, (classes, tests))),
                        "MachineTest"], check=True)
        subprocess.run([tool("java"), "-Djava.awt.headless=true", "-cp",
                        os.pathsep.join(map(str, (classes, tests))), "InstrumentTest"], check=True)
        jars = stage / "jars"
        jars.mkdir()
        subprocess.run([tool("jar"), "--create", "--file", jars / jar.name,
                        "--main-class", "Enigma", "-C", classes, ".",
                        "-C", ROOT / "assets", "enigma.png"], check=True)
        shutil.copy2(jars / jar.name, jar)
        print(jar)
        if args.mac:
            runtime = ["--runtime-image", args.mac_runtime.resolve()] if args.mac_runtime else []
            subprocess.run([tool("jpackage"), "--type", "app-image", "--input", jars,
                            "--dest", stage, "--name", "Энигма", "--main-jar", jar.name,
                            "--mac-package-identifier", "local.enigma.simulator",
                            "--icon", ROOT / "assets" / "enigma.icns", *runtime], check=True)
            archive = BUILD / "Enigma-macOS.zip"
            subprocess.run(["ditto", "-c", "-k", "--keepParent", stage / "Энигма.app", archive], check=True)
            print(archive)
        if args.windows_runtime:
            windows_bundle(args.windows_runtime, jar)


if __name__ == "__main__":
    main()
