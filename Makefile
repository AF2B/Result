# Single entry point to build, check and publish the library.

SHELL := bash
.SHELLFLAGS := -euo pipefail -c
.DEFAULT_GOAL := help

# The wrapper downloads the pinned Maven.
MVN := ./mvnw --batch-mode --no-transfer-progress

.PHONY: help install build test mutation bench-build bench format lint docs check release github-release next-version clean

help: ## list the available commands
	@grep -hE '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  make %-15s %s\n", $$1, $$2}'

install: ## install the library in the local Maven repository
	$(MVN) clean install

build: ## compile; any warning fails
	$(MVN) compile

test: ## run the tests
	$(MVN) test

mutation: ## run mutation testing; a surviving mutant fails
	$(MVN) test-compile org.pitest:pitest-maven:mutationCoverage

bench-build: ## build the JMH benchmarks against the current code
	$(MVN) install -DskipTests
	$(MVN) -f benchmarks/pom.xml clean package

# Short runs: enough to compare, not to publish numbers. BENCH_ARGS adds JMH options.
bench: bench-build ## run the JMH benchmarks with the allocation profiler (minutes)
	java -jar benchmarks/target/benchmarks.jar -prof gc -wi 2 -i 3 -w 1s -r 1s $(BENCH_ARGS)

format: ## format the code
	$(MVN) spotless:apply

lint: ## fail on unformatted code
	$(MVN) spotless:check

docs: ## build the Javadoc; any warning fails
	$(MVN) compile javadoc:javadoc

# Everything Maven Central receives is built too, only the signature is skipped.
check: ## everything the CI checks
	$(MVN) -P release clean verify -Dgpg.skip
	bash scripts/check-readme.sh
	bash scripts/check-consumer.sh

# The tag reaches the shell as data, never as part of the command.
release: export RELEASE_TAG = $(TAG)
release: ## upload to Maven Central (TAG=v1); needs the credentials
	bash scripts/check-release-version.sh "$$RELEASE_TAG"
	$(MVN) -P release clean deploy

# Runs after "make release", whose signed jars it attaches.
github-release: export RELEASE_TAG = $(TAG)
github-release: ## publish the GitHub release of a tag (TAG=v1); needs gh
	bash scripts/check-release-version.sh "$$RELEASE_TAG"
	bash scripts/release-notes.sh "$${RELEASE_TAG#v}" > target/release-notes.md
	install -m 644 pom.xml "target/result-$${RELEASE_TAG#v}.pom"
	gh release create "$$RELEASE_TAG" target/result-*.jar target/result-*.pom target/*.asc \
	  target/bom.json --title "$$RELEASE_TAG" --notes-file target/release-notes.md --verify-tag

next-version: export RELEASE_TAG = $(TAG)
next-version: ## move to the version after a released tag (TAG=v1)
	bash scripts/start-next-version.sh "$$RELEASE_TAG"

clean: ## remove build output
	$(MVN) clean
	$(MVN) -f benchmarks/pom.xml clean
