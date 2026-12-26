"""Run #1227's report qualification with ordinary JaCoCo CLI and its matching agent."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET
import zipfile


FIXTURE = Path(__file__).with_name("AuthoredCoverage.groovy").resolve()
PACKAGE = "coverage"
SCHEMA = f"{PACKAGE}/Endpoint"
BUILDER = f"{SCHEMA}$Builder"
BODY = "$klum$assignmentBody$routing"
DISPATCH = "$klum$assignmentDispatch$routing"
MARKERS = {
    line.split("// coverage: ")[1]: number
    for number, line in enumerate(FIXTURE.read_text().splitlines(), start=1)
    if "// coverage: " in line
}


def run(*args):
    subprocess.run(args, check=True)


def methods(classes, name):
    return {entry.attrib["name"] for entry in classes[name].findall("method")}


def check_report(report, direction):
    package = ET.parse(report).getroot().find(f"package[@name='{PACKAGE}']")
    classes = {entry.attrib["name"]: entry for entry in package.findall("class")}
    schema_methods = methods(classes, SCHEMA)
    builder_methods = methods(classes, BUILDER)
    assert "getLabel" in schema_methods
    assert {"choose", BODY} <= builder_methods
    assert {"selection", "setSelection", "routing", DISPATCH, "<init>"}.isdisjoint(builder_methods)
    assert {"getSelection", "getMoved", "getRoute", "<init>"}.isdisjoint(schema_methods)

    closure_classes = [name for name in classes if name.startswith(f"{BUILDER}$_choose_closure")]
    assert len(closure_classes) == 1, closure_classes
    closure_bodies = classes[closure_classes[0]].findall("method[@name='doCall']")
    assert len(closure_bodies) == 1, closure_bodies

    source = package.find(f"sourcefile[@name='{FIXTURE.name}']")
    lines = {int(line.attrib["nr"]): line.attrib for line in source.findall("line")}
    for method in ("getter", "moved", "assignment"):
        branch = lines[MARKERS[f"{method} branch"]]
        assert int(branch["mb"]) > 0 and int(branch["cb"]) > 0, (method, branch)
        for arm in ("positive", "negative"):
            line = lines[MARKERS[f"{method} {arm}"]]
            assert (int(line["ci"]) > 0) == (arm == direction), (method, arm, line)
            assert (int(line["mi"]) > 0) == (arm != direction), (method, arm, line)
    assert int(closure_bodies[0].attrib["line"]) == MARKERS["closure"]
    closure_line = lines[MARKERS["closure"]]
    assert int(closure_line["ci"]) > 0 and int(closure_line["mi"]) == 0, closure_line
    print(f"{direction}: Schema methods {sorted(schema_methods)}, Builder methods {sorted(builder_methods)}")
    print(f"{direction}: opposing authored lines and branches, one closure body, generated exclusions verified")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java")
    parser.add_argument("--compiler-classpath", required=True)
    parser.add_argument("--runtime-classpath", required=True)
    parser.add_argument("--agent-jar", required=True, type=Path, help="org.jacoco.agent artifact from Maven")
    parser.add_argument("--cli-jar", required=True, type=Path, help="org.jacoco.cli nodeps JAR, same version as agent")
    parser.add_argument("output", type=Path, help="new directory for classes, execution data and XML")
    args = parser.parse_args()
    args.output.mkdir()
    classes = args.output / "classes"
    agent = args.output / "jacocoagent.jar"
    with zipfile.ZipFile(args.agent_jar) as jar:
        agent.write_bytes(jar.read("jacocoagent.jar"))

    for artifact in dict.fromkeys(
        args.compiler_classpath.split(os.pathsep) + args.runtime_classpath.split(os.pathsep)
        + [str(args.agent_jar), str(args.cli_jar)]
    ):
        path = Path(artifact)
        print(f"{hashlib.sha256(path.read_bytes()).hexdigest()}  {path}", flush=True)

    run(args.java, "-cp", args.compiler_classpath, "org.codehaus.groovy.tools.FileSystemCompiler",
        "-d", classes, FIXTURE)
    javap = Path(args.java).with_name("javap")
    inputs = sorted(classes.rglob("*.class"))
    line_tables = subprocess.check_output([javap, "-p", "-l", *inputs], text=True)
    (args.output / "line-tables.txt").write_text(line_tables)
    assert line_tables.count(f"line {MARKERS['closure']}:") == 1
    runtime = os.pathsep.join((str(classes), args.runtime_classpath))
    for direction in ("positive", "negative"):
        data = args.output / f"{direction}.exec"
        xml = args.output / f"{direction}.xml"
        run(args.java, f"-javaagent:{agent}=destfile={data},includes=coverage.*", "-cp", runtime,
            "coverage.CoverageMain", direction)
        run(args.java, "-jar", args.cli_jar, "report", data, "--classfiles", classes,
            "--sourcefiles", FIXTURE.parent, "--xml", xml)
        check_report(xml, direction)


if __name__ == "__main__":
    main()
