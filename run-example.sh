#!/bin/sh
set -eu
classes="${TMPDIR:-/tmp}/tenant-notice-classes"
mkdir -p "$classes"
javac -d "$classes" src/main/java/example/health/*.java
java -cp "$classes" example.health.AppointmentWorkflowExample
