#!/usr/bin/env bash
set -uo pipefail

cd "$(dirname "$0")" || exit 1

java_sources="src/main/java"
resources="src/main/resources"
plugin_descriptor="$resources/plugin.yml"
errors=0
java_release="$(sed -n 's:.*JavaLanguageVersion.of(\([0-9]*\)).*:\1:p' build.gradle.kts | head -n1)"
warnings=0

error() {
    echo "error: $*"
    errors=$((errors + 1))
}

warning() {
    echo "warning: $*"
    warnings=$((warnings + 1))
}

build_log="$(mktemp)"
trap 'rm -f "$build_log"' EXIT

echo "==> Building"
if ! ./gradlew --no-daemon -q clean build >"$build_log" 2>&1; then
    error "gradle build failed: $(grep -m1 -E 'error:|FAILURE|What went wrong' "$build_log" || echo 'see gradle output')"
fi
while IFS= read -r line; do
    warning "javac: $line"
done < <(grep -E '\.java:[0-9]+: warning:' "$build_log")

echo "==> Running IntelliJ inspections"
idea_inspect="${IDEA_INSPECT:-$(command -v idea-inspect || true)}"
for candidate in /usr/share/idea/bin/inspect.sh /opt/intellij-idea*/bin/inspect.sh "$HOME"/.local/share/JetBrains/Toolbox/apps/*/bin/inspect.sh; do
    [[ -z "$idea_inspect" && -x "$candidate" ]] && idea_inspect="$candidate"
done
if [[ -z "$idea_inspect" ]]; then
    warning "IntelliJ inspect.sh not found, set IDEA_INSPECT to run code inspections"
else
    inspect_dir="$(mktemp -d)"
    trap 'rm -f "$build_log"; rm -rf "$inspect_dir"' EXIT
    project="$inspect_dir/project"
    mkdir -p "$project/.idea" "$inspect_dir/out" "$inspect_dir/ide/config/options" "$inspect_dir/ide/plugins"
    cp -r src "$project/src"
    jdk_table="$(ls "$HOME"/.config/JetBrains/*/options/jdk.table.xml 2>/dev/null | sort -V | tail -n1)"
    [[ -n "$jdk_table" ]] && cp "$jdk_table" "$inspect_dir/ide/config/options/jdk.table.xml"
    jdk_name="$(sed -n 's:.*<name value="\([^"]*\)".*:\1:p' "$inspect_dir/ide/config/options/jdk.table.xml" 2>/dev/null | grep -m1 -E "^${java_release}( |$)" || true)"
    cat >"$inspect_dir/classpath.gradle" <<GRADLE
allprojects {
    tasks.register("writeInspectionClasspath") {
        def output = new File("$inspect_dir/classpath.txt")
        def classpath = project.configurations.compileClasspath
        doLast { output.text = classpath.asPath }
    }
}
GRADLE
    if ! ./gradlew --no-daemon -q -I "$inspect_dir/classpath.gradle" writeInspectionClasspath >/dev/null 2>&1; then
        error "could not resolve the classpath for inspections"
    fi
    {
        echo '<?xml version="1.0" encoding="UTF-8"?><module type="JAVA_MODULE" version="4"><component name="NewModuleRootManager" inherit-compiler-output="true"><exclude-output/><content url="file://$MODULE_DIR$"><sourceFolder url="file://$MODULE_DIR$/src/main/java" isTestSource="false"/></content><orderEntry type="inheritedJdk"/><orderEntry type="sourceFolder" forTests="false"/>'
        tr ':' '\n' <"$inspect_dir/classpath.txt" | while IFS= read -r jar; do
            [[ -n "$jar" ]] && echo "<orderEntry type=\"module-library\"><library><CLASSES><root url=\"jar://$jar!/\"/></CLASSES><JAVADOC/><SOURCES/></library></orderEntry>"
        done
        echo '</component></module>'
    } >"$project/project.iml"
    main_class="$(sed -n 's/^main: *//p' "$plugin_descriptor")"
    cat >"$project/.idea/modules.xml" <<XML
<?xml version="1.0" encoding="UTF-8"?><project version="4"><component name="ProjectModuleManager"><modules><module fileurl="file://\$PROJECT_DIR\$/project.iml" filepath="\$PROJECT_DIR\$/project.iml"/></modules></component></project>
XML
    cat >"$project/.idea/misc.xml" <<XML
<?xml version="1.0" encoding="UTF-8"?><project version="4">
<component name="ProjectRootManager" version="2" languageLevel="JDK_${java_release}" project-jdk-name="${jdk_name:-$java_release}" project-jdk-type="JavaSDK"/>
<component name="EntryPointsManager"><entry_points version="2.0"><entry_point TYPE="class" FQNAME="${main_class}"/><entry_point TYPE="method" FQNAME="${main_class} void onEnable()"/><entry_point TYPE="method" FQNAME="${main_class} void onDisable()"/><entry_point TYPE="method" FQNAME="${main_class} void onLoad()"/></entry_points>
<list size="1"><item index="0" class="java.lang.String" itemvalue="org.bukkit.event.EventHandler"/></list></component>
</project>
XML
    printf 'idea.config.path=%s\nidea.system.path=%s\nidea.log.path=%s\nidea.plugins.path=%s\n' \
        "$inspect_dir/ide/config" "$inspect_dir/ide/system" "$inspect_dir/ide/log" "$inspect_dir/ide/plugins" >"$inspect_dir/idea.properties"
    warmup="$inspect_dir/warmup"
    mkdir -p "$warmup/.idea"
    cp "$project/.idea/modules.xml" "$project/.idea/misc.xml" "$warmup/.idea/"
    echo '<?xml version="1.0" encoding="UTF-8"?><module type="JAVA_MODULE" version="4"><component name="NewModuleRootManager"><orderEntry type="inheritedJdk"/></component></module>' >"$warmup/project.iml"
    inspected=0
    for attempt in 1 2 3; do
        rm -rf "$inspect_dir/out" "$inspect_dir/warmup-out"
        IDEA_PROPERTIES="$inspect_dir/idea.properties" "$idea_inspect" "$warmup" "$PWD/inspections.xml" \
            "$inspect_dir/warmup-out" -v0 -format json >"$inspect_dir/warmup.log" 2>&1
        if IDEA_PROPERTIES="$inspect_dir/idea.properties" "$idea_inspect" "$project" "$PWD/inspections.xml" \
                "$inspect_dir/out" -v0 -d "$project/src/main/java" -format json >"$inspect_dir/run.log" 2>&1; then
            inspected=1
            break
        fi
    done
    if [[ $inspected -eq 0 ]]; then
        error "IntelliJ inspections failed after $attempt attempts: $(tail -n1 "$inspect_dir/run.log")"
    fi
    while IFS= read -r line; do
        warning "inspection: $line"
    done < <(python3 - "$inspect_dir/out" "$project/src/main/java/" <<'PY'
import glob, json, os, sys
root, sources = sys.argv[1], sys.argv[2]
for path in sorted(glob.glob(os.path.join(root, "*.json"))):
    tool = os.path.basename(path)[:-5]
    with open(path) as handle:
        problems = json.load(handle).get("problems", [])
    for problem in problems:
        location = problem.get("file") or problem.get("entry_point", {}).get("FQNAME", "")
        location = location.split("src/main/java/")[-1]
        line = problem.get("line")
        text = problem.get("description", "").replace("<code>", "").replace("</code>", "")
        print(f"{tool} {location}{':' + str(line) if line else ''} {text}")
PY
)
fi

echo "==> Checking jar"
artifact="$(sed -n 's:^rootProject.name = "\(.*\)"$:\1:p' settings.gradle.kts | head -n1)"
version="$(sed -n 's:^version=\(.*\)$:\1:p' gradle.properties | head -n1)"
jar="build/libs/${artifact}-${version}.jar"
if [[ ! -f "$jar" ]]; then
    error "$jar was not built"
else
    if ! unzip -p "$jar" plugin.yml >/dev/null 2>&1; then
        error "$jar has no plugin.yml"
    fi
    while IFS= read -r resource; do
        entry="${resource#"$resources"/}"
        if ! unzip -l "$jar" "$entry" >/dev/null 2>&1; then
            error "$entry is missing from $jar"
        fi
    done < <(find "$resources" -name '*.yml' -not -name plugin.yml)
fi

echo "==> Checking bundled YAML"
while IFS= read -r line; do
    error "invalid YAML: $line"
done < <(find "$resources" -name '*.yml' -print0 | python3 -c '
import sys, yaml
for path in sys.stdin.read().split("\0"):
    if not path:
        continue
    try:
        with open(path, encoding="utf-8") as handle:
            yaml.safe_load(handle)
    except yaml.YAMLError as problem:
        mark = getattr(problem, "problem_mark", None)
        where = f":{mark.line + 1}" if mark else ""
        reason = getattr(problem, "problem", None) or problem
        print(f"{path}{where} {reason}")
')
while IFS= read -r resource; do
    if ! grep -qE '^config-version: [0-9]+$' "$resource"; then
        error "$resource has no top-level config-version"
    fi
done < <(find "$resources" -name '*.yml' -not -name plugin.yml)

echo "==> Checking permissions"
declared_permissions="$(awk '/^permissions:/{inside=1; next} /^[a-z]/{inside=0} inside && /^  [a-z0-9_.*-]+:$/{gsub(/[ :]/, ""); print}' "$plugin_descriptor")"
while IFS= read -r permission; do
    if ! grep -qxF "$permission" <<<"$declared_permissions"; then
        warning "permission $permission is used in Java but not declared in plugin.yml"
    fi
done < <(grep -rhoE '"pronounsnametags\.[a-z0-9_.-]*[a-z0-9_-]"' "$java_sources" | tr -d '"' | sort -u)

echo "==> Checking sources"
while IFS= read -r line; do
    warning "comment: $line"
done < <(grep -rnE '^\s*(//|/\*)|[^:"]//\s' "$java_sources")
while IFS= read -r line; do
    warning "unfinished: $line"
done < <(grep -rnE 'TODO|FIXME|XXX' src)

echo "==> $errors error(s), $warnings warning(s)"
[[ $errors -eq 0 && $warnings -eq 0 ]]
