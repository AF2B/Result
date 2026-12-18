# Single entry point to build, check and publish the library.

SHELL := bash
.SHELLFLAGS := -euo pipefail -c
.DEFAULT_GOAL := help

# The wrapper downloads the pinned Maven.
MVN := ./mvnw --batch-mode --no-transfer-progress

.PHONY: help fetch-maven install build test compat mutation bench-build bench bench-alloc bench-baseline fuzz-build examples format lint docs check reproducible native fetch-babashka site site-check site-serve release github-release next-version clean

help: ## list the available commands
	@grep -hE '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  make %-15s %s\n", $$1, $$2}'

fetch-maven: ## download the Maven of the wrapper, retrying a failed download
	bash scripts/fetch-maven.sh

install: ## install every module in the local Maven repository
	$(MVN) clean install

build: ## compile; any warning fails
	$(MVN) compile

test: ## run the tests
	$(MVN) test

# The oldest version of each library that the modules support. Raising one is a break: see
# docs/compatibility.md. Dependabot does not touch these.
OLDEST := -Dspring.version=7.0.0 -Dspring-boot.version=4.0.0 -Dspringdoc.version=3.0.0 \
  -Djackson.version=2.20.0 -Djackson3.version=3.0.0 -Dvavr.version=1.0.0 \
  -Dvalidation.version=3.1.0 -Dhibernate-validator.version=9.0.0.Final \
  -Djersey.version=4.0.0 -Dkotlin-stdlib.version=2.3.0 -Djqwik.version=1.9.0 -Dassertj.version=3.25.0 \
  -Dcoroutines.version=1.8.0 -Dresilience4j.version=2.0.0 -Dgrpc.version=1.60.0 \
  -Dgraphql-java.version=22.0 -Dmicrometer.version=1.13.0 -Djavalin.version=7.0.0 \
  -Dspring-kafka.version=4.0.0 -Dspring-batch.version=6.0.0 -Dslf4j.version=2.0.0

compat: ## run the tests against the oldest supported version of each library
	$(MVN) clean verify $(OLDEST) -Djapicmp.skip

mutation: ## run mutation testing; a surviving mutant fails
	$(MVN) test-compile org.pitest:pitest-maven:mutationCoverage

bench-build: ## build the JMH benchmarks against the current code
	$(MVN) install -DskipTests
	$(MVN) -f benchmarks/pom.xml clean package

# Short runs: enough to compare, not to publish numbers. BENCH_ARGS adds JMH options.
bench: bench-build ## run the JMH benchmarks with the allocation profiler (minutes)
	java -jar benchmarks/target/benchmarks.jar -prof gc -wi 2 -i 3 -w 1s -r 1s $(BENCH_ARGS)

bench-alloc: bench-build ## fail when an operation allocates more bytes than the baseline
	bash scripts/check-allocation.sh

bench-baseline: bench-build ## rewrite the allocation baseline from a run on this JDK
	bash scripts/check-allocation.sh --update

fuzz-build: ## build the fuzz targets against the current code and run them on their seeds
	$(MVN) install -DskipTests
	$(MVN) -f fuzz/pom.xml clean verify

examples: ## build the example application against the current code and run its tests
	$(MVN) install -DskipTests
	$(MVN) -f examples/pom.xml clean verify

format: ## format the code
	$(MVN) spotless:apply

lint: ## fail on unformatted code
	$(MVN) spotless:check

docs: ## build the Javadoc; any warning fails
	$(MVN) compile javadoc:javadoc

# Everything Maven Central receives is built too, only the signature is skipped. The
# class path of each module is written for the scripts that use the jars.
CLASSPATH_FILES := dependency:build-classpath -Dmdep.outputFile=target/classpath.txt \
  -DincludeScope=compile

check: ## everything the CI checks
	$(MVN) -P release clean verify $(CLASSPATH_FILES) -Dgpg.skip
	bash scripts/check-readme.sh
	bash scripts/check-consumer.sh
	bash scripts/check-bom.sh

reproducible: ## build every jar twice and fail unless both builds are identical
	bash scripts/check-reproducible.sh

native: ## run the modules in a GraalVM native image; needs native-image
	$(MVN) clean package $(CLASSPATH_FILES) -DskipTests
	bash scripts/check-native.sh

# The site needs Babashka, `bb`; CI downloads the pinned one. Its Markdown reader is part
# of Babashka, so the generator has no dependencies.
fetch-babashka: ## download the pinned Babashka into target/bin (Linux, x86-64)
	bash scripts/fetch-babashka.sh

site: ## build the site from docs/ into target/site; needs bb
	cd site && PATH="$(CURDIR)/target/bin:$$PATH" bb build

site-check: ## test the site: the logo on every page, every link, every guide; needs bb
	cd site && PATH="$(CURDIR)/target/bin:$$PATH" bb test

site-serve: site ## build the site and serve it at http://localhost:8000; needs bb
	jwebserver --directory "$(CURDIR)/target/site" --port 8000

# The tag reaches the shell as data, never as part of the command.
release: export RELEASE_TAG = $(TAG)
release: ## upload to Maven Central (TAG=v1); needs the credentials
	bash scripts/check-release-version.sh "$$RELEASE_TAG"
	$(MVN) -P release clean deploy

# Runs after "make release", whose signed jars it attaches.
github-release: export RELEASE_TAG = $(TAG)
github-release: ## publish the GitHub release of a tag (TAG=v1); needs gh
	bash scripts/github-release.sh "$$RELEASE_TAG"

next-version: export RELEASE_TAG = $(TAG)
next-version: ## move to the version after a released tag (TAG=v1)
	bash scripts/start-next-version.sh "$$RELEASE_TAG"

clean: ## remove build output
	$(MVN) clean
	$(MVN) -f benchmarks/pom.xml clean
	$(MVN) -f examples/pom.xml clean
	$(MVN) -f fuzz/pom.xml clean
