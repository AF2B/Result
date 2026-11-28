# Single entry point to build, check and publish the library.

SHELL := bash
.SHELLFLAGS := -euo pipefail -c
.DEFAULT_GOAL := help

# The wrapper downloads the pinned Maven.
MVN := ./mvnw --batch-mode --no-transfer-progress

.PHONY: help install build test format lint docs check release clean

help: ## list the available commands
	@grep -hE '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  make %-10s %s\n", $$1, $$2}'

install: ## install the library in the local Maven repository
	$(MVN) clean install

build: ## compile; any warning fails
	$(MVN) compile

test: ## run the tests
	$(MVN) test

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

clean: ## remove build output
	$(MVN) clean
