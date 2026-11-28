# Single entry point to build, check and publish the library.

SHELL := bash
.SHELLFLAGS := -euo pipefail -c
.DEFAULT_GOAL := help

# The wrapper downloads the pinned Maven.
MVN := ./mvnw --batch-mode --no-transfer-progress

.PHONY: help install build test mutation format lint docs check release github-release clean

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

format: ## format the code
	$(MVN) spotless:apply

lint: ## fail on unformatted code
	$(MVN) spotless:check

docs: ## build the Javadoc; any warning fails
	$(MVN) compile javadoc:javadoc

# Everything Maven Central receives is built too, only the signature is skipped.
check: ## everything the CI checks
	$(MVN) -P release clean verify -Dgpg.skip

# The tag reaches the shell as data, never as part of the command.
release: export RELEASE_TAG = $(TAG)
release: ## upload to Maven Central (TAG=v1.2.3); needs the credentials
	bash scripts/check-release-version.sh "$$RELEASE_TAG"
	$(MVN) -P release clean deploy

# Runs after "make release", whose signed jars it attaches.
github-release: export RELEASE_TAG = $(TAG)
github-release: ## publish the GitHub release of a tag (TAG=v1.2.3); needs gh
	bash scripts/check-release-version.sh "$$RELEASE_TAG"
	bash scripts/release-notes.sh "$${RELEASE_TAG#v}" > target/release-notes.md
	gh release create "$$RELEASE_TAG" target/result-*.jar target/result-*.asc \
	  --title "$$RELEASE_TAG" --notes-file target/release-notes.md --verify-tag

clean: ## remove build output
	$(MVN) clean
