#!/bin/bash -eu
# Builds the fuzz targets of fuzz/ for ClusterFuzzLite: one launcher per *Fuzzer
# class in $OUT, which runs it with Jazzer on the JDK 21 copied next to it.

export JAVA_HOME=/opt/jdk21
export PATH="$JAVA_HOME/bin:$PATH"

readonly mvn="./mvnw --batch-mode --no-transfer-progress"
readonly package="io.github.af2b.result.fuzz"
readonly download_attempts=3
readonly retry_delay_seconds=15

# The wrapper downloads Maven on its first run, outside the cache of any runner: a
# download that fails is tried again, after a longer wait each time.
for attempt in $(seq "$download_attempts"); do
  if $mvn --version > /dev/null; then
    break
  fi
  if (( attempt == download_attempts )); then
    echo "The Maven wrapper could not download Maven." >&2
    exit 1
  fi
  sleep $(( attempt * retry_delay_seconds ))
done

# The checks of "make check" run in CI; here only the jars are needed.
$mvn install -DskipTests -Dspotless.check.skip -Djapicmp.skip
$mvn -f fuzz/pom.xml package -DskipTests dependency:copy-dependencies -DincludeScope=runtime

cp fuzz/target/result-fuzz.jar "$OUT/"
cp fuzz/target/dependency/*.jar "$OUT/"
cp -r "$JAVA_HOME" "$OUT/jdk"

runtime_classpath="\$this_dir/result-fuzz.jar"
for jar in fuzz/target/dependency/*.jar; do
  runtime_classpath+=":\$this_dir/$(basename "$jar")"
done

for target in fuzz/src/main/java/io/github/af2b/result/fuzz/*Fuzzer.java; do
  name=$(basename "$target" .java)
  # The runner recognizes a fuzz target by the LLVMFuzzerTestOneInput marker.
  cat > "$OUT/$name" <<EOF
#!/bin/bash
# LLVMFuzzerTestOneInput
this_dir=\$(dirname "\$0")
export JAVA_HOME="\$this_dir/jdk"
LD_LIBRARY_PATH="\$JAVA_HOME/lib/server:\$this_dir" \\
  "\$this_dir/jazzer_driver" --agent_path="\$this_dir/jazzer_agent_deploy.jar" \\
  --cp="$runtime_classpath" --target_class="$package.$name" --jvm_args="-Xmx2048m" "\$@"
EOF
  chmod +x "$OUT/$name"
done
