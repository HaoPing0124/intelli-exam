#!/bin/sh
# 先运行完整的 Maven verify。可追加同版本 API 回归产生的 exec 文件路径。
set -eu
repo=${MAVEN_REPO:-"$HOME/.m2/repository"}
classpath="$repo/org/jacoco/org.jacoco.core/0.8.16/org.jacoco.core-0.8.16.jar"
for module in asm asm-commons asm-tree; do
  classpath="$classpath:$repo/org/ow2/asm/$module/9.11.1/$module-9.11.1.jar"
done
exec java -cp "$classpath" scripts/Coverage.java "$@"
